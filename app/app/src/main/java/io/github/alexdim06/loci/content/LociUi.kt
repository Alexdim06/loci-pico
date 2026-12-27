package io.github.alexdim06.loci.content

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.alexdim06.loci.BuildConfig
import kotlinx.serialization.json.Json
import loci.ai.DemoRooms
import loci.ai.FallbackKind
import loci.ai.GenResult
import loci.ai.ProviderConfig
import loci.ai.Providers
import loci.ai.RoomGenerator
import loci.flow.AppEvent
import loci.flow.AppState
import loci.flow.Screen
import loci.layout.CARD_Y
import loci.layout.RING_RADIUS
import loci.layout.Vec3
import loci.layout.Surface
import loci.layout.furnish
import loci.layout.growth
import loci.layout.landsOn
import loci.layout.layoutRoom
import loci.model.Room
import loci.quiz.PastWalk
import loci.quiz.Seat
import loci.quiz.carry
import loci.quiz.landing
import loci.quiz.nextRecall
import loci.quiz.pastScore
import loci.quiz.nextStep
import loci.quiz.waitDays

/** Hand tracking is optional: OFF until asked, REFUSED keeps gaze and pinch. */
enum class HandsState { OFF, ASKING, ON, REFUSED }

/** The real room is optional too: ON means the objects stand on real furniture, RETURNING that their places are being found again. */
enum class RoomState { OFF, ASKING, SCANNING, RETURNING, ON, REFUSED, NONE }

/** Single source of truth for the UI: core's reducer state plus a few view-only fields. */
class LociUi(private val context: Context) {
    private val prefs = context.getSharedPreferences("loci", Context.MODE_PRIVATE)
    private val secure = SecureKey(context).also { s ->
        // one-time move of a key saved by an older build in plain preferences
        prefs.getString(KEY, null)?.takeIf { it.isNotBlank() }?.let { s.set(it) }
        if (prefs.contains(KEY)) prefs.edit().remove(KEY).apply()
    }
    init { // places are saved relative to the layout, so those from the version before the ring mean nothing now
        if (prefs.getInt("layout", 1) != LAYOUT) prefs.edit().remove("state").remove("walks").remove("seat").putInt("layout", LAYOUT).apply()
    }
    private val main = Handler(Looper.getMainLooper())
    // K5: generator is only touched on this single thread, so calls are serialised and never race with saveKey.
    private var worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var generator: RoomGenerator? = null
    /** The network call of a cancelled room cannot be stopped, but the next room must not queue behind it. */
    private fun abandon() { worker.shutdown(); worker = java.util.concurrent.Executors.newSingleThreadExecutor(); generator = null }

    var app by mutableStateOf(AppState(hasKey = secure.get().isNotBlank()))
        private set
    var localNotice by mutableStateOf<String?>(null)
    var settingsOpen by mutableStateOf(false)
    var hands by mutableStateOf(HandsState.OFF)
    var room by mutableStateOf(RoomState.OFF)
    val seated get() = room == RoomState.ON || room == RoomState.RETURNING
    /** Set while the objects stand on furniture. */
    var seat: Seat? = null
        private set
    /** Marks that saved walks still need. */
    val marks: Set<String> get() = walks.values.mapNotNullTo(HashSet()) { it.seat?.anchor }
    /** The flat tops of the last scan. Kept in memory only. */
    private var surfaces: List<Surface> = emptyList()
    /** The furniture just found, while it is lit and the objects land on it one by one. Scene empties it when the last one stands. */
    var tops by mutableStateOf<List<Surface>>(emptyList())
    /** Per-concept drag offsets in metres (reset per room). */
    var offsets by mutableStateOf<Map<String, Vec3>>(emptyMap())
        private set
    private var movedIds = emptySet<String>()

    // Resume after process death: restore the last saved snapshot (see Persist).
    init {
        prefs.getString("state", null)?.let { Persist.decode(it, app.hasKey) }?.let { (a, o) -> app = a; offsets = o; movedIds = o.keys }
        seat = prefs.getString("seat", null)?.let { runCatching { Json.decodeFromString(Seat.serializer(), it) }.getOrNull() }?.takeIf { app.screen is Screen.Exploring || app.screen is Screen.WalkTest || app.screen is Screen.Result }
        if (seat != null) room = RoomState.RETURNING
    }

    private val saveRun = Runnable { prefs.edit().putString("state", Persist.encode(app, offsets)).putString("seat", seat?.let { Json.encodeToString(Seat.serializer(), it) }).apply() }
    private fun persist() { main.removeCallbacks(saveRun); main.postDelayed(saveRun, 250) }

    /** The scan is in: every object goes to its own place on the furniture. What finds no place keeps floating. */
    fun furnished(found: List<Surface>, mark: Seat?) {
        val r = (app.screen as? Screen.Exploring)?.room ?: run { room = RoomState.OFF; return }
        val order = r.concepts
        // left to right, so the walk goes round the room and not back and forth
        val places = furnish(found, order.size).sortedBy { kotlin.math.atan2(it.x, -it.z) }
        if (places.size < order.size) { room = RoomState.NONE; return }
        surfaces = found; seat = mark ?: Seat("")
        tops = found.filter { it.kind != "FLOOR" }
        room = RoomState.ON
        val base = base(r)
        offsets = order.zip(places).associate { (c, p) -> c.id to (seatOver(p) - base.getValue(c.id)) }
        movedIds = offsets.keys
        persist()
    }

    /** The room was recognised: everything goes back to its real place, even if the headset started somewhere else. */
    fun returned(now: Seat?) {
        val from = seat; val r = roomOf(app.screen)
        if (now != null && from != null && r != null) {
            val base = base(r)
            offsets = base.mapValues { (id, b) -> carry(b + (offsets[id] ?: Vec3(0f, 0f, 0f)), from, now) - b }
            seat = now
        }
        persist()
    }
    fun rescanned(found: List<Surface>) { surfaces = found; room = RoomState.ON }
    private fun roomOf(s: Screen) = when (s) { is Screen.Exploring -> s.room; is Screen.WalkTest -> s.room; is Screen.Placing -> s.room; is Screen.Result -> s.room; else -> null }

    /** After a drag on furniture: the card goes above the place where its object lands. */
    fun landed(card: Vec3): Vec3? = landsOn(surfaces, Vec3(card.x, card.y - SEAT * growth(card), card.z))?.let(::seatOver)
    /** The point under [p] an object would land on: the furniture, or the floor. */
    fun under(p: Vec3): Vec3 = landsOn(surfaces, p) ?: Vec3(p.x, 0f, p.z)

    /** Set by Scene: after a drag settles, pushes the panel off any panel it covers. */
    var settler: ((String) -> Unit)? = null
    private var settleId = ""
    private val settleRun = Runnable { settler?.invoke(settleId) }
    fun setOffset(id: String, o: Vec3) { offsets = offsets + (id to o); persist() }

    val demos: List<Room> by lazy { DemoRooms.all }
    val savedKey: String get() = secure.get()

    /** Where every object stands before anyone moves it. */
    private fun base(room: Room) = layoutRoom(room).associate { it.conceptId to it.position }

    private var walks by mutableStateOf(Persist.decodeWalks(prefs.getString("walks", null)))
    val recall: PastWalk? get() = nextRecall(walks.values, System.currentTimeMillis())

    /** The saved room comes back with every object where it was left, and the test starts at once. */
    fun walkAgain(w: PastWalk) {
        if (app.screen != Screen.Pick) return
        offsets = w.offsets.filterValues { it.size == 3 }.mapValues { (_, o) -> Vec3(o[0], o[1], o[2]) }
        movedIds = offsets.keys
        seat = w.seat; room = if (seat != null) RoomState.RETURNING else RoomState.OFF
        dispatch(AppEvent.WalkAgain(w.room, w.room.concepts.shuffled(), pastScore(w, System.currentTimeMillis())))
    }

    /** After a full walk: when to come back. Null after a retry or the one-minute room. */
    var waitDays by mutableStateOf<Int?>(null)
        private set

    private fun remember(room: Room, score: Int) {
        val now = System.currentTimeMillis()
        val walk = PastWalk(room, offsets.mapValues { (_, o) -> listOf(o.x, o.y, o.z) }, score, room.concepts.size, now, seat, nextStep(walks[room.id], score == room.concepts.size, now))
        waitDays = walk.waitDays
        // shortcut: only the last 12 rooms are kept, raise it if people build more than that
        walks = (walks - room.id + (room.id to walk)).entries.sortedByDescending { it.value.at }.take(12).associate { it.toPair() }
        prefs.edit().putString("walks", Persist.encodeWalks(walks)).apply()
    }

    fun dispatch(e: AppEvent) {
        val before = app.screen
        app = loci.flow.reduce(app, e)
        val after = app.screen
        if (after !is Screen.Pick) localNotice = null
        if (after !is Screen.Exploring) { openId = null; tops = emptyList() }
        if (after is Screen.Placing && !after.shown) { held = HELD; dropped = null }
        if (e is AppEvent.Placed) Sfx.play(if (e.landing.right) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
        when {
            after is Screen.Exploring && before !is Screen.Exploring -> { offsets = emptyMap(); movedIds = emptySet(); room = RoomState.OFF; seat = null; met = emptySet(); Sfx.play(Sfx.Kind.SPAWN) }
            after is Screen.Result && before !is Screen.Result -> {
                waitDays = null
                if (after.total == after.room.concepts.size && after.room.source != DemoRooms.TASTE) remember(after.room, after.score) // a retry of missed spots is not a full walk, and the one-minute room must not replace the real one
                Sfx.play(Sfx.Kind.FINISH)
            }
        }
        persist()
    }

    fun startTest() {
        val s = app.screen as? Screen.Exploring ?: return
        dispatch(AppEvent.StartTest(s.room.concepts.shuffled()))
    }

    /** The idea whose card is open for reading. */
    var openId by mutableStateOf<String?>(null)
        private set
    fun open(id: String) { if (app.screen is Screen.Exploring) openId = if (openId == id) null else id }

    /** Where the player looks, in degrees to the right of straight ahead. Changes every frame, so no panel watches it. */
    var heading = 0f
    /** The object straight in front of the player, and those they have already met in this room. */
    var facing by mutableStateOf<String?>(null)
        private set

    /** The object being dragged. */
    var grabbed by mutableStateOf<String?>(null)
    var met by mutableStateOf(emptySet<String>())
        private set
    fun face(id: String?) { facing = id; if (id != null && app.screen is Screen.Exploring) met = met + id }
    /** Which way to turn for the next object: -1 left, 1 right, 0 when it is in view. */
    var turning by mutableStateOf(0)

    var voice by mutableStateOf(prefs.getBoolean("voice", true).also { Sfx.muted = !it })
        private set
    fun switchVoice() { voice = !voice; Sfx.muted = !voice; prefs.edit().putBoolean("voice", voice).apply() }

    /** The object in "Where was it?" goes where the player looks; a drag moves it from there. */
    private var held by mutableStateOf(HELD)
    private var dropped by mutableStateOf<Vec3?>(null)
    val carried: Vec3 get() = dropped ?: spin(held, heading)
    fun hold(dx: Float, dy: Float, dz: Float) { held = held + spin(Vec3(dx, dy, dz), -heading) }

    // shortcut: five objects keep it under a minute, raise it if players want the whole room
    /** The object that belongs right in front of you comes last: it would already be in its place. */
    fun startPlacing() { (app.screen as? Screen.Result)?.let { dispatch(AppEvent.StartPlacing(it.room.concepts.shuffled().take(5).sortedBy { c -> c.id == facing })) } }

    fun place() {
        val s = app.screen as? Screen.Placing ?: return
        val c = s.current ?: return
        if (!s.shown) { val at = carried; dispatch(AppEvent.Placed(landing(c.id, at, spots(s.room)))); dropped = at }
    }

    /** Where every object of [room] stands now. */
    private fun spots(room: Room): Map<String, Vec3> = base(room).mapValues { (id, p) -> p + (offsets[id] ?: Vec3(0f, 0f, 0f)) }

    fun move(conceptId: String, dx: Float, dy: Float, dz: Float) {
        val o = offsets[conceptId] ?: Vec3(0f, 0f, 0f)
        val n = Vec3(o.x + dx, o.y + dy, o.z + dz)
        offsets = offsets + (conceptId to n)
        settleId = conceptId; main.removeCallbacks(settleRun); main.postDelayed(settleRun, 450); persist()
        if (conceptId !in movedIds && (n.x * n.x + n.y * n.y + n.z * n.z) > 0.03f * 0.03f) {
            movedIds = movedIds + conceptId
            dispatch(AppEvent.PanelMoved)
        }
    }

    fun saveKey(key: String) {
        secure.set(key.trim())
        worker.execute { generator = null }
        dispatch(AppEvent.KeySet(key.isNotBlank()))
    }

    private var timeout: Runnable? = null

    fun cancelGeneration() {
        timeout?.let(main::removeCallbacks); timeout = null
        if (app.screen is Screen.Generating) { abandon(); dispatch(AppEvent.Home) } // late results are dropped by the reducer
    }

    fun generate(topic: String) {
        dispatch(AppEvent.EnterTopic(topic))
        if (app.screen !is Screen.Generating) return
        val provider = effectiveProvider(); val key = savedKey // read on main, used on worker
        val mine = Runnable {
            timeout = null // a late answer no longer counts
            if (app.screen is Screen.Generating) {
                abandon()
                dispatch(AppEvent.Home)
                localNotice = "That took too long. Try again, or pick a ready-made room."
            }
        }
        timeout = mine; main.postDelayed(mine, GENERATION_TIMEOUT_MS)
        worker.execute {
            val r = runCatching { (generator ?: RoomGenerator(provider, key).also { generator = it }).generate(topic) }.getOrElse {
                GenResult.Fallback(DemoRooms.closestDemo(topic), FallbackKind.OFFLINE, "unexpected error")
            }
            val kind = (r as? GenResult.Fallback)?.also { android.util.Log.w("Loci", it.reason) }?.kind
            main.post { if (timeout !== mine) return@post; main.removeCallbacks(mine); timeout = null; dispatch(AppEvent.GenerationDone(topic.trim(), r.room, kind)) }
        }
    }

    /** Debug builds only: a local test server can replace the provider URL. Release builds never read it. */
    private fun effectiveProvider(): ProviderConfig {
        val provider = Providers.forKey(savedKey)
        val url = if (BuildConfig.DEBUG) prefs.getString("debug_base_url", null) else null
        return if (url.isNullOrBlank()) provider else provider.copy(baseUrl = url)
    }

    companion object {
        val HELD = Vec3(0f, CARD_Y, -RING_RADIUS) // as far as the spots, so a drag moves it as much as the hand
        private const val LAYOUT = 2
        private const val KEY = "user_api_key"
        const val GENERATION_TIMEOUT_MS = 30_000L
        private var instance: LociUi? = null
        /** One UI state per process, so activity recreation (rotation, resume) keeps screen, room and moved panels. */
        fun get(context: Context): LociUi = instance ?: LociUi(context.applicationContext).also { instance = it }
    }
}

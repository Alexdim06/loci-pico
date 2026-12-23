package io.github.alexdim06.loci.content

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.alexdim06.loci.BuildConfig
import loci.ai.DemoRooms
import loci.ai.FallbackKind
import loci.ai.GenResult
import loci.ai.ProviderConfig
import loci.ai.Providers
import loci.ai.RoomGenerator
import loci.flow.AppEvent
import loci.flow.AppState
import loci.flow.Screen
import loci.layout.Placement
import loci.layout.Vec3
import loci.layout.layoutRoom
import loci.model.Room
import loci.model.Concept
import loci.quiz.PastWalk
import loci.quiz.landing
import loci.quiz.nextRecall
import loci.quiz.pastScore
import loci.quiz.walkOrder

/** Hand tracking is optional: OFF until asked, REFUSED keeps gaze and pinch. */
enum class HandsState { OFF, ASKING, ON, REFUSED }

/** Single source of truth for the UI: core's reducer state plus a few view-only fields. */
class LociUi(private val context: Context) {
    private val prefs = context.getSharedPreferences("loci", Context.MODE_PRIVATE)
    private val secure = SecureKey(context).also { s ->
        // one-time move of a key saved by an older build in plain preferences
        prefs.getString(KEY, null)?.takeIf { it.isNotBlank() }?.let { s.set(it) }
        if (prefs.contains(KEY)) prefs.edit().remove(KEY).apply()
    }
    private val main = Handler(Looper.getMainLooper())
    // K5: generator is only touched on this single thread, so calls are serialised and never race with saveKey.
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var generator: RoomGenerator? = null

    var app by mutableStateOf(AppState(hasKey = secure.get().isNotBlank()))
        private set
    var localNotice by mutableStateOf<String?>(null)
    var revealed by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var hands by mutableStateOf(HandsState.OFF)
    /** Per-concept drag offsets in metres (reset per room). */
    var offsets by mutableStateOf<Map<String, Vec3>>(emptyMap())
        private set
    private var movedIds = emptySet<String>()

    // Resume after process death: restore the last saved snapshot (see Persist).
    init {
        prefs.getString("state", null)?.let { Persist.decode(it, app.hasKey) }?.let { (a, o) -> app = a; offsets = o; movedIds = o.keys }
    }

    private val saveRun = Runnable { prefs.edit().putString("state", Persist.encode(app, offsets)).apply() }
    private fun persist() { main.removeCallbacks(saveRun); main.postDelayed(saveRun, 250) }

    /** Set by Scene: after a drag settles, pushes the panel off any panel it covers. */
    var settler: ((String) -> Unit)? = null
    private var settleId = ""
    private val settleRun = Runnable { settler?.invoke(settleId) }
    fun setOffset(id: String, o: Vec3) { offsets = offsets + (id to o); persist() }

    val demos: List<Room> by lazy { DemoRooms.all }
    val savedKey: String get() = secure.get()

    fun placements(room: Room): List<Placement> = layoutRoom(room)

    private var walks by mutableStateOf(Persist.decodeWalks(prefs.getString("walks", null)))
    val recall: PastWalk? get() = nextRecall(walks.values, System.currentTimeMillis())

    /** The saved room comes back with every object where it was left, and the test starts at once. */
    fun walkAgain(w: PastWalk) {
        if (app.screen != Screen.Pick) return
        offsets = w.offsets.filterValues { it.size == 3 }.mapValues { (_, o) -> Vec3(o[0], o[1], o[2]) }
        movedIds = offsets.keys
        dispatch(AppEvent.WalkAgain(w.room, route(w.room), pastScore(w, System.currentTimeMillis())))
    }

    private fun remember(room: Room, score: Int) {
        val walk = PastWalk(room, offsets.mapValues { (_, o) -> listOf(o.x, o.y, o.z) }, score, room.concepts.size, System.currentTimeMillis())
        // shortcut: only the last 12 rooms are kept, raise it if people build more than that
        walks = (walks - room.id + (room.id to walk)).entries.sortedByDescending { it.value.at }.take(12).associate { it.toPair() }
        prefs.edit().putString("walks", Persist.encodeWalks(walks)).apply()
    }

    fun dispatch(e: AppEvent) {
        val before = app.screen
        app = loci.flow.reduce(app, e)
        val after = app.screen
        if (after !is Screen.Pick) localNotice = null
        if (after::class != before::class || (after is Screen.WalkTest && before is Screen.WalkTest && after.index != before.index)) revealed = false
        if (after !is Screen.Exploring) openId = null
        if (after is Screen.Placing && !after.shown) held = HELD
        if (e is AppEvent.Placed) Sfx.play(if (e.landing.right) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
        when {
            after is Screen.Exploring && before !is Screen.Exploring -> { offsets = emptyMap(); movedIds = emptySet(); Sfx.play(Sfx.Kind.SPAWN) }
            after is Screen.Result && before !is Screen.Result -> {
                if (after.total == after.room.concepts.size) remember(after.room, after.score) // a retry of missed spots is not a full walk
                Sfx.play(Sfx.Kind.FINISH)
            }
        }
        if (e is AppEvent.Answer && before is Screen.WalkTest && after !is Screen.Result) Sfx.play(if (e.correct) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
        if (e is AppEvent.Answer && after is Screen.Result) Sfx.play(if (e.correct) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
        persist()
    }

    fun startTest() {
        val s = app.screen as? Screen.Exploring ?: return
        dispatch(AppEvent.StartTest(route(s.room)))
    }

    /** The idea whose card is open for reading. */
    var openId by mutableStateOf<String?>(null)

    /** Where the player is holding the object in "Where was it?"; it starts within reach, straight ahead. */
    var held by mutableStateOf(HELD)
        private set
    fun hold(dx: Float, dy: Float, dz: Float) { held = Vec3(held.x + dx, held.y + dy, held.z + dz) }

    // shortcut: five objects keep it under a minute, raise it if players want the whole room
    fun startPlacing() { (app.screen as? Screen.Result)?.let { dispatch(AppEvent.StartPlacing(it.room.concepts.shuffled().take(5))) } }

    fun place() {
        val s = app.screen as? Screen.Placing ?: return
        val c = s.current ?: return
        if (!s.shown) dispatch(AppEvent.Placed(landing(c.id, held, spots(s.room))))
    }

    private fun route(room: Room): List<Concept> = walkOrder(room, placements(room), spots(room))

    /** Where every object of [room] stands now. */
    private fun spots(room: Room): Map<String, Vec3> =
        fitToView(placements(room)).placements.associate { p ->
            val o = offsets[p.conceptId] ?: Vec3(0f, 0f, 0f)
            p.conceptId to Vec3(p.position.x + o.x, p.position.y + o.y, p.position.z + o.z)
        }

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
        if (app.screen is Screen.Generating) dispatch(AppEvent.Home) // late results are dropped by the reducer
    }

    fun generate(topic: String) {
        dispatch(AppEvent.EnterTopic(topic))
        if (app.screen !is Screen.Generating) return
        val provider = effectiveProvider(); val key = savedKey // read on main, used on worker
        val mine = Runnable {
            timeout = null // a late answer no longer counts
            if (app.screen is Screen.Generating) {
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
        val HELD = Vec3(0f, 1.05f, -1.55f) // as far as the spots, so a drag moves it as much as the hand
        private const val KEY = "user_api_key"
        const val GENERATION_TIMEOUT_MS = 30_000L
        private var instance: LociUi? = null
        /** One UI state per process, so activity recreation (rotation, resume) keeps screen, room and moved panels. */
        fun get(context: Context): LociUi = instance ?: LociUi(context.applicationContext).also { instance = it }
    }
}

package io.github.alexdim06.loci.content

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import loci.quiz.walkOrder

/** Single source of truth for the UI: core's reducer state plus a few view-only fields. */
class LociUi(private val context: Context) {
    private val prefs = context.getSharedPreferences("loci", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private var generator: RoomGenerator? = null

    var app by mutableStateOf(AppState(hasKey = !prefs.getString(KEY, null).isNullOrBlank()))
        private set
    var revealed by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var provider by mutableStateOf<ProviderConfig>(Providers.GROQ)
    /** Per-concept drag offsets in metres (reset per room). */
    var offsets by mutableStateOf<Map<String, Vec3>>(emptyMap())
        private set
    private var movedIds = emptySet<String>()

    val demos: List<Room> by lazy { DemoRooms.all }
    val savedKey: String get() = prefs.getString(KEY, "") ?: ""

    fun placements(room: Room): List<Placement> = layoutRoom(room)

    fun dispatch(e: AppEvent) {
        val before = app.screen
        app = loci.flow.reduce(app, e)
        val after = app.screen
        if (after::class != before::class || (after is Screen.WalkTest && before is Screen.WalkTest && after.index != before.index)) revealed = false
        when {
            after is Screen.Exploring && before !is Screen.Exploring -> { offsets = emptyMap(); movedIds = emptySet(); Sfx.play(Sfx.Kind.SPAWN) }
            after is Screen.Result && before !is Screen.Result -> Sfx.play(Sfx.Kind.FINISH)
        }
        if (e is AppEvent.Answer && before is Screen.WalkTest && after !is Screen.Result) Sfx.play(if (e.correct) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
        if (e is AppEvent.Answer && after is Screen.Result) Sfx.play(if (e.correct) Sfx.Kind.CORRECT else Sfx.Kind.WRONG)
    }

    fun startTest() {
        val s = app.screen as? Screen.Exploring ?: return
        dispatch(AppEvent.StartTest(walkOrder(s.room, placements(s.room))))
    }

    fun move(conceptId: String, dx: Float, dy: Float, dz: Float) {
        val o = offsets[conceptId] ?: Vec3(0f, 0f, 0f)
        val n = Vec3(o.x + dx, o.y + dy, o.z + dz)
        offsets = offsets + (conceptId to n)
        if (conceptId !in movedIds && (n.x * n.x + n.y * n.y + n.z * n.z) > 0.03f * 0.03f) {
            movedIds = movedIds + conceptId
            dispatch(AppEvent.PanelMoved)
        }
    }

    fun saveKey(key: String) {
        prefs.edit().putString(KEY, key.trim()).apply()
        generator = null
        dispatch(AppEvent.KeySet(key.isNotBlank()))
    }

    fun generate(topic: String) {
        dispatch(AppEvent.EnterTopic(topic))
        if (app.screen !is Screen.Generating) return
        val gen = generator ?: RoomGenerator(provider, savedKey).also { generator = it }
        Thread {
            val r = runCatching { gen.generate(topic) }.getOrElse {
                GenResult.Fallback(DemoRooms.closestDemo(topic), FallbackKind.OFFLINE, "unexpected error")
            }
            val kind = (r as? GenResult.Fallback)?.kind
            main.post { dispatch(AppEvent.GenerationDone(topic.trim(), r.room, kind)) }
        }.start()
    }

    private companion object { const val KEY = "user_api_key" }
}

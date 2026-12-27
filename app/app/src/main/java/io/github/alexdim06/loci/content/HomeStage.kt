package io.github.alexdim06.loci.content

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import loci.ai.DemoRooms
import loci.flow.AppEvent
import loci.flow.Screen
import loci.layout.Vec3

private const val MAIN_ID = "main"
private const val GAP_ID = "gap"

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val density = LocalDensity.current
    val conv = LocalPhysicalLengthConverter.current
    val ui = LociUi.get(context)
    val models = remember { Models(context) }
    val scene = remember { Scene(ui, models, Voice(context)) }
    LaunchedEffect(Unit) { for (group in listOf("heart") + DemoRooms.all.map { it.id } + "spare") { models.load(group); scene.modelsReady(group) } }
    val hands = remember { Hands() }
    // Asked for only when the player taps "Use my hands"; an earlier yes counts.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ui.hands = if (it) HandsState.ON else HandsState.REFUSED }
    LaunchedEffect(Unit) { if (context.checkSelfPermission(HAND_PERMISSION) == PackageManager.PERMISSION_GRANTED) ui.hands = HandsState.ON }
    LaunchedEffect(ui.hands) { if (ui.hands == HandsState.ASKING) ask.launch(HAND_PERMISSION) }
    DisposableEffect(ui.hands == HandsState.ON) { if (ui.hands == HandsState.ON) hands.start(); onDispose { hands.stop() } }
    // The same for the room: one scan after a tap on "Use my furniture", then tracking stops.
    val askRoom = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ui.room = if (it) RoomState.SCANNING else RoomState.REFUSED }
    LaunchedEffect(ui.room) {
        if (ui.room == RoomState.SCANNING || ui.room == RoomState.RETURNING) withTimeoutOrNull(2000) { do delay(50) while (scene.recenter) } // the room must not move under the scan
        when (ui.room) {
            RoomState.ASKING -> if (context.checkSelfPermission(ROOM_PERMISSION) == PackageManager.PERMISSION_GRANTED) ui.room = RoomState.SCANNING else askRoom.launch(ROOM_PERMISSION)
            RoomState.SCANNING -> { val found = orNull { scanRoom(scene.root) }.orEmpty(); ui.furnished(found, if (found.isEmpty()) null else orNull { markRoom(scene.root, ui.marks) }) }
            RoomState.RETURNING -> { ui.returned(orNull { findMark(ui.seat?.anchor.orEmpty(), scene.root) }); ui.rescanned(orNull { scanRoom(scene.root) }.orEmpty()) }
            else -> {}
        }
    }
    DisposableEffect(Unit) { hands.watchHead(); onDispose { hands.stopHead() } }
    var lastDrag = 0L
    fun drag(id: String, dx: Float, dy: Float, dz: Float) {
        if (ui.app.screen is Screen.WalkTest) return
        val now = System.currentTimeMillis()
        if (now - lastDrag > 700) Sfx.play(Sfx.Kind.GRAB)
        lastDrag = now
        scene.drag(id)
        if (ui.app.screen is Screen.Placing) ui.hold(dx, dy, dz) else ui.move(id, dx, dy, dz)
    }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos {
            scene.tick(it / 1e9, hands.head(scene.root))
            if (ui.hands == HandsState.ON) {
                scene.hover = hands.step(scene.root, scene.grabbable) { id, d -> drag(id, d.x, d.y, d.z) }
                hands.held?.let { id -> ui.dispatch(AppEvent.Pick(id)) }
            }
        }
    }

    SpatialView(
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            detectSpatialTapGesture(context, TargetEntity.any { it.getName().startsWith(MARKER_ID) }) { v ->
                val id = v.targetEntity?.getName()?.removePrefix(MARKER_ID) ?: return@detectSpatialTapGesture
                if (hands.held != null) return@detectSpatialTapGesture
                if (ui.app.screen is Screen.WalkTest) ui.dispatch(AppEvent.Pick(id)) else ui.open(id)
            }
        }.pointerInput(Unit) {
            detectSpatialDragGesture(
                context = context,
                targetedToEntity = TargetEntity.any { it.getName().startsWith(MARKER_ID) },
            ) { v ->
                val name = v.targetEntity?.getName() ?: return@detectSpatialDragGesture
                val placing = (ui.app.screen as? Screen.Placing)?.takeIf { !it.shown }
                if (hands.held != null || (ui.app.screen !is Screen.Exploring && placing == null)) return@detectSpatialDragGesture
                fun m(px: Float) = with(density) { conv.dpToLength(px.toDp(), LengthUnit.Meters) }
                val d = v.dragAmount // as the player sees it: x is to their right, wherever they look (measured in the emulator)
                spin(Vec3(m(d.x), -m(d.y), m(d.z)), ui.heading).let { drag(name.removePrefix(MARKER_ID), it.x, it.y, it.z) }
            }
        },
        attachments = {
            AttachmentPanel(MAIN_ID) { MainPanel(ui) }
            AttachmentPanel(GAP_ID) { GapLabel(ui) }
            for (i in 0 until MAX_SLOTS) AttachmentPanel("c$i") { ConceptSlot(ui, models, i) }
        },
        update = { _, _ -> scene.sync() },
    ) { content, attachments ->
        scene.assemble()
        attachments.entity(MAIN_ID)?.let { scene.main.addChild(it) }
        attachments.entity(GAP_ID)?.let { scene.gap.addChild(it) }
        for (i in 0 until MAX_SLOTS) attachments.entity("c$i")?.let { scene.holders[i].addChild(it) }
        content.addEntity(scene.root)
    }
}

/** The room is a bonus: whatever goes wrong with it, the walk goes on. */
private suspend fun <T> orNull(f: suspend () -> T): T? = try { f() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("Loci", "room", e); null }

@Composable
private fun ConceptSlot(ui: LociUi, models: Models, i: Int) {
    val s = ui.app.screen
    val room = when (s) { is Screen.Exploring -> s.room; is Screen.WalkTest -> s.room; is Screen.Placing -> s.room; else -> null }
    val c = room?.concepts?.getOrNull(i)
    val test = s as? Screen.WalkTest
    if (c == null || room == null) { androidx.compose.foundation.layout.Box(Modifier.size(4.dp)); return }
    val near = ui.grabbed?.let { it == c.id } ?: (ui.facing == c.id || ui.openId == c.id)
    val told = (test?.picked != null && test.current.id == c.id) || (s is Screen.Placing && s.shown && s.current?.id == c.id)
    // In the test only the stone stays. Its name would give the answer away, unless there is no object to recognise.
    val bare = loci.model.Props.file(room, c) !in models
    // Only the card of the object the player looks at is there: a room full of small cards is a wall of text.
    if (if (s is Screen.Exploring) !near || ui.tops.isNotEmpty() else !told && !(test != null && bare)) { androidx.compose.foundation.layout.Box(Modifier.size(4.dp)); return }
    ConceptPanel(c, told = told, name = told || s is Screen.Exploring, image = near || told || bare, open = ui.openId == c.id) { if (s is Screen.Exploring) ui.open(c.id) }
}

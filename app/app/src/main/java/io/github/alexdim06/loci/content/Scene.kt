package io.github.alexdim06.loci.content

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import loci.flow.Screen
import loci.layout.Placement
import loci.layout.Vec3
import loci.model.Room

const val MAX_SLOTS = 12   // RoomValidator allows 3..12 concepts
const val MAX_LINKS = 16
const val DOTS = 10
const val MARKER_ID = "loci-marker-"
private val MARKER_OFF = Vec3(0.29f, 0.19f, 0.09f) // top-right corner of the panel, in front of it

private fun TransformComponent.set(p: Vec3, yaw: Float = 0f, scale: Float = 1f) {
    setPosition(Vector3(p.x, p.y, p.z)); setEulerAngles(EulerAngles(0f, yaw, 0f)); setScaleVector(Vector3(scale, scale, scale))
}
private fun Entity.tf() = components[TransformComponent::class.java]!!

private fun unlit(r: Float, g: Float, b: Float, a: Float = 1f) = UnlitMaterial.create().apply { setBaseColor(Color4(r, g, b, a)) }
private fun colorOf(c: androidx.compose.ui.graphics.Color) = unlit(c.red, c.green, c.blue)

private fun part(mesh: MeshResource, c: androidx.compose.ui.graphics.Color, at: Vec3 = Vec3(0f, 0f, 0f), roll: Float = 0f) =
    ModelEntity(mesh, colorOf(c)).also { it.tf().setPosition(Vector3(at.x, at.y, at.z)); it.tf().setEulerAngles(EulerAngles(0f, 0f, roll)) }

/** Marker shape keys from core's Markers.ALL, built from primitives only. */
fun buildMarker(shape: String, color: androidx.compose.ui.graphics.Color, id: String): Entity {
    val root = Entity()
    val s = 0.10f
    when (shape) {
        "cube" -> root.addChild(part(MeshResource.createBox(Vector3(s, s, s), 0.01f), color))
        "sphere" -> root.addChild(part(MeshResource.createSphere(s / 2), color))
        "pyramid" -> root.addChild(part(MeshResource.createCone(s, s / 2), color))
        "torus" -> root.addChild(part(MeshResource.createTorus(s / 2, s / 6), color))
        "cylinder" -> root.addChild(part(MeshResource.createCylinder(s, s / 3), color))
        "star" -> { // two crossed boxes
            root.addChild(part(MeshResource.createBox(Vector3(s, s * 0.4f, s * 0.2f), 0f), color))
            root.addChild(part(MeshResource.createBox(Vector3(s, s * 0.4f, s * 0.2f), 0f), color, roll = 90f))
            root.addChild(part(MeshResource.createBox(Vector3(s, s * 0.4f, s * 0.2f), 0f), color, roll = 45f))
        }
        "book" -> root.addChild(part(MeshResource.createBox(Vector3(s, s * 1.2f, s * 0.35f), 0.005f), color))
        else -> { // key: ring + shaft
            root.addChild(part(MeshResource.createTorus(s / 3, s / 8), color, Vec3(0f, s / 2, 0f)))
            root.addChild(part(MeshResource.createBox(Vector3(s / 6, s, s / 6), 0f), color, Vec3(0f, -s / 8, 0f)))
        }
    }
    root.setName(MARKER_ID + id)
    root.components.set(InteractableComponent())
    root.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createSphere(0.09f)), physicsMaterial = PhysicsMaterialResource()))
    return root
}

/** Owns every 3D entity; [sync] makes them match the UI state. Called from SpatialView.update on the main thread. */
class Scene(private val ui: LociUi) {
    val root = Entity()
    val main = Entity()
    val holders = List(MAX_SLOTS) { Entity() }
    private val markers = arrayOfNulls<Entity>(MAX_SLOTS)
    private val dots = List(MAX_LINKS * DOTS) { ModelEntity(MeshResource.createSphere(0.008f), unlit(1f, 0.93f, 0.8f, 0.85f)) }
    private var builtRoom: Room? = null
    private var placements: List<Placement> = emptyList()
    private var scales: List<Float> = emptyList()

    init { ui.settler = ::settle }

    /** After a drag stops: move the panel to the nearest free spot if it covers another one. */
    private fun settle(id: String) {
        if (ui.app.screen !is Screen.Exploring || placements.isEmpty()) return
        ui.setOffset(id, nudgeFree(placements, scales, ui.offsets, id))
    }

    fun assemble() {
        root.addChild(main)
        holders.forEach { root.addChild(it) }
        dots.forEach { root.addChild(it); it.enabled = false }
    }

    private fun rebuild(room: Room?) {
        markers.forEachIndexed { i, m -> m?.let { holders[i].removeChild(it); it.destroy(true) }; markers[i] = null }
        builtRoom = room
        val fit = room?.let { fitToView(ui.placements(it)) }
        placements = fit?.placements ?: emptyList()
        scales = fit?.scales ?: emptyList()
        room?.concepts?.forEachIndexed { i, c ->
            if (i >= MAX_SLOTS) return@forEachIndexed
            markers[i] = buildMarker(c.marker, Pal.group(c.group), c.id).also {
                holders[i].addChild(it); it.tf().set(MARKER_OFF)
            }
        }
    }

    fun sync() {
        val s = ui.app.screen
        val room = when (s) { is Screen.Exploring -> s.room; is Screen.WalkTest -> s.room; else -> null }
        if (room !== builtRoom) rebuild(room)
        val offsets = ui.offsets
        val currentId = (s as? Screen.WalkTest)?.current?.id
        val world = HashMap<String, Vec3>()
        val boxes = ArrayList<Triple<Vec3, Float, Float>>() // panel centre, yaw, scale, for keeping dots off text
        holders.forEachIndexed { i, h ->
            val c = room?.concepts?.getOrNull(i)
            val p = placements.firstOrNull { it.conceptId == c?.id }
            h.enabled = c != null && p != null
            if (c == null || p == null) return@forEachIndexed
            val scale = scales.getOrElse(placements.indexOf(p)) { 1f }
            val o = offsets[c.id] ?: Vec3(0f, 0f, 0f)
            val pos = Vec3(p.position.x + o.x, p.position.y + o.y, p.position.z + o.z)
            h.tf().set(pos, p.yawDeg, scale)
            markers[i]?.tf()?.set(MARKER_OFF, 0f, if (c.id == currentId) 1.9f else 1f)
            boxes += Triple(pos, p.yawDeg, scale)
            world[c.id] = localToRoom(pos, p.yawDeg, Vec3(MARKER_OFF.x * scale, MARKER_OFF.y * scale, MARKER_OFF.z * scale))
        }
        var d = 0
        if (room != null && s is Screen.Exploring) {
            for (l in room.links) {
                val a = world[l.from]; val b = world[l.to]
                if (a == null || b == null || d + DOTS > dots.size) continue
                linkDots(a, b, DOTS).filter { q -> boxes.none { insidePanel(q, it.first, it.second, it.third) } }.forEach { dots[d].enabled = true; dots[d].tf().setPosition(Vector3(it.x, it.y, it.z - 0.03f)); d++ }
            }
        }
        for (i in d until dots.size) dots[i].enabled = false
        // Big screens sit straight ahead. During exploring/test the control/question panel has a fixed spot above the
        // fitted panel block (elevation ~+18 deg, 1.4 m away), so it never covers a concept panel.
        val hud = s is Screen.Exploring || s is Screen.WalkTest
        main.tf().set(if (hud) Vec3(0f, 1.5f + 1.4f * 0.31f, -1.33f) else Vec3(0f, 1.45f, -1.6f), 0f, if (hud) 0.5f else 1f)
    }
}

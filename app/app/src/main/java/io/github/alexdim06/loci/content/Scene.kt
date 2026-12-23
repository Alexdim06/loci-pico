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
import loci.layout.growth
import loci.model.Props
import loci.model.Room

const val MAX_SLOTS = 12   // RoomValidator allows 3..12 concepts
const val MAX_LINKS = 16
const val DOTS = 10
const val MARKER_ID = "loci-marker-"
private val MARKER_OFF = Vec3(0.29f, 0.19f, 0.09f) // top-right corner of the panel, in front of it
private val OBJECT_OFF = Vec3(0.21f, 0.27f, 0.06f) // 3D memory objects are bigger, so they stand on the panel's top edge
private val TEST_OFF = Vec3(0f, 0.22f, 0.06f)      // walk test: the object alone in its place
private val ASKED_OFF = Vec3(0f, 0.40f, 0.02f)     // the object being asked about, raised so its label stays readable
private const val OBJECT_SIZE = 0.26f
private const val SEATED_CARD = 0.55f              // cards on furniture are small, so neighbours on one table stay apart
private const val HEART_SIZE = 0.36f
private const val HUD = 0.68f
private const val READING = 1.5f                   // an open card is for reading, so it grows

private fun TransformComponent.set(p: Vec3, yaw: Float = 0f, scale: Float = 1f) {
    setPosition(Vector3(p.x, p.y, p.z)); setEulerAngles(EulerAngles(0f, yaw, 0f)); setScaleVector(Vector3(scale, scale, scale))
}
private fun Entity.tf() = components[TransformComponent::class.java]!!

private fun unlit(r: Float, g: Float, b: Float, a: Float = 1f) = UnlitMaterial.create().apply { setBaseColor(Color4(r, g, b, a)) }
private fun colorOf(c: androidx.compose.ui.graphics.Color) = unlit(c.red, c.green, c.blue)

private fun part(mesh: MeshResource, c: androidx.compose.ui.graphics.Color, at: Vec3 = Vec3(0f, 0f, 0f), roll: Float = 0f) =
    ModelEntity(mesh, colorOf(c)).also { it.tf().setPosition(Vector3(at.x, at.y, at.z)); it.tf().setEulerAngles(EulerAngles(0f, 0f, roll)) }

/** The concept's 3D memory object, or for rooms without models a marker shape from core's Markers.ALL. */
fun buildMarker(shape: String, color: androidx.compose.ui.graphics.Color, id: String, model: Entity? = null): Entity {
    val root = Entity()
    val s = 0.10f
    if (model != null) root.addChild(model.also { it.tf().set(Vec3(0f, 0f, 0f), 0f, OBJECT_SIZE) }) else when (shape) {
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
    root.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createSphere(if (model != null) OBJECT_SIZE / 2 else 0.09f)), physicsMaterial = PhysicsMaterialResource()))
    return root
}

/** Owns every 3D entity; [sync] makes them match the UI state. Called from SpatialView.update on the main thread. */
class Scene(private val ui: LociUi, private val models: Models) {
    val root = Entity()
    val main = Entity()
    val holders = List(MAX_SLOTS) { Entity() }
    private val markers = arrayOfNulls<Entity>(MAX_SLOTS)
    private val dots = List(MAX_LINKS * DOTS) { ModelEntity(MeshResource.createSphere(0.008f), unlit(1f, 0.93f, 0.8f, 0.85f)) }
    private val heart = Entity()
    private val glows = HashMap<String, Glow>()
    private var spinning: Entity? = null
    private var lastAsked: String? = null
    private val objects = HashSet<Entity>()
    private var builtRoom: Room? = null
    private var placements: List<Placement> = emptyList()
    private var scales: List<Float> = emptyList()

    /** What a hand can take right now: object id to where it stands. */
    var grabbable: Map<String, Vec3> = emptyMap()
        private set
    /** The object under an open hand; it grows a little. */
    var hover: String? = null
        set(v) { if (field != v) { field = v; sync() } }

    init { ui.settler = ::settle }

    /** After a drag stops: move the panel to the nearest free spot if it covers another one. */
    private fun settle(id: String) {
        if (ui.app.screen !is Screen.Exploring || placements.isEmpty()) return
        if (ui.seated) {
            val base = placements.firstOrNull { it.conceptId == id }?.position ?: return
            ui.landed(base + (ui.offsets[id] ?: return))?.let { ui.setOffset(id, it - base) }
            return
        }
        ui.setOffset(id, nudgeFree(placements, scales, ui.offsets, id))
    }

    fun assemble() {
        root.addChild(main)
        holders.forEach { root.addChild(it) }
        dots.forEach { root.addChild(it); it.enabled = false }
        root.addChild(heart)
        heart.enabled = false
    }

    /** Called after each group of models is in memory: assembles the heart and swaps the plain markers for the objects. */
    fun modelsReady(group: String) {
        for (p in HEART_PARTS) if (p !in glows) models["heart_$p"]?.let { heart.addChild(it); glows[p] = Glow(it) }
        if (builtRoom?.let { r -> r.concepts.any { Props.file(r, it).startsWith("${group}_") } } == true) rebuild(builtRoom) // other rooms are left alone, so a drag is not interrupted
        sync()
    }

    /** Every frame: the heart beats at about 70 a minute and the object being asked about turns slowly. */
    fun tick(seconds: Double) {
        if (heart.enabled) {
            val size = HEART_SIZE * beat(seconds)
            heart.tf().setScaleVector(Vector3(size, size, size))
        }
        spinning?.tf()?.setEulerAngles(EulerAngles(0f, (35 * kotlin.math.sin(seconds * 1.2)).toFloat(), 0f))
    }

    private val lows = HashMap<Entity, Float>()
    /** How far under its centre an object of normal size reaches, in metres (a negative number). */
    private fun lowest(model: Entity) = lows.getOrPut(model) { model.getVisualBounds(model).min.y * OBJECT_SIZE }

    private fun rebuild(room: Room?) {
        markers.forEachIndexed { i, m -> m?.let {
            holders[i].removeChild(it)
            it.getChildren().forEach { c -> if (c in objects) it.removeChild(c) } // models are loaded once and reused
            it.destroy(true)
        }; markers[i] = null }
        objects.clear()
        builtRoom = room
        val fit = room?.let { fitToView(ui.placements(it)) }
        placements = fit?.placements ?: emptyList()
        scales = fit?.scales ?: emptyList()
        room?.concepts?.forEachIndexed { i, c ->
            if (i >= MAX_SLOTS) return@forEachIndexed
            val model = models[Props.file(room, c)]?.also { objects += it }
            markers[i] = buildMarker(c.marker, Pal.group(c.group), c.id, model).also {
                holders[i].addChild(it); it.tf().set(MARKER_OFF)
            }
        }
    }

    fun sync() {
        val s = ui.app.screen
        val room = when (s) { is Screen.Exploring -> s.room; is Screen.WalkTest -> s.room; is Screen.Placing -> s.room; else -> null }
        if (room !== builtRoom) rebuild(room)
        val offsets = ui.offsets
        val placing = s as? Screen.Placing
        val testing = s is Screen.WalkTest || placing != null
        val back = placing?.items?.take(placing.landings.size)?.map { it.id }.orEmpty() // these stand in the room again
        val currentId = (s as? Screen.WalkTest)?.current?.id
        spinning = null
        val asked = currentId.takeIf { it != lastAsked }; lastAsked = currentId
        heart.enabled = room?.id == "human_heart" && glows.isNotEmpty()
        heart.tf().setPosition(Vector3(-0.53f, 2.0f, -1.24f))
        glows.forEach { (id, g) -> g.set(id == currentId) }
        val seated = ui.seated
        val world = HashMap<String, Vec3>()
        val boxes = ArrayList<Triple<Vec3, Float, Float>>() // panel centre, yaw, scale, for keeping dots off text
        holders.forEachIndexed { i, h ->
            val c = room?.concepts?.getOrNull(i)
            val p = placements.firstOrNull { it.conceptId == c?.id }
            val inHand = placing != null && !placing.shown && placing.current?.id == c?.id
            h.enabled = c != null && p != null && (placing == null || inHand || c.id in back)
            if (c == null || p == null) return@forEachIndexed
            val o = offsets[c.id] ?: Vec3(0f, 0f, 0f)
            val open = ui.openId == c.id
            val scale = (if (seated) SEATED_CARD * growth(if (inHand) ui.held else p.position + o) else scales.getOrElse(placements.indexOf(p)) { 1f }) * if (open && !seated) READING else 1f
            val near = if (open && !seated) 0.8f else 1f // an open card is taller, so it comes forward over its neighbours
            val pos = if (inHand) ui.held else Vec3((p.position.x + o.x) * near, 1.5f + (p.position.y + o.y - 1.5f) * near, (p.position.z + o.z) * near)
            val lift = if (seated && (open || c.id == currentId)) 0.2f * growth(pos) else 0f // a taller card must not cover its object
            val yaw = if (seated) facing(pos) else if (inHand) 0f else p.yawDeg
            h.tf().set(pos + Vec3(0f, lift, 0f), yaw, scale)
            val model = models[Props.file(room, c)]
            val grow = (if (seated) (if (c.id == currentId) 1.3f else 1f) else if (c.id == currentId) 1.8f else if (testing) 1.3f else 1f) * if (c.id == hover) 1.15f else 1f
            // On furniture the object keeps its place on every screen: its lowest point touches the surface.
            val off = if (seated) Vec3(0f, (-SEAT - lift / growth(pos) - (if (model != null) lowest(model) else -0.05f) * grow) / SEATED_CARD, 0f)
                else if (c.id == currentId || (placing?.shown == true && c.id == placing.current?.id)) ASKED_OFF else if (testing) TEST_OFF else if (model != null) OBJECT_OFF else MARKER_OFF
            markers[i]?.tf()?.set(off, 0f, if (seated) grow / SEATED_CARD else if (open) grow / READING else grow)
            if (c.id == currentId) spinning = markers[i]
            if (c.id == asked) markers[i]?.let { Sfx.play(Sfx.Kind.ASK, it) }
            boxes += Triple(pos + Vec3(0f, lift, 0f), yaw, scale)
            world[c.id] = localToRoom(pos + Vec3(0f, lift, 0f), yaw, Vec3(off.x * scale, off.y * scale, off.z * scale))
        }
        grabbable = if (s is Screen.Exploring) world.toMap() else if (placing != null && !placing.shown) world.filterKeys { it == placing.current?.id } else emptyMap()
        var d = 0
        if (room != null && s is Screen.Exploring) {
            for (l in room.links) {
                val a = world[l.from]; val b = world[l.to]
                if (a == null || b == null || d + DOTS > dots.size) continue
                linkDots(a, b, DOTS).filter { q -> boxes.none { insidePanel(q, it.first, it.second, it.third) } }.forEach { dots[d].enabled = true; dots[d].tf().setPosition(Vector3(it.x, it.y, it.z - 0.03f)); d++ }
            }
        }
        if (placing?.shown == true) world[placing.current?.id]?.let { a -> // from the real spot to where the player put it
            linkDots(a, Vec3(ui.held.x, ui.held.y + if (seated) -SEAT / 2 else TEST_OFF.y, ui.held.z), DOTS).forEach { dots[d].enabled = true; dots[d].tf().setPosition(Vector3(it.x, it.y, it.z)); d++ }
        }
        for (i in d until dots.size) dots[i].enabled = false
        // Big screens sit straight ahead. During exploring/test the control/question panel has a fixed spot above the
        // fitted panel block (elevation ~+22 deg, 1.4 m away), so it never covers a concept panel.
        val hud = s is Screen.Exploring || s is Screen.WalkTest || placing != null
        main.tf().set(if (hud) Vec3(0f, 1.5f + 1.4f * 0.44f, -1.33f) else Vec3(0f, 1.45f, -1.6f), 0f, if (hud) HUD else 1f)
    }
}

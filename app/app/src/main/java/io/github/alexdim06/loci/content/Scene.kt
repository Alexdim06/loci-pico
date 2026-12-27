package io.github.alexdim06.loci.content

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import loci.flow.Screen
import loci.flow.awake
import loci.layout.Placement
import loci.layout.Surface
import loci.layout.Vec3
import loci.layout.arcBetween
import loci.layout.around
import loci.layout.closes
import loci.layout.growth
import loci.layout.heading
import loci.layout.layoutRoom
import loci.layout.turn
import loci.model.Props
import loci.model.Room

const val MAX_SLOTS = 12   // RoomValidator allows 3..12 concepts
const val MARKER_ID = "loci-marker-"
private const val STREAMS = 13    // one from each object to the next, and one more through the player
private const val DOTS = 24
private const val OBJECT_SIZE = 0.26f
private const val CARD = 0.8f
private const val SEATED_CARD = 0.55f              // cards on furniture are small, so neighbours on one table stay apart
private const val HEART_SIZE = 0.36f
private const val HUD = 0.68f
private const val READING = 1.3f                   // an open card is for reading, so it grows
private const val OBJECT_UP = 0.46f                // the object floats this far above the middle of its card
private const val GROWN = 1.7f                     // and is this much larger in the ring than on furniture
private const val STAND = 0.2f                     // radius of the little shelf under every object
private const val BEAM = 28
private const val CHIPS = 18
private val BEFORE_LUNGS = setOf(null, "right_atrium", "tricuspid", "right_ventricle") // the blood is dark until it has been there
private val CHEST = Vec3(0f, 1.0f, -0.45f)         // where the blood reaches the player

private fun TransformComponent.set(p: Vec3, yaw: Float = 0f, scale: Float = 1f) {
    setPosition(Vector3(p.x, p.y, p.z)); setEulerAngles(EulerAngles(0f, yaw, 0f)); setScaleVector(Vector3(scale, scale, scale))
}
private fun Entity.tf() = components[TransformComponent::class.java]!!

private fun unlit(r: Float, g: Float, b: Float, a: Float = 1f) = UnlitMaterial.create().apply { setBaseColor(Color4(r, g, b, a)) }
private fun colorOf(c: androidx.compose.ui.graphics.Color) = unlit(c.red, c.green, c.blue)

private fun part(mesh: MeshResource, c: androidx.compose.ui.graphics.Color, at: Vec3 = Vec3(0f, 0f, 0f), roll: Float = 0f) =
    ModelEntity(mesh, colorOf(c)).also { it.tf().setPosition(Vector3(at.x, at.y, at.z)); it.tf().setEulerAngles(EulerAngles(0f, 0f, roll)) }

/** The concept's 3D memory object, or for rooms without models a marker shape from core's Markers.ALL. */
private fun buildBody(shape: String, color: androidx.compose.ui.graphics.Color, model: Entity?): Entity {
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
    return root
}

private fun glass(a: Float) = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply { setBaseColor(Color4(1f, 0.72f, 0.32f, 1f)); setOpacity(a); setDepthWrite(false) }

/** What the player points at and grabs. It keeps still while the body in it moves. */
private fun buildMarker(id: String, body: Entity, big: Boolean): Entity = Entity().also {
    it.addChild(body)
    it.setName(MARKER_ID + id)
    it.components.set(InteractableComponent())
    it.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createSphere(if (big) OBJECT_SIZE / 2 else 0.09f)), physicsMaterial = PhysicsMaterialResource()))
}

/** Blood or light flowing from one object to the next; a null end is the player. */
private class Stream(val from: String?, val to: String?)

/** Owns every 3D entity; [sync] makes them match the UI state, [tick] moves them. Called on the main thread. */
class Scene(private val ui: LociUi, private val models: Models, private val voice: Voice) {
    val root = Entity()
    val main = Entity()
    val holders = List(MAX_SLOTS) { Entity() }
    private val markers = arrayOfNulls<Entity>(MAX_SLOTS)
    private val bodies = arrayOfNulls<Entity>(MAX_SLOTS)   // the part of a marker that moves when it is awake
    private val skins = arrayOfNulls<Skin>(MAX_SLOTS)
    private val motions = Array(MAX_SLOTS) { Motion.SWAY }
    private val drop = MeshResource.createSphere(0.02f).also { it.toGlobal() }
    private val dark = unlit(0.52f, 0.05f, 0.12f).also { it.toGlobal() }
    private val bright = unlit(1f, 0.16f, 0.14f).also { it.toGlobal() }
    private val light = unlit(1f, 0.78f, 0.42f).also { it.toGlobal() }
    private val dots = List(STREAMS * DOTS) { ModelEntity(drop, light) }
    private val ruler = List(24) { ModelEntity(drop, light) }   // from where the player put it to where it was
    /** Every object stands on a small round shelf with a rim that lights up while the player faces it, so nothing hangs in the air. */
    private val board = MeshResource.createCylinder(0.016f, STAND).also { it.toGlobal() }
    private val rim = MeshResource.createCylinder(0.007f, STAND + 0.012f).also { it.toGlobal() }
    private val wood = PhysicallyBasedMaterial.create().apply { setBaseColor(Color4(0.30f, 0.18f, 0.10f, 1f)); setMetallic(0f); setRoughness(0.55f); toGlobal() }
    private val brass = PhysicallyBasedMaterial.create().apply { setBaseColor(Color4(0.62f, 0.44f, 0.18f, 1f)); setMetallic(0.6f); setRoughness(0.4f); toGlobal() }
    private val stands = List(MAX_SLOTS) { ModelEntity(board, wood) }
    private val rims = List(MAX_SLOTS) { ModelEntity(rim, brass) }
    private val rimLit = BooleanArray(MAX_SLOTS)
    /** What the player just pointed at: a line of light goes there, and a right answer breaks the stone. */
    private val green = unlit(0.36f, 0.84f, 0.54f).also { it.toGlobal() }
    private val beam = List(BEAM) { ModelEntity(drop, light) }
    private val basalt = unlit(0.20f, 0.21f, 0.25f).also { it.toGlobal() }
    private val chips = MeshResource.createBox(Vector3(0.035f, 0.028f, 0.03f), 0f).also { it.toGlobal() }.let { m -> List(CHIPS) { ModelEntity(m, basalt) } }
    private var pointed: Pair<String, Boolean>? = null
    private var pointedAt = -9.0
    private var arrived = true          // the object stays stone until the light reaches it
    /** While an object is dragged: a line of light from the hand, dots down to the spot under it, and a lit disc on that spot. */
    private var dragged get() = ui.grabbed; set(v) { ui.grabbed = v }
    private val plumb = List(12) { ModelEntity(drop, light) }
    private val pane = glass(0.2f).also { it.toGlobal() }
    private val foot = ModelEntity(MeshResource.createCylinder(0.004f, STAND).also { it.toGlobal() }, pane)
    private val hoop = Entity().also { h -> repeat(28) { k -> h.addChild(ModelEntity(drop, light).also { d -> d.tf().set(around(k * 360f / 28, STAND + 0.02f, 0f), 0f, 0.45f) }) } }
    /** "Where was it?": a see-through copy where the player put the object, and the distance written on the line to its own place. */
    private val ghost = Entity()
    private var ghostOf: Entity? = null
    val gap = Entity()
    /** The furniture just found glows, then the objects fly onto it from where they were. */
    private val lamps = Entity()
    private var arrival: List<Surface> = emptyList()
    private var arrivalAt = 0.0
    private var origins: Map<String, Vec3> = emptyMap()
    private var landedCount = 0
    private val ups = FloatArray(MAX_SLOTS)   // how far above the middle of its card each object floats
    private val heart = Entity()
    private val glows = HashMap<String, Skin>()
    private val modelSkins = HashMap<Entity, Skin>()
    private var builtRoom: Room? = null
    private var placements: List<Placement> = emptyList()
    private var streams: List<Stream> = emptyList()
    private var awake: Set<String> = emptySet()
    private var alive = false           // everything is awake
    private var finale = false
    private var inHand = -1
    private var hudYaw = 0f
    private var following = false
    private var lastTick = 0.0
    private var lastBeat = 0L
    private var asked: Pair<String, String?>? = null
    /** Where each object stands, by idea. */
    private val world = HashMap<String, Vec3>()

    /** What a hand can take or point at right now: object id to where it stands. */
    val grabbable: Map<String, Vec3>
        get() = when (val s = ui.app.screen) {
            is Screen.Exploring, is Screen.WalkTest -> world
            is Screen.Placing -> if (s.shown) emptyMap() else world.filterKeys { it == s.current?.id }
            else -> emptyMap()
        }
    /** The object under an open hand; it grows a little. */
    var hover: String? = null
        set(v) { if (field != v) { field = v; sync() } }

    init { ui.settler = ::settle }

    /** The player pulls [id]. Lasts until [settle]. */
    fun drag(id: String) {
        if (dragged == id || ui.app.screen !is Screen.Exploring) return
        dragged = id
        beam.forEach { it.components.set(ModelComponent(drop, light)) }
        sync()
    }

    /** After a drag stops: move the card to the nearest free spot if it covers another one. */
    private fun settle(id: String) {
        dragged = null
        Sfx.play(Sfx.Kind.DROP)
        if (ui.app.screen !is Screen.Exploring || placements.isEmpty()) return
        if (ui.seated) {
            val base = placements.firstOrNull { it.conceptId == id }?.position ?: return
            ui.landed(base + (ui.offsets[id] ?: return))?.let { ui.setOffset(id, it - base) }
            return
        }
        ui.setOffset(id, nudgeFree(placements, CARD, ui.offsets, id))
    }

    fun assemble() {
        root.addChild(main)
        holders.forEach { root.addChild(it) }
        (ruler + beam + chips + plumb + foot + hoop + ghost + lamps).forEach { root.addChild(it); it.enabled = false }
        root.addChild(gap) // never switched off: a panel that starts switched off stays blank
        holders.forEachIndexed { i, h -> h.addChild(stands[i]); stands[i].addChild(rims[i]) }
        dots.forEachIndexed { k, it -> root.addChild(it); it.enabled = false; it.tf().setEulerAngles(EulerAngles(k * 47f % 360, 0f, k * 71f % 360)) }
        root.addChild(heart)
        heart.enabled = false
    }

    /** Called after each group of models is in memory: assembles the heart and swaps the plain markers for the objects. */
    fun modelsReady(group: String) {
        for (p in HEART_PARTS) if (p !in glows) models["heart_$p"]?.let { heart.addChild(it); glows[p] = Skin(it) }
        if (builtRoom?.let { r -> r.concepts.any { Props.file(r, it).startsWith("${group}_") } } == true) rebuild(builtRoom) // other rooms are left alone, so a drag is not interrupted
        sync()
    }

    /** True until the first look at the head after a room opens. */
    var recenter = false
        private set
    private var rootAt = Vec3(0f, 0f, 0f)
    private var rootYaw = 0f
    /** The player becomes the middle of the room, and the first object stands straight ahead of them. */
    private fun center(head: Head) {
        recenter = false
        val up = if (head.at.y > 0.5f) head.at.y - 1.5f else 0f // the emulator reports 0 for eyes it draws at 1.5 m
        rootAt = rootAt + spin(Vec3(head.at.x, up, head.at.z), rootYaw)
        rootYaw += head.looking; hudYaw = 0f; ui.heading = 0f
        root.tf().set(rootAt, -rootYaw)
        placeMain()
    }
    /** Every frame. [head] is null while the headset does not say. */
    fun tick(seconds: Double, head: Head?) {
        val dt = (seconds - lastTick).coerceIn(0.0, 0.1).toFloat(); lastTick = seconds
        if (head != null) { if (recenter) center(head) else { ui.heading = head.looking; follow(head.looking, dt) } }
        if (arrival.isEmpty()) look(seconds)
        if (inHand >= 0) holders[inHand].tf().let { val p = ui.carried; it.setPosition(Vector3(p.x, p.y, p.z)); it.setEulerAngles(EulerAngles(0f, facing(p), 0f)) }
        if (heart.enabled) {
            val size = (if (finale) HEART_SIZE * 1.35f else HEART_SIZE) * if (alive) beat(seconds) else 1f
            heart.tf().setScaleVector(Vector3(size, size, size))
        }
        val room = builtRoom ?: return
        val n = room.concepts.size
        room.concepts.forEachIndexed { i, c ->
            val body = bodies.getOrNull(i) ?: return@forEachIndexed
            val p = if (c.id in awake) pose(motions[i], seconds, i * 0.37f) else Pose()
            val since = if (pointed?.first == c.id) seconds - pointedAt - 0.25 else -1.0 // when the light arrives
            val k = (if (finale) beat(seconds - i * 0.25 / n) * 1.06f else 1f) * if (pointed?.second == true) spring(since) else 1f // the beat runs round the room
            val lean = if (pointed?.second == false) shake(since) else 0f
            body.tf().apply {
                setPosition(Vector3(p.dx, p.dy, 0f)); setEulerAngles(EulerAngles(0f, p.yaw, p.roll + lean)); setScaleVector(Vector3(p.wide * k, p.tall * k, p.wide * k))
            }
        }
        flow(seconds)
        measure()
        point(seconds)
        pull()
        land(seconds)
        (seconds * 70 / 60).toLong().let { if (it != lastBeat) { lastBeat = it; if (finale) Sfx.play(Sfx.Kind.BEAT) } } // from everywhere: the player is inside it
    }

    /** The panel comes along when the player turns away from it, and stays still otherwise. */
    private fun follow(heading: Float, dt: Float) {
        val away = turn(hudYaw, heading)
        if (abs(away) > 18) following = true
        if (!following) return
        hudYaw += away * (dt * 4).coerceAtMost(1f)
        if (abs(turn(hudYaw, heading)) < 1) following = false
        placeMain()
    }

    private fun placeMain() {
        // Big screens sit straight ahead. While objects stand around, the panel is above them (elevation about 24 degrees),
        // so it never covers one.
        val hud = builtRoom != null
        main.tf().set(if (hud) around(hudYaw, 1.33f, 1.5f + 1.4f * 0.44f) else around(hudYaw, 1.6f, 1.45f), -hudYaw, if (hud) HUD else 1f)
        heart.tf().setPosition(around(hudYaw - 23, if (finale) 1.45f else 1.35f, 2.0f).let { Vector3(it.x, it.y, it.z) })
    }

    /** Which object the player faces, and which way the next one is. */
    private var glanced: String? = null
    private var glancedAt = 0.0
    private fun look(seconds: Double) {
        val s = ui.app.screen
        fun off(id: String) = world[id]?.let { turn(ui.heading, heading(it)) }
        val near = if (s !is Screen.Exploring && s !is Screen.WalkTest && s !is Screen.Result) null else world.keys.minByOrNull { abs(off(it)!!) }?.takeIf { abs(off(it)!!) < 15 }
        if (near != glanced) { glanced = near; glancedAt = seconds }
        if (near != ui.facing && seconds - glancedAt > 0.3) { // passing by does not count as looking
            val first = s is Screen.Exploring && near != null && near !in ui.met
            ui.face(near)
            if (first) builtRoom?.let { r -> r.concepts.firstOrNull { it.id == near }?.let { c -> voice.name(r, c, markers[r.concepts.indexOf(c)]) } }
        }
        val next = when (s) {
            is Screen.Exploring -> s.room.concepts.firstOrNull { it.id !in ui.met }?.id
            is Screen.WalkTest -> s.current.id.takeIf { s.picked != null && !s.right }
            is Screen.Placing -> s.current?.id.takeIf { s.shown && !s.landings.last().right }
            else -> null
        }
        ui.turning = next?.let(::off)?.let { if (it > 22) 1 else if (it < -22) -1 else 0 } ?: 0
    }

    private fun flow(seconds: Double) {
        streams.forEachIndexed { i, st ->
            val a = if (st.from == null) CHEST else world[st.from]; val b = if (st.to == null) CHEST else world[st.to]
            val on = a != null && b != null && builtRoom != null && inHand < 0 && dragged == null && arrival.isEmpty() && ui.app.screen !is Screen.Placing &&
                (if (st.from == null || st.to == null) finale else st.from in awake && st.to in awake)
            show(i, on)
            if (on) for (k in 0 until DOTS) {
                val dot = dots[i * DOTS + k]
                // the beat pushes the stream: it runs, slows, and runs again
                val t = ((k + (seconds * 70 / 60 + (beat(seconds) - 1) * 4)) / DOTS % 1.0).toFloat()
                val p = arcBetween(a!!, b!!, t)
                val size = (if (finale) 1.5f else 1f) * (0.6f + 0.2f * (k % 3)) * minOf(1f, t * 8, (1 - t) * 8)
                val v = size.coerceAtLeast(0.01f)
                dot.tf().apply { // a flat disc, like a blood cell
                    setPosition(Vector3(p.x, p.y + 0.03f * ((k * 7) % 5 - 2) / 2, p.z)); setScaleVector(Vector3(v, v * 0.4f, v))
                }
            }
        }
        for (i in streams.size until STREAMS) show(i, false)
    }
    private val shown = BooleanArray(STREAMS)
    private fun show(i: Int, on: Boolean) { if (shown[i] != on) { shown[i] = on; for (k in 0 until DOTS) dots[i * DOTS + k].enabled = on } }

    /** After an answer in "Where was it?": a line of dots from the player's spot to the real one, so the distance is seen, not only read. */
    private fun measure() {
        val s = ui.app.screen as? Screen.Placing
        val to = s?.current?.takeIf { s.shown }?.let { world[it.id] }
        // The held object floats above the point that is measured, by as much as it does in its own place.
        val base = placements.firstOrNull { it.conceptId == s?.current?.id }?.let { it.position + (ui.offsets[it.conceptId] ?: Vec3(0f, 0f, 0f)) }
        val from = ui.carried.let { if (to == null || base == null) it else Vec3(it.x, it.y + to.y - base.y, it.z) }
        ruler.forEachIndexed { k, dot ->
            dot.enabled = to != null
            if (to == null) return@forEachIndexed
            val p = arcBetween(from, to, k / (ruler.size - 1f)) // round the player, never through them
            val near = 0.85f // just in front of the objects, so none of them hides it
            val size = 0.7f
            dot.tf().apply { setPosition(Vector3(p.x * near, EYE + (p.y - EYE) * near, p.z * near)); setScaleVector(Vector3(size, size, size)) }
        }
        // Nearly on the spot the copy would only sit inside the object.
        val model = s?.current?.takeIf { to != null && s.landings.last().cm > 12 }?.let { models[Props.file(s.room, it)] }
        if (model !== ghostOf) {
            ghost.getChildren().toList().forEach { ghost.removeChild(it); it.destroy(true) }
            ghostOf = model
            model?.clone(Entity.CloneOptions())?.let { it.tf().set(Vec3(0f, 0f, 0f), 0f, OBJECT_SIZE); ghost.addChild(it) }
            ghost.components.set(OpacityControllerComponent(0.4f))
        }
        ghost.enabled = model != null
        if (model != null) ghost.tf().set(from, facing(from), if (ui.seated) growth(from) else GROWN)
        // In the middle of a short line, close to the player's spot on a long one, so it is always in view.
        if (to != null) arcBetween(from, to, minOf(0.5f, 40f / s.landings.last().cm)).let { m -> gap.tf().set(Vec3(m.x * 0.8f, EYE + (m.y - EYE) * 0.8f + 0.1f, m.z * 0.8f), facing(m), 0.8f) }
    }

    /** What shows that an object is held, and where it will land. */
    private fun pull() {
        val at = dragged?.let(world::get)
        foot.enabled = at != null; hoop.enabled = at != null
        if (at == null) { plumb.forEach { it.enabled = false }; return }
        val from = spin(Vec3(0.22f, 1.12f, -0.5f), ui.heading)
        beam.forEachIndexed { k, dot -> val u = (k + 1f) / BEAM * 0.94f; dot.enabled = true; dot.tf().set(Vec3(from.x + (at.x - from.x) * u, from.y + (at.y - from.y) * u, from.z + (at.z - from.z) * u), 0f, 0.4f) }
        val to = ui.under(at).let { Vec3(it.x, it.y + 0.012f, it.z) }
        val wide = if (ui.seated) 0.55f * growth(to) else 1f
        foot.tf().set(to, 0f, wide); hoop.tf().set(to, 0f, wide)
        plumb.forEachIndexed { k, dot -> val u = (k + 1f) / (plumb.size + 1); dot.enabled = at.y - to.y > 0.2f; dot.tf().set(Vec3(to.x, at.y + (to.y - at.y) * u, to.z), 0f, 0.35f) }
    }

    /** One lit top after another, then one object after another flies to its place. */
    private fun arrive() {
        lamps.getChildren().toList().forEach { lamps.removeChild(it); it.destroy(true) }
        arrival = ui.tops; arrivalAt = lastTick; landedCount = 0
        lamps.enabled = arrival.isNotEmpty()
        for (s in arrival) {
            val top = Entity(); lamps.addChild(top); top.enabled = false
            val corners = s.triangles.flatMap { t -> (t + t.reversed()).map { Vector3(it.x, it.y + 0.006f, it.z) } } // seen from both sides
            top.addChild(ModelEntity(MeshResource.createWithMeshModel(MeshModel(corners, corners.indices.toList()), name = "top"), pane))
            for ((a, b) in s.outline()) {
                val long = kotlin.math.hypot(b.x - a.x, b.z - a.z)
                top.addChild(ModelEntity(MeshResource.createBox(Vector3(long, 0.012f, 0.012f), 0f), light).also { it.tf().set(Vec3((a.x + b.x) / 2, s.y + 0.01f, (a.z + b.z) / 2), Math.toDegrees(kotlin.math.atan2(-(b.z - a.z), b.x - a.x).toDouble()).toFloat()) })
            }
        }
    }
    private fun land(seconds: Double) {
        if (arrival.isEmpty()) return
        val room = builtRoom ?: return
        val t = seconds - arrivalAt
        lamps.getChildren().forEachIndexed { i, top -> top.enabled = t > 0.18 * i }
        val start = 0.9 + 0.18 * arrival.size
        room.concepts.forEachIndexed { i, c ->
            val to = world[c.id]; val from = origins[c.id]; val m = markers.getOrNull(i)
            if (to == null || from == null || m == null || i < landedCount) return@forEachIndexed
            val p = flight(from, to, ((t - start - 0.32 * i) / 0.55).toFloat())
            val scale = SEATED_CARD * growth(to) * (GROWN / growth(to) + (1 - GROWN / growth(to)) * p.second)
            holders[i].tf().set(Vec3(p.first.x, p.first.y - ups[i] * scale, p.first.z), facing(p.first), scale)
            if (p.second >= 1f && i == landedCount) { landedCount++; Sfx.play(Sfx.Kind.DROP, m) }
        }
        if (landedCount >= room.concepts.size && t > start + 0.32 * room.concepts.size + 1.1) { ui.tops = emptyList(); arrive(); sync() }
    }

    /** The answer as an action: light runs from the player to the object they pointed at, and stone chips fly off if it was right. */
    private fun point(seconds: Double) {
        val t = (seconds - pointedAt).toFloat()
        if (dragged != null) return // pull() draws the beam
        if (!arrived && t >= 0.25f) { arrived = true; sync() }
        val (id, right) = pointed ?: ("" to false)
        val to = world[id]
        val lit = to != null && t < 0.9f
        val from = spin(Vec3(0.22f, 1.12f, -0.5f), ui.heading)
        beam.forEachIndexed { k, dot ->
            val u = (k + 1f) / BEAM
            dot.enabled = lit && u <= t / 0.25f
            if (dot.enabled) { val s = 0.55f * (1 - (t - 0.35f).coerceIn(0f, 0.55f) / 0.55f).coerceAtLeast(0.02f); dot.tf().apply { setPosition(Vector3(from.x + (to!!.x - from.x) * u, from.y + (to.y - from.y) * u, from.z + (to.z - from.z) * u)); setScaleVector(Vector3(s, s, s)) } }
        }
        val f = t - 0.25f
        chips.forEachIndexed { k, c ->
            c.enabled = to != null && right && f in 0f..0.9f
            if (c.enabled) {
                val a = k * 2.4f; val out = 0.12f + f * (0.45f + 0.05f * (k % 4)); val s = 1.3f - f
                c.tf().apply {
                    setPosition(Vector3(to!!.x + kotlin.math.cos(a) * out, to.y + 0.14f * (k % 3 - 1) + f * (0.9f + 0.1f * (k % 5)) - 2.6f * f * f, to.z + kotlin.math.sin(a) * out))
                    setEulerAngles(EulerAngles(f * 400 + k * 40, k * 70f, f * 300)); setScaleVector(Vector3(s, s, s))
                }
            }
        }
    }

    private val lows = HashMap<Entity, Float>()
    /** How far under its centre an object of normal size reaches, in metres (a negative number). */
    private fun lowest(model: Entity) = lows.getOrPut(model) { model.getVisualBounds(model).min.y * OBJECT_SIZE }

    private fun rebuild(room: Room?) {
        for (i in 0 until STREAMS) show(i, false) // nothing flows in an empty room; flow() turns them on again
        markers.forEachIndexed { i, m -> m?.let {
            skins[i]?.set(Look.OWN)
            holders[i].removeChild(it)
            bodies[i]?.let { b -> b.getChildren().forEach { c -> if (c in modelSkins) b.removeChild(c) } } // models are loaded once and reused
            it.destroy(true)
        }; markers[i] = null; bodies[i] = null; skins[i] = null }
        if (room !== builtRoom && room != null) recenter = true
        builtRoom = room
        world.clear(); asked = null; dragged = null
        placements = room?.let(::layoutRoom).orEmpty()
        room?.concepts?.take(MAX_SLOTS)?.forEachIndexed { i, c ->
            val file = Props.file(room, c)
            val model = models[file]
            val body = buildBody(c.marker, Pal.group(c.group), model)
            bodies[i] = body
            motions[i] = motionOf(file)
            skins[i] = if (model != null) modelSkins.getOrPut(model) { Skin(model) } else Skin(body)
            markers[i] = buildMarker(c.id, body, model != null).also { holders[i].addChild(it) }
        }
        val ids = room?.concepts.orEmpty().map { it.id }
        val hearty = room?.id == "human_heart"
        val route = if (hearty) ids - "sa_node" else ids
        streams = route.zipWithNext { a, b -> Stream(a, b) } + when {
            // The heart has a real route: in from the body, round through the lungs, out to the body. The player is the body.
            hearty -> listOf(Stream(route.last(), null), Stream(null, route.first())) + if ("sa_node" in ids) listOf(Stream("sa_node", "right_atrium")) else emptyList()
            room != null && closes(room) -> listOf(Stream(ids.last(), ids.first()))
            else -> emptyList()
        }
        streams.forEachIndexed { i, st ->
            val m = if (!hearty || st.from == "sa_node") light else if (st.from in BEFORE_LUNGS) dark else bright
            for (k in 0 until DOTS) dots[i * DOTS + k].components.set(ModelComponent(drop, m))
        }
        placeMain()
    }

    fun sync() {
        val s = ui.app.screen
        val room = when (s) { is Screen.Exploring -> s.room; is Screen.WalkTest -> s.room; is Screen.Placing -> s.room; is Screen.Result -> s.room; else -> null }
        if (room !== builtRoom) rebuild(room)
        val offsets = ui.offsets
        val placing = s as? Screen.Placing
        val test = s as? Screen.WalkTest
        val back = placing?.items?.take(placing.landings.size)?.map { it.id }.orEmpty() // these stand in the room again
        awake = awake(s)
        alive = room != null && awake.size == room.concepts.size
        finale = s is Screen.Result && alive
        val said = test?.picked?.takeIf { it.isNotEmpty() }?.let { it to test.right }
        if (said != pointed) {
            pointed = said; pointedAt = lastTick; arrived = said == null
            if (said != null) beam.forEach { it.components.set(ModelComponent(drop, if (said.second) green else bright)) }
        }
        val answer = test?.takeIf { it.picked != null }?.current?.id
        inHand = if (placing != null && !placing.shown) room!!.concepts.indexOfFirst { it.id == placing.current?.id } else -1
        heart.enabled = room?.id == "human_heart" && glows.isNotEmpty() && placing == null // "The room is empty" has to be true
        glows.forEach { (id, g) ->
            g.set(when {
                id == answer || (s is Screen.Exploring && id == ui.facing) -> Look.AMBER
                id in awake || alive -> Look.OWN
                else -> Look.STONE
            })
        }
        val seated = ui.seated
        if (ui.tops !== arrival) { origins = world.toMap(); arrive() }
        holders.forEachIndexed { i, h ->
            val c = room?.concepts?.getOrNull(i)
            val p = placements.firstOrNull { it.conceptId == c?.id }
            h.enabled = c != null && p != null && (placing == null || i == inHand || c.id in back)
            if (c == null || p == null) return@forEachIndexed
            val open = ui.openId == c.id
            val spot = if (i == inHand) ui.carried else p.position + (offsets[c.id] ?: Vec3(0f, 0f, 0f))
            val scale = if (seated) SEATED_CARD * growth(spot) else if (open) CARD * READING else CARD
            val near = if (open && !seated) 0.85f else 1f // an open card is taller, so it comes forward
            val lift = if (seated && (open || c.id == answer)) 0.2f * growth(spot) else 0f // a taller card must not cover its object
            val pos = Vec3(spot.x * near, spot.y + lift, spot.z * near)
            h.tf().set(pos, facing(spot), scale)
            val grow = (if (seated) 1f else GROWN) * (if (c.id == answer) 1.3f else 1f) * if (c.id == hover || c.id == dragged || c.id == ui.facing && test != null) 1.12f else 1f
            // On furniture the object keeps its place on every screen: its lowest point touches the surface.
            val model = models[Props.file(room, c)]
            val up = if (seated) (-SEAT - lift / growth(spot) - (if (model != null) lowest(model) else -0.05f) * grow) / SEATED_CARD else (OBJECT_UP + if (open) 0.14f else 0f) / scale
            ups[i] = up
            markers[i]?.tf()?.set(Vec3(0f, up, 0f), 0f, if (seated) grow / SEATED_CARD else grow / scale)
            // the shelf is just under the lowest point of the object, whatever its size
            val bottom = up - (if (model != null) -lowest(model) else 0.05f) * grow / (if (seated) SEATED_CARD else scale)
            val wide = (if (seated) 0.55f / SEATED_CARD else 1f / scale)
            stands[i].tf().set(Vec3(0f, bottom - 0.008f * wide, 0f), 0f, wide)
            val lit = (c.id == ui.facing || c.id == dragged) && s !is Screen.Placing
            if (rimLit[i] != lit) { rimLit[i] = lit; rims[i].components.set(ModelComponent(rim, if (lit) light else brass)) }
            skins[i]?.set(if (!arrived && c.id == pointed?.first) Look.STONE else if (c.id == answer && !test!!.right) Look.AMBER else if (c.id in awake) Look.OWN else Look.STONE)
            if (h.enabled) world[c.id] = localToRoom(pos, facing(spot), Vec3(0f, up * scale, 0f)) else world.remove(c.id)
        }
        land(lastTick) // or the objects still in the air would show in their new places for a frame
        speak(test)
        placeMain()
    }

    /** The question is read once from the panel; the answer sounds from the object that is right, so the player turns to it. */
    private fun speak(test: Screen.WalkTest?) {
        val now = test?.let { it.current.id to it.picked }
        if (now == asked) return
        asked = now
        if (test == null) { voice.hush(); return }
        val at = markers[test.room.concepts.indexOfFirst { it.id == test.current.id }]
        if (test.picked == null) voice.question(test.room, test.current, main)
        else { Sfx.play(if (test.right) Sfx.Kind.CORRECT else Sfx.Kind.ASK, at); voice.reveal(test.room, test.current, at) }
    }
}

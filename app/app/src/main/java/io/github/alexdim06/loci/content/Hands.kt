package io.github.alexdim06.loci.content

import com.pico.spatial.core.annotation.RequiredFullSpace
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandPose
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import loci.hands.HandGrab
import loci.layout.Vec3
import loci.layout.heading

const val HAND_PERMISSION = "com.picovr.permission.HAND_TRACKING"

/** Where the player's eyes are, and where they look in degrees to the right of straight ahead. */
class Head(val at: Vec3, val looking: Float)

/** Reads the head, and both hands every frame. Hands are off until the player allows them; gaze and pinch work without them. */
@RequiredFullSpace
class Hands {
    private val hands = HandTrackingProvider()
    private val hmd = HMDTrackingProvider()
    private val left = HandGrab()
    private val right = HandGrab()
    /** The object a hand has pinched. */
    val held get() = right.id ?: left.id

    fun start() { hands.start() }
    fun stop() { hands.stop() }
    fun watchHead() { hmd.start() }
    fun stopHead() { hmd.stop() }

    /** The head in [root]'s frame; null while the headset gives no position. */
    fun head(root: Entity): Head? = hmd.latestData?.hmdPose?.let {
        val q = root.convertRotationFrom(it.rotation, null)
        val p = root.convertPositionFrom(it.position, null)
        Head(Vec3(p.x, p.y, p.z), heading(Vec3(-2 * (q.x * q.z + q.w * q.y), 0f, 2 * (q.x * q.x + q.y * q.y) - 1)))
    }

    /** Returns the object under an open hand; [move] gets each held object's movement in metres. */
    fun step(root: Entity, targets: Map<String, Vec3>, move: (String, Vec3) -> Unit): String? {
        val data = hands.latestData
        fun room(v: Vector3) = root.convertPositionFrom(v, null).let { Vec3(it.x, it.y, it.z) }
        val head = hmd.latestData?.hmdPose?.position?.let(::room) ?: return null
        fun one(g: HandGrab, other: HandGrab, pose: HandPose?) {
            fun tip(i: HandJoint.Index) = pose?.get(i)?.position?.takeIf { it != Vector3.ZERO }?.let(::room)
            g.update(head, tip(HandJoint.Index.THUMB_TIP), tip(HandJoint.Index.INDEX_TIP), targets - listOfNotNull(other.id).toSet())?.let { move(g.id!!, it) }
        }
        one(left, right, data?.left); one(right, left, data?.right)
        return right.aim ?: left.aim
    }
}

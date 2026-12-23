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

const val HAND_PERMISSION = "com.picovr.permission.HAND_TRACKING"

/** Reads both hands every frame. Off until the player allows it; gaze and pinch work without it. */
@RequiredFullSpace
class Hands {
    private val hands = HandTrackingProvider()
    private val hmd = HMDTrackingProvider()
    private val left = HandGrab()
    private val right = HandGrab()
    val holding get() = left.id != null || right.id != null

    fun start() { hands.start(); hmd.start() }
    fun stop() { hands.stop(); hmd.stop() }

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

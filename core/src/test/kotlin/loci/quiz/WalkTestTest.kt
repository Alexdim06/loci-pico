package loci.quiz

import loci.layout.concept
import loci.layout.layoutRoom
import loci.layout.room
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals

class WalkTestTest {
    @Test fun walkSnakesRowByRow() {
        val r = room(listOf(concept("o1", 1), concept("i1"), concept("i2"), concept("i3"), concept("o2", 1), concept("o3", 1)))
        val p = layoutRoom(r).associateBy { it.conceptId }
        val order = walkOrder(r, p.values.toList()).map { it.id }
        fun az(id: String) = atan2(p.getValue(id).position.x, -p.getValue(id).position.z)
        val inner = order.take(3); val outer = order.drop(3)
        assertEquals(setOf("i1", "i2", "i3"), inner.toSet())
        assertEquals(inner.sortedBy(::az), inner, "inner left -> right")
        assertEquals(outer.sortedByDescending(::az), outer, "outer right -> left")
    }

    @Test fun walkFollowsObjectsThatWereMoved() {
        val r = room(listOf(concept("a"), concept("b"), concept("c"))); val p = layoutRoom(r)
        val before = walkOrder(r, p).map { it.id }
        val pos = p.associate { it.conceptId to it.position }
        val swapped = pos + mapOf(before[0] to pos.getValue(before[2]), before[2] to pos.getValue(before[0]))
        assertEquals(before.reversed(), walkOrder(r, p, swapped).map { it.id })
    }

    @Test fun unplacedGoLast() {
        val r = room(listOf(concept("x"), concept("a")))
        assertEquals(listOf("a", "x"), walkOrder(r, layoutRoom(room(listOf(concept("a"))))).map { it.id })
    }
}

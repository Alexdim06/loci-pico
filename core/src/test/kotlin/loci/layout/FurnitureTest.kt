package loci.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FurnitureTest {
    private fun top(kind: String, x: Float, y: Float, z: Float, w: Float, d: Float): Surface {
        val a = Vec3(x - w / 2, y, z - d / 2); val b = Vec3(x + w / 2, y, z - d / 2); val c = Vec3(x + w / 2, y, z + d / 2); val e = Vec3(x - w / 2, y, z + d / 2)
        return Surface(kind, listOf(listOf(a, b, c), listOf(a, c, e)))
    }
    private val table = top("TABLE", 0f, 0.74f, -1.5f, 1.4f, 0.8f)
    private val cabinet = top("CABINET", 1.8f, 0.9f, -1.6f, 0.5f, 1.2f)
    private val floor = top("FLOOR", 0f, 0f, 0f, 6f, 6f)

    @Test fun `objects stand on furniture, apart from each other and off the edges`() {
        val out = furnish(listOf(table, cabinet, floor), 4)
        assertEquals(4, out.size)
        assertTrue(out.all { p -> listOf(table, cabinet).any { it.y == p.y && it.covers(p.x, p.z) } }, "$out")
        for (i in out.indices) for (j in 0 until i) assertTrue(!hides(out[i], out[j]), "${out[i]} hides ${out[j]}")
        assertTrue(out.filter { it.y == table.y }.all { it.x in -0.62f..0.62f && it.z in -1.82f..-1.18f }, "$out")
    }

    @Test fun `a full table spills to free floor, never under the table`() {
        val out = furnish(listOf(table, floor), 12)
        assertEquals(12, out.size)
        val low = out.filter { it.y == 0f }
        assertTrue(low.size in 1..9 && low.none { table.covers(it.x, it.z) } && low.all { it.z < -0.3f })
    }

    @Test fun `a sofa behind the player waits until the view ahead is full`() {
        val sofa = top("SOFA", 0f, 0.45f, 1.5f, 2.4f, 0.9f); val shelf = top("CABINET", 0f, 0.8f, -3.4f, 2.6f, 0.3f)
        val out = furnish(listOf(floor, sofa, shelf), 9)
        assertEquals(9, out.size)
        assertTrue(out.all { it.z < 0f } && out.any { it.y == 0.8f }, "$out")
    }

    @Test fun `nothing is put under a mattress or a low shelf`() {
        val mattress = top("BED", 0f, 0.47f, -2.7f, 2f, 1.5f); val frame = top("BED", 0f, 0.18f, -2.8f, 2.8f, 2.6f)
        val out = furnish(listOf(floor, frame, mattress), 9)
        assertEquals(9, out.size)
        assertTrue(out.none { it.y < mattress.y && mattress.covers(it.x, it.z) }, "$out")
    }

    @Test fun `an empty scan gives no places`() = assertEquals(emptyList(), furnish(emptyList(), 9))

    @Test fun `the outline goes round the top and not across it`() {
        val sides = top("TABLE", 0f, 0.7f, -1f, 1f, 0.5f).outline()
        assertEquals(4, sides.size)
        assertEquals(3f, sides.map { (a, b) -> kotlin.math.hypot(b.x - a.x, b.z - a.z) }.sum(), 0.001f)
    }

    @Test fun `a dropped object falls to the surface under it`() {
        val all = listOf(floor, table)
        assertEquals(0.74f, landsOn(all, Vec3(0.2f, 1.3f, -1.5f))!!.y)
        assertEquals(0f, landsOn(all, Vec3(2f, 1.3f, -1.5f))!!.y)
        assertEquals(0f, landsOn(all, Vec3(0.2f, 0.3f, -1.5f))!!.y) // let go under the table
        assertNull(landsOn(all, Vec3(9f, 1f, 0f)))
    }
}

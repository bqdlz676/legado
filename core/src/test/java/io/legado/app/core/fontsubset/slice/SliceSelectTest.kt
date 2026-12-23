package io.legado.app.core.fontsubset.slice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字符子集 · 区间切集 / 越界钳制 / 切片计划 单测（纯 JVM，只用 org.junit）。
 * 覆盖：闭区间命中、写反与越界区间不命中、双向钳制与交换留痕、多区间并集去重、空区间空集。
 */
class SliceSelectTest {

    private val codepoints = listOf(0x4E2D, 0x6587, 0x1F600, 0x9E3D)

    // —— SliceRange 区间命中 ——

    @Test
    fun `range contains codepoint inside bounds`() {
        val range = SliceRange(0x4E00, 0x9FFF)
        assertTrue(range.valid)
        assertTrue(range.contains(0x4E2D))
    }

    @Test
    fun `range excludes codepoint outside bounds`() {
        val range = SliceRange(0x4E00, 0x9FFF)
        assertFalse(range.contains(0x1F600))
        assertFalse(range.contains(0x0041))
    }

    @Test
    fun `reversed range is invalid and matches nothing`() {
        val range = SliceRange(0x9FFF, 0x4E00)
        assertTrue(range.reversed)
        assertFalse(range.valid)
        assertFalse(range.contains(0x4E2D))
    }

    // —— SliceClamp 越界钳制 ——

    @Test
    fun `clamp keeps in range endpoints`() {
        val r = SliceClamp.clamp(0x4E00, 0x9FFF)
        assertEquals(0x4E00, r.low)
        assertEquals(0x9FFF, r.high)
        assertFalse(r.clippedLow)
        assertFalse(r.clippedHigh)
        assertFalse(r.swapped)
    }

    @Test
    fun `clamp lifts below minimum endpoint`() {
        val r = SliceClamp.clamp(-5, 0x9FFF)
        assertTrue(r.clippedLow)
        assertEquals(SliceRange.MIN, r.low)
        assertFalse(r.clippedHigh)
    }

    @Test
    fun `clamp presses above maximum endpoint`() {
        val r = SliceClamp.clamp(0x4E00, 0x120000)
        assertTrue(r.clippedHigh)
        assertEquals(SliceRange.MAX, r.high)
    }

    @Test
    fun `clamp swaps reversed bounds and marks swapped`() {
        val r = SliceClamp.clamp(0x9FFF, 0x4E00)
        assertTrue(r.swapped)
        assertEquals(0x4E00, r.low)
        assertEquals(0x9FFF, r.high)
    }

    // —— SliceSelect 切集 ——

    @Test
    fun `select returns codepoints inside range`() {
        val hit = SliceSelect.select(codepoints, SliceRange(0x4E00, 0x9FFF))
        assertEquals(listOf(0x4E2D, 0x6587, 0x9E3D), hit)
    }

    @Test
    fun `select returns empty list for invalid range`() {
        assertTrue(SliceSelect.select(codepoints, SliceRange.EMPTY).isEmpty())
    }

    @Test
    fun `selectMany unions ranges and dedupes sorted`() {
        val hit = SliceSelect.selectMany(
            codepoints,
            listOf(SliceRange(0x4E00, 0x6587), SliceRange(0x9E00, 0x9EFF)),
        )
        assertEquals(listOf(0x4E2D, 0x6587, 0x9E3D), hit)
    }

    @Test
    fun `selectMany returns empty when range list empty`() {
        assertTrue(SliceSelect.selectMany(codepoints, emptyList()).isEmpty())
    }

    // —— SlicePlanner 切片计划 ——

    @Test
    fun `plan splits included and excluded complementarily`() {
        val plan = SlicePlanner.plan(codepoints, listOf(SliceRange(0x4E00, 0x9FFF)))
        assertEquals(listOf(0x4E2D, 0x6587, 0x9E3D), plan.included)
        assertEquals(listOf(0x1F600), plan.excluded)
        assertTrue(plan.valid)
    }

    @Test
    fun `plan records empty range indexes`() {
        val plan = SlicePlanner.plan(
            codepoints,
            listOf(SliceRange(0x4E00, 0x6587), SliceRange(0x0000, 0x0020)),
        )
        assertEquals(listOf(1), plan.emptyRanges)
        assertEquals(2, plan.rangeCount)
    }

    @Test
    fun `plan returns empty plan when range list empty`() {
        val plan = SlicePlanner.plan(codepoints, emptyList())
        assertFalse(plan.valid)
        assertTrue(plan.included.isEmpty())
    }

    @Test
    fun `empty sentinel range matches nothing`() {
        assertFalse(SliceRange.EMPTY.contains(0x4E2D))
    }
}

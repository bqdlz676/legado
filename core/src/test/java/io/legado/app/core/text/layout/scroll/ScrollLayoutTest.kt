package io.legado.app.core.text.layout.scroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 连续滚动布局单测：相交行二分、边界含端点、钳制标记、坐标行互逆、章内比例、
 * 章首落点、甩动封顶、零速空转、空纸带收口、统计复算。纯 JVM 夹具，不读资产、不联网。
 */
class ScrollLayoutTest {

    /** 夹具：10 行等行高 20（总高 200）；0..2 行属章 0，3..9 行属章 1。 */
    private fun fixture(): List<ScrollLine> {
        val heights = List(10) { 20 }
        val chapters: List<Int?> = List(10) { if (it < 3) 0 else 1 }
        return ScrollLine.tape(heights, chapters)
    }

    /** ① 可见行只含与视口相交的行；不相交行不出现在结果里。 */
    @Test
    fun `visible lines only intersect tape rows`() {
        val lines = fixture()
        val viewport = Viewport(offset = 30, height = 50) // [30, 80)
        val visible = viewport.visibleLines(lines)

        assertEquals(listOf(1, 2, 3), visible.map { it.ordinal })
        assertTrue(visible.all { it.bottom > viewport.offset && it.top < viewport.bottom })
        assertTrue(visible.none { it.ordinal == 0 || it.ordinal == 4 })
    }

    /** ② 首行与末行边界含端点：视口贴纸带首端含首行，贴纸带末端含末行。 */
    @Test
    fun `boundary inclusive first and last row`() {
        val lines = fixture()

        val first = Viewport(offset = 0, height = 20).visibleLines(lines)
        assertEquals(listOf(0), first.map { it.ordinal })

        val last = Viewport(offset = 180, height = 20).visibleLines(lines)
        assertEquals(listOf(9), last.map { it.ordinal })
    }

    /** ③ offset 越界钳制并标 clamped；原位落点不标；纸带短于视口时末端钳到 0。 */
    @Test
    fun `offset out of range clamped and flagged`() {
        val below = Viewport.of(offset = -5, height = 50, totalHeight = 200)
        assertEquals(0, below.offset)
        assertTrue(below.clamped)

        val above = Viewport.of(offset = 190, height = 50, totalHeight = 200) // maxOffset 150
        assertEquals(150, above.offset)
        assertTrue(above.clamped)

        val inRange = Viewport.of(offset = 60, height = 50, totalHeight = 200)
        assertEquals(60, inRange.offset)
        assertFalse(inRange.clamped)

        val shorterTape = Viewport.of(offset = 10, height = 100, totalHeight = 50) // maxOffset 0
        assertEquals(0, shorterTape.offset)
        assertTrue(shorterTape.clamped)
    }

    /** ④ offsetToLine / lineToOffset 互逆（容差 0.01）；越界返 null。 */
    @Test
    fun `offset and line mapping inverse within tolerance`() {
        val mapping = ScrollMapping.of(fixture())

        for (ordinal in 0 until 10) {
            val offset = assertNotNull(mapping.lineToOffset(ordinal))
            val back = assertNotNull(mapping.offsetToLine(offset))
            assertEquals(ordinal, back)
            assertEquals(20.0 * ordinal, offset.toDouble(), 0.01)
        }

        assertNull(mapping.lineToOffset(-1))
        assertNull(mapping.lineToOffset(10))
        assertNull(mapping.offsetToLine(-1))
        assertNull(mapping.offsetToLine(200))
    }

    /** ⑤ 章内比例：章首行 0.0、章末行 1.0；内部在 (0,1)；章不存在 0.0。 */
    @Test
    fun `chapterProgress zero at first and one at last`() {
        val lines = fixture()

        assertEquals(0.0, ScrollMapping.of(lines, 0).chapterProgress(0), 1e-9)
        assertEquals(1.0, ScrollMapping.of(lines, 2).chapterProgress(0), 1e-9)
        assertEquals(0.0, ScrollMapping.of(lines, 3).chapterProgress(1), 1e-9)
        assertEquals(1.0, ScrollMapping.of(lines, 9).chapterProgress(1), 1e-9)
        assertEquals(0.5, ScrollMapping.of(lines, 1).chapterProgress(0), 1e-9)
        assertEquals(0.0, ScrollMapping.of(lines, 0).chapterProgress(7), 1e-9)
    }

    /** ⑥ offsetOfChapter 命中章首行顶 y；章不存在返 null。 */
    @Test
    fun `offsetOfChapter lands on chapter first row`() {
        val mapping = ScrollMapping.of(fixture())

        assertEquals(0, mapping.offsetOfChapter(0))
        assertEquals(60, mapping.offsetOfChapter(1))
        assertNull(mapping.offsetOfChapter(7))
    }

    /** ⑦ 甩动步数有上限，落点不超纸带末端；高速撞边界即停，平缓甩动自然减速。 */
    @Test
    fun `throw steps capped and target stays within tape`() {
        val hard = ScrollThrow.fling(
            startOffset = 0,
            velocity = 5000,
            deceleration = 1,
            maxSteps = 50,
            maxOffset = 200,
        )
        assertTrue(hard.steps <= 50)
        assertTrue(hard.targetOffset in 0..200)
        assertEquals(200, hard.targetOffset)

        val gentle = ScrollThrow.fling(
            startOffset = 0,
            velocity = 40,
            deceleration = 10,
            maxOffset = 200,
        )
        assertTrue(gentle.steps > 0)
        assertTrue(gentle.targetOffset in 0..200)
        assertEquals(100, gentle.targetOffset)
    }

    /** ⑧ 速度为 0：steps=0，落点即甩出位置。 */
    @Test
    fun `zero velocity yields no steps`() {
        val flingResult = ScrollThrow.fling(startOffset = 40, velocity = 0, deceleration = 10, maxOffset = 200)
        assertEquals(0, flingResult.steps)
        assertEquals(40, flingResult.targetOffset)
    }

    /** ⑨ 空纸带不抛：总高 0、统计全零、映射返 null / 0.0、视口空表、甩动零速收口。 */
    @Test
    fun `empty tape does not throw and reports zero height`() {
        val lines = emptyList<ScrollLine>()

        assertEquals(0, ScrollLine.totalHeight(lines))

        val stats = ScrollStats.of(lines)
        assertEquals(0, stats.totalLines)
        assertEquals(0, stats.totalHeight)
        assertEquals(0.0, stats.averageLineHeight, 1e-9)
        assertEquals(0, stats.chapterCount)

        val mapping = ScrollMapping.of(lines)
        assertNull(mapping.offsetToLine(0))
        assertNull(mapping.lineToOffset(0))
        assertEquals(0.0, mapping.chapterProgress(0), 1e-9)
        assertNull(mapping.offsetOfChapter(0))

        assertTrue(Viewport.of(0, 50, 0).visibleLines(lines).isEmpty())

        val emptyThrow = ScrollThrow.fling(startOffset = 0, velocity = 0, deceleration = 10, maxOffset = 0)
        assertEquals(0, emptyThrow.targetOffset)
        assertEquals(0, emptyThrow.steps)
    }

    /** ⑩ 统计与输入独立复算逐项一致。 */
    @Test
    fun `stats match independent input recomputation`() {
        val heights = listOf(10, 20, 30, 20)
        val chapters: List<Int?> = listOf(0, 0, 1, 1)
        val lines = ScrollLine.tape(heights, chapters)
        val stats = ScrollStats.of(lines)

        assertEquals(4, stats.totalLines)
        assertEquals(80, stats.totalHeight)
        assertEquals(20.0, stats.averageLineHeight, 1e-9)
        assertEquals(2, stats.chapterCount)
    }

    /** 补强：非等行高下二分仍取相交行（tops 0 / 10 / 40 / 60）。 */
    @Test
    fun `binary search works for non-uniform row heights`() {
        val lines = ScrollLine.tape(listOf(10, 30, 20, 40), listOf(0, 0, 1, 1))
        val visible = Viewport(offset = 35, height = 20).visibleLines(lines) // [35, 55)

        assertEquals(listOf(1, 2), visible.map { it.ordinal })
    }

    /** 补强：负速度向纸带首端甩动，落点不越下界。 */
    @Test
    fun `negative velocity flings toward tape start`() {
        val flingResult = ScrollThrow.fling(
            startOffset = 150,
            velocity = -40,
            deceleration = 10,
            maxOffset = 200,
        )
        assertTrue(flingResult.steps > 0)
        assertTrue(flingResult.targetOffset >= 0)
        assertEquals(50, flingResult.targetOffset)
    }

    /** 补强：未标章行不计入章节数。 */
    @Test
    fun `unmarked chapter row excluded from chapter count`() {
        val lines = ScrollLine.tape(listOf(20, 20, 20), listOf<Int?>(0, null, 1))
        val stats = ScrollStats.of(lines)

        assertEquals(2, stats.chapterCount)
    }
}

package io.legado.app.core.text.layout.progress

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双向定位单测：正向行 → 点、反向比值 → 行互逆，首尾比值端点、越界钳制、二分查章、按页跳转钳制。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。每条用例标注「改坏哪条规则会让它红」。
 */
class ProgressMappingTest {

    /** 夹具：三章 3 / 5 / 2 行，全书 10 行；章区间 [0,3) [3,8) [8,10)。 */
    private fun fixture(): BookTape = BookTape.of(listOf(3, 5, 2))

    /** ③ 正向 ofLine 给对章与章内行：章首、章内、跨章首行三点回源区间。 */
    @Test
    fun `forward ofLine resolves chapter and line in chapter`() {
        val tape = fixture()

        val first = ProgressMapping.ofLine(tape, 0)
        assertEquals(0, first.chapterIndex)
        assertEquals(0, first.lineInChapter)

        val middle = ProgressMapping.ofLine(tape, 4)
        assertEquals(1, middle.chapterIndex)
        assertEquals(1, middle.lineInChapter)

        val nextChapter = ProgressMapping.ofLine(tape, 8)
        assertEquals(2, nextChapter.chapterIndex)
        assertEquals(0, nextChapter.lineInChapter)
    }

    /** ④ 反向 toLine 与正向互逆：逐行往返偏差 ≤1 行，比值往返偏差 ≤0.01。 */
    @Test
    fun `reverse toLine is inverse within tolerance`() {
        val tape = fixture()
        for (line in 0 until tape.totalLines) {
            val point = ProgressMapping.ofLine(tape, line)
            val backLine = ProgressMapping.toLine(tape, point.ratio)
            assertTrue("行往返偏差 ≤1：line=$line back=$backLine", abs(backLine - line) <= 1)

            val backPoint = ProgressMapping.ofLine(tape, backLine)
            assertTrue(
                "比值往返偏差 ≤0.01：line=$line ratio=${point.ratio} back=${backPoint.ratio}",
                abs(backPoint.ratio - point.ratio) <= 0.01,
            )
        }
    }

    /** ⑤ 首末行比值为 0 与 1；单行书比值记 1.0，空书记 0.0。 */
    @Test
    fun `ratio endpoints are zero and one`() {
        val tape = fixture()
        assertEquals(0.0, ProgressMapping.ofLine(tape, 0).ratio, 1e-9)
        assertEquals(1.0, ProgressMapping.ofLine(tape, tape.totalLines - 1).ratio, 1e-9)

        val single = BookTape.of(listOf(1))
        assertEquals(1.0, ProgressMapping.ofLine(single, 0).ratio, 1e-9)

        val empty = BookTape.of(emptyList())
        assertEquals(0.0, ProgressMapping.ofLine(empty, 0).ratio, 1e-9)
    }

    /** ⑥ 比值越界钳制：负比值落回首行，超 1 落末行；行序号越界同样钳端点。 */
    @Test
    fun `out of range ratio and line are clamped`() {
        val tape = fixture()

        assertEquals(0, ProgressMapping.toLine(tape, -0.5))
        assertEquals(0, ProgressMapping.toLine(tape, -2.0))
        assertEquals(tape.totalLines - 1, ProgressMapping.toLine(tape, 1.5))
        assertEquals(tape.totalLines - 1, ProgressMapping.toLine(tape, 9.0))
        assertEquals(0, ProgressMapping.toLine(tape, Double.NaN))

        val before = ProgressMapping.ofLine(tape, -4)
        assertEquals(0, before.globalLine)
        val after = ProgressMapping.ofLine(tape, 99)
        assertEquals(tape.totalLines - 1, after.globalLine)
    }

    /** ⑦ chapterAt 二分命中各章边界：半开口径，章界行归下一章；越界返 null。 */
    @Test
    fun `chapterAt binary search hits every chapter boundary`() {
        val tape = fixture()

        assertEquals(0, ProgressMapping.chapterAt(tape, 0))
        assertEquals(0, ProgressMapping.chapterAt(tape, 2))
        assertEquals(1, ProgressMapping.chapterAt(tape, 3))
        assertEquals(1, ProgressMapping.chapterAt(tape, 7))
        assertEquals(2, ProgressMapping.chapterAt(tape, 8))
        assertEquals(2, ProgressMapping.chapterAt(tape, 9))

        assertNull(ProgressMapping.chapterAt(tape, -1))
        assertNull(ProgressMapping.chapterAt(tape, tape.totalLines))
    }

    /** ⑧ 按页跳转钳到合法范围：负页序回首行，超尾页落末行；每页行数 ≤0 落回首行。 */
    @Test
    fun `jump by page clamps to valid range`() {
        val tape = fixture()
        val linesPerPage = 3

        assertEquals(0, ProgressMapping.jumpByPage(tape, 0, linesPerPage))
        assertEquals(3, ProgressMapping.jumpByPage(tape, 1, linesPerPage))
        assertEquals(tape.totalLines - 1, ProgressMapping.jumpByPage(tape, 3, linesPerPage))
        assertEquals(0, ProgressMapping.jumpByPage(tape, -2, linesPerPage))
        assertEquals(tape.totalLines - 1, ProgressMapping.jumpByPage(tape, 100, linesPerPage))

        assertEquals(0, ProgressMapping.jumpByPage(tape, 2, 0))
        assertEquals(0, ProgressMapping.jumpByPage(tape, 2, -1))
    }
}

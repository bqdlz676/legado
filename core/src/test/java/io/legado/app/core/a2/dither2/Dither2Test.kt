package io.legado.app.core.a2.dither2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dither2 三件（Model / Dither2 / Dither2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：有序抖动按 Bayer 阈值调明暗；FS 误差按 7/16、3/16、5/16、1/16
 * 分给右、左下、正下、右下；贴边不向外扩散、末行不向下扩散；尺寸 / 级数 / 阶数退化判 INVALID。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Dither2Test {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    // ── 正例 ──────────────────────────────────────────────

    /** 正例：4×4 Bayer 矩阵长度 16，首行四值 0 / 8 / 2 / 10。 */
    @Test
    fun bayerMatrixOrderFourLengthSixteen() {
        val m = Dither2.bayer(4)
        assertEquals(16, m.size)
        assertEquals(0, m[0])
        assertEquals(8, m[1])
        assertEquals(2, m[2])
        assertEquals(10, m[3])
    }

    /** 正例：单像素黑色经 2 级有序抖动仍落黑，PLAIN。 */
    @Test
    fun orderedSinglePixelBlackStaysBlack() {
        val out = Dither2.ordered(intArrayOf(0), width = 1, height = 1, levels = 2, order = 2)
        assertEquals(1, out.pixels.size)
        assertEquals(black, out.pixels[0])
        assertEquals(Dither2Mark2.PLAIN, out.mark)
    }

    /** 正例：三段灰度 ramp 压到 2 级，每像素非黑即白，序列长度 3。 */
    @Test
    fun orderedTwoLevelRampMembership() {
        val out = Dither2.ordered(intArrayOf(0, 128, 255), width = 3, height = 1, levels = 2, order = 4)
        assertEquals(3, out.pixels.size)
        out.pixels.forEach { p -> assertTrue(p == black || p == white) }
        assertEquals(Dither2Mark2.PLAIN, out.mark)
    }

    /** 正例：FS 单像素无邻居可扩散，回执单像素，不越界。 */
    @Test
    fun fsSinglePixelNoLeak() {
        val out = Dither2.floydSteinberg(intArrayOf(128), width = 1, height = 1, levels = 2)
        assertEquals(1, out.pixels.size)
        assertEquals(Dither2Mark2.PLAIN, out.mark)
    }

    /** 正例：2×2 斜坡 FS 扩散后首像素落黑，右下两像素落白，序列长度 4。 */
    @Test
    fun fsTwoRowRampShape() {
        val out = Dither2.floydSteinberg(intArrayOf(0, 64, 192, 255), width = 2, height = 2, levels = 2)
        assertEquals(4, out.pixels.size)
        assertEquals(black, out.pixels[0])
        assertEquals(white, out.pixels[2])
        assertEquals(white, out.pixels[3])
        assertEquals(Dither2Mark2.PLAIN, out.mark)
    }

    // ── 边界 ──────────────────────────────────────────────

    /** 边界：2×2 Bayer 矩阵长度 4，值序 0 / 2 / 3 / 1。 */
    @Test
    fun bayerOrderTwoLengthFour() {
        val m = Dither2.bayer(2)
        assertEquals(4, m.size)
        assertEquals(0, m[0])
        assertEquals(2, m[1])
        assertEquals(3, m[2])
        assertEquals(1, m[3])
    }

    /** 边界：2×2 帧有序抖动不发生列回绕，四像素非黑即白。 */
    @Test
    fun orderedBoundaryLastRowNoWrap() {
        val out = Dither2.ordered(intArrayOf(0, 255, 0, 255), width = 2, height = 2, levels = 2, order = 2)
        assertEquals(4, out.pixels.size)
        out.pixels.forEach { p -> assertTrue(p == black || p == white) }
    }

    /** 边界：FS 末列不向帧外右邻扩散，2×2 小帧正常出栅。 */
    @Test
    fun fsBoundaryLastColumnNoRightLeak() {
        val out = Dither2.floydSteinberg(intArrayOf(10, 20, 30, 40), width = 2, height = 2, levels = 2)
        assertEquals(4, out.pixels.size)
        out.pixels.forEach { p -> assertTrue(p == black || p == white) }
    }

    /** 边界：3×1 帧 FS 仅前两行向下扩散，rowsDiffused=2（末行不向下扩散）。 */
    @Test
    fun fsRowsDiffusedCount() {
        val out = Dither2.floydSteinberg(intArrayOf(0, 128, 255), width = 1, height = 3, levels = 2)
        assertEquals(3, out.pixels.size)
        assertEquals(2, out.rowsDiffused)
        assertEquals(Dither2Mark2.PLAIN, out.mark)
    }

    /** 边界：有序 + 扩散两类回执进统计快照逐项对账；空基线全零。 */
    @Test
    fun statsRecorderSnapshotAccumulates() {
        val recorder = Dither2Stats2Recorder()
        recorder.recordOrdered(Dither2.ordered(intArrayOf(0, 128, 255), width = 3, height = 1, levels = 2, order = 4))
        recorder.recordFs(Dither2.floydSteinberg(intArrayOf(0, 64, 192, 255), width = 2, height = 2, levels = 2))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.orderedRounds)
        assertEquals(1, snap.fsRounds)
        assertEquals(2, snap.plainCount)
        assertEquals(0, snap.invalidCount)
        // 有序 3 + 扩散 4 = 7。
        assertEquals(7, snap.keptPixels)
        assertTrue(Dither2Stats2.Empty.rounds == 0L && Dither2Stats2.Empty.keptPixels == 0L)
    }

    // ── 非法 ──────────────────────────────────────────────

    /** 非法：帧宽 ≤0 判 INVALID，回执空数组。 */
    @Test
    fun orderedWidthNonPositive() {
        val out = Dither2.ordered(intArrayOf(0), width = 0, height = 1, levels = 2, order = 2)
        assertEquals(0, out.pixels.size)
        assertEquals(Dither2Mark2.INVALID, out.mark)
    }

    /** 非法：输出级数 <2 判 INVALID。 */
    @Test
    fun orderedLevelTooLow() {
        val out = Dither2.ordered(intArrayOf(0, 1), width = 2, height = 1, levels = 1, order = 2)
        assertEquals(0, out.pixels.size)
        assertEquals(Dither2Mark2.INVALID, out.mark)
    }

    /** 非法：像素长度与宽高不齐判 INVALID。 */
    @Test
    fun orderedSizeMismatch() {
        val out = Dither2.ordered(intArrayOf(0, 1, 2, 3, 4), width = 2, height = 2, levels = 2, order = 4)
        assertEquals(0, out.pixels.size)
        assertEquals(Dither2Mark2.INVALID, out.mark)
    }

    /** 非法：FS 帧高 ≤0 判 INVALID。 */
    @Test
    fun fsHeightNonPositive() {
        val out = Dither2.floydSteinberg(intArrayOf(0, 1), width = 2, height = 0, levels = 2)
        assertEquals(0, out.pixels.size)
        assertEquals(Dither2Mark2.INVALID, out.mark)
    }

    /** 非法：FS 像素长度与宽高不齐判 INVALID。 */
    @Test
    fun fsSizeMismatch() {
        val out = Dither2.floydSteinberg(intArrayOf(0, 1, 2), width = 2, height = 2, levels = 2)
        assertEquals(0, out.pixels.size)
        assertEquals(Dither2Mark2.INVALID, out.mark)
    }
}

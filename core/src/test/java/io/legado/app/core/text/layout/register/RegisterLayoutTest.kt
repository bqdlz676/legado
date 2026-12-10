package io.legado.app.core.text.layout.register

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朱墨套印对位与容差单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①未知 layer 归 BLACK 标 assumed；②w 或 h ≤0 判 invalid 跳过；
 * ③非有限坐标归 0 标 clamped；④offset 给 dx/dy 与欧氏距离；⑤尺寸不一致标
 * sizeDiff 并给 dw/dh；⑥任一侧缺失标 missing 返 null；⑦距离 0 标 perfect；
 * ⑧容差 = 字号 × 比例，≤容差 aligned、≤两倍 slight、超两倍 misprint；
 * ⑨charSizePx ≤0 回落 24 标 assumed、比例 ≤0 回落 0.06 标 assumed；
 * ⑩correct 越最大位移标 capped 压回、修正 0 标 noop、maxShiftPx ≤0 回落字号
 * 标 assumed、原标记不变；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class RegisterLayoutTest {

    /** 基础墨版：(0,0) 起，40×40。 */
    private fun black() = PlateMark.of("BLACK", 0.0, 0.0, 40.0, 40.0)

    /** 基础朱版：(3,4) 起，40×40；锚点偏差 dx=3、dy=4、距离 5。 */
    private fun vermilion() = PlateMark.of("VERMILION", 3.0, 4.0, 40.0, 40.0)

    // —— ① 未知 layer 归 BLACK 标 assumed ——

    @Test
    fun `unknown layer falls back to BLACK with assumed`() {
        val mark = PlateMark.of("GOLD", 0.0, 0.0, 40.0, 40.0)
        assertEquals(PlateLayer.BLACK, mark.layer)
        assertTrue(mark.assumed)
        assertTrue(mark.invalid)
        assertFalse(mark.usable)
    }

    // —— ② w 或 h ≤0 判 invalid 跳过 ——

    @Test
    fun `non positive area is invalid and unusable`() {
        val zeroW = PlateMark.of("BLACK", 0.0, 0.0, 0.0, 40.0)
        val negH = PlateMark.of("VERMILION", 0.0, 0.0, 40.0, -2.0)
        assertTrue(zeroW.invalid)
        assertTrue(negH.invalid)
        assertFalse(zeroW.usable)
        assertFalse(negH.usable)
        assertNull(PairOffset.offset(black(), zeroW))
    }

    // —— ③ 非有限坐标归 0 标 clamped ——

    @Test
    fun `non finite coords clamp to zero`() {
        val mark = PlateMark.of("BLACK", Double.NaN, Double.POSITIVE_INFINITY, 40.0, 40.0)
        assertTrue(mark.clamped)
        assertTrue(mark.invalid)
        assertEquals(0.0, mark.x, 1e-9)
        assertEquals(0.0, mark.y, 1e-9)
    }

    // —— ④ offset 给 dx/dy 与欧氏距离 ——

    @Test
    fun `offset yields dx dy and euclidean distance`() {
        val offset = requireNotNull(PairOffset.offset(black(), vermilion())) { "配标偏移应在场" }
        assertEquals(3.0, offset.dx, 1e-9)
        assertEquals(4.0, offset.dy, 1e-9)
        assertEquals(5.0, offset.distance, 1e-9)
        assertFalse(offset.sizeDiff)
        assertFalse(offset.perfect)
    }

    // —— ⑤ 尺寸不一致标 sizeDiff 并给 dw/dh ——

    @Test
    fun `size mismatch flags sizeDiff with dw dh`() {
        val big = PlateMark.of("VERMILION", 3.0, 4.0, 44.0, 40.0)
        val offset = requireNotNull(PairOffset.offset(black(), big)) { "尺寸差配标偏移应在场" }
        assertTrue(offset.sizeDiff)
        assertEquals(4.0, offset.dw, 1e-9)
        assertEquals(0.0, offset.dh, 1e-9)
    }

    // —— ⑥ 任一侧缺失返 null ——

    @Test
    fun `missing side returns null without fake offset`() {
        assertNull(PairOffset.offset(null, vermilion()))
        assertNull(PairOffset.offset(black(), null))
        val invalid = PlateMark.of("BLACK", 0.0, 0.0, 0.0, 40.0)
        assertNull(PairOffset.offset(invalid, vermilion()))
    }

    // —— ⑦ 距离 0 标 perfect ——

    @Test
    fun `zero distance is perfect`() {
        val same = PlateMark.of("VERMILION", 0.0, 0.0, 40.0, 40.0)
        val offset = requireNotNull(PairOffset.offset(black(), same)) { "同点配标偏移应在场" }
        assertTrue(offset.perfect)
        assertEquals(0.0, offset.distance, 1e-9)
    }

    // —— ⑧ 容差分档：aligned / slight / misprint ——

    @Test
    fun `tolerance bands aligned slight misprint`() {
        // 字号 24、比例 0.06：单档 1.44，两档 2.88。
        val aligned = RegisterTolerance.tolerance(1.0, 24.0)
        val edgeAligned = RegisterTolerance.tolerance(1.44, 24.0)
        val slight = RegisterTolerance.tolerance(2.0, 24.0)
        val edgeSlight = RegisterTolerance.tolerance(2.88, 24.0)
        val misprint = RegisterTolerance.tolerance(4.0, 24.0)
        val beyondMisprint = RegisterTolerance.tolerance(2.89, 24.0)

        assertEquals(1.44, aligned.threshold, 1e-9)
        assertEquals(2.88, aligned.doubleThreshold, 1e-9)
        assertEquals(RegisterVerdict.ALIGNED, aligned.verdict)
        assertEquals(RegisterVerdict.ALIGNED, edgeAligned.verdict)
        assertEquals(RegisterVerdict.SLIGHT, slight.verdict)
        assertEquals(RegisterVerdict.SLIGHT, edgeSlight.verdict)
        assertEquals(RegisterVerdict.MISPRINT, misprint.verdict)
        assertEquals(RegisterVerdict.MISPRINT, beyondMisprint.verdict)
    }

    // —— ⑨ 坏参回落字号 / 比例并标 assumed ——

    @Test
    fun `invalid char size and ratio fall back with assumed`() {
        val sizeBad = RegisterTolerance.tolerance(1.0, 0.0)
        assertTrue(sizeBad.invalid)
        assertTrue(sizeBad.assumed)
        assertEquals(RegisterTolerance.DEFAULT_CHAR_SIZE, sizeBad.charSizePx, 1e-9)

        val ratioBad = RegisterTolerance.tolerance(1.0, 24.0, -0.2)
        assertTrue(ratioBad.invalid)
        assertTrue(ratioBad.assumed)
        assertEquals(RegisterTolerance.DEFAULT_RATIO, ratioBad.ratio, 1e-9)
    }

    // —— ⑩ correct：capped / noop / 上限回落 / 值语义 ——

    @Test
    fun `correct caps shift, flags noop, falls back to size, keeps original`() {
        val source = black()
        val capped = CorrectedMark.correct(source, 10.0, 10.0, maxShiftPx = 5.0)
        assertTrue(capped.capped)
        assertFalse(capped.noop)
        assertEquals(5.0, capped.shiftX, 1e-9)
        assertEquals(5.0, capped.shiftY, 1e-9)
        assertEquals(5.0, capped.mark.x, 1e-9)
        assertEquals(5.0, capped.mark.y, 1e-9)
        // 值语义：原标记不被就地改写。
        assertEquals(0.0, source.x, 1e-9)
        assertEquals(0.0, source.y, 1e-9)

        val noop = CorrectedMark.correct(source, 0.0, 0.0, maxShiftPx = 5.0)
        assertTrue(noop.noop)
        assertFalse(noop.capped)

        val fallback = CorrectedMark.correct(source, 3.0, 3.0, maxShiftPx = 0.0, charSizePx = 24.0)
        assertTrue(fallback.assumed)
        assertTrue(fallback.invalid)
        // 回落字号 24：位移 3 在限内，不被压回。
        assertFalse(fallback.capped)
        assertEquals(3.0, fallback.mark.x, 1e-9)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `snapshot matches recorded inputs`() {
        val stats = RegisterStats()

        val a = black()
        val b = vermilion()
        val c = PlateMark.of("GOLD", 0.0, 0.0, 40.0, 40.0)
        val d = PlateMark.of("BLACK", 0.0, 0.0, 0.0, 40.0)
        val e = PlateMark.of("BLACK", Double.NaN, 0.0, 40.0, 40.0)
        listOf(a, b, c, d, e).forEach(stats::recordMark)

        stats.recordOffset(PairOffset.offset(a, b))
        stats.recordOffset(PairOffset.offset(null, b))
        stats.recordOffset(PairOffset.offset(a, null))

        stats.recordTolerance(RegisterTolerance.tolerance(1.0, 24.0))
        stats.recordTolerance(RegisterTolerance.tolerance(2.0, 24.0))
        stats.recordTolerance(RegisterTolerance.tolerance(4.0, 24.0))

        stats.recordCorrect(CorrectedMark.correct(a, 10.0, 10.0, maxShiftPx = 5.0))
        stats.recordCorrect(CorrectedMark.correct(a, 0.0, 0.0, maxShiftPx = 5.0))

        val s = stats.snapshot()
        assertEquals(5, s.totalMarks)
        assertEquals(4, s.blackMarks)
        assertEquals(1, s.vermilionMarks)
        assertEquals(3, s.invalid)
        assertEquals(1, s.assumed)
        assertEquals(1, s.clamped)
        assertEquals(0, s.sizeDiff)
        assertEquals(2, s.missing)
        assertEquals(0, s.perfect)
        assertEquals(1, s.aligned)
        assertEquals(1, s.slight)
        assertEquals(1, s.misprint)
        assertEquals(1, s.misprintMarks)
        assertEquals(1, s.capped)
        assertEquals(1, s.noop)
        assertEquals(5.0, s.maxDistance, 1e-9)
        assertEquals(5.0, s.averageDistance, 1e-9)
    }
}

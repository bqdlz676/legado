package io.legado.app.core.text.layout.folded

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 筒子页中缝占位、左右对位与爬移补偿单测（纯 JVM，只用 org.junit + Kotlin 标准库）。
 *
 * 覆盖口径：①sheetW/H ≤0 判 invalid 返 none；②gutterW 负值钳 0；③中缝超三成压到三成标
 * tooTight；④左右页各让半个中缝且两页等高；⑤leafIndex <0 钳 0 标 clamped；⑥中缝让出后
 * 页宽 ≤0 判 vanished 返空该页；⑦补偿随叶序增长且不超上限标 capped；⑧同帖首页补偿归 0
 * 标 gatherStart；⑨补偿只动横向不改两页高度；⑩对位三项差在容差内标 aligned、超出标
 * misaligned 并给最大差、单侧为空标 oneSide；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class FoldSpreadTest {

    private val spec = FoldSpec.of(400.0, 600.0, 40.0, 4.0, 8)

    // —— ① sheetW/H ≤0 判 invalid 返 none ——

    @Test
    fun `non positive sheet size is invalid and returns none`() {
        val zeroW = FoldSpec.of(0.0, 600.0, 40.0, 2.0, 8)
        assertTrue(zeroW.invalid)
        assertSame(FoldSpec.None, zeroW)

        assertTrue(FoldSpec.of(-1.0, 600.0, 40.0, 2.0, 8).invalid)
        assertTrue(FoldSpec.of(400.0, 0.0, 40.0, 2.0, 8).invalid)
        assertTrue(FoldSpec.of(400.0, -2.0, 40.0, 2.0, 8).invalid)

        // 帖数 ≤0 同样判 invalid，回落默认 8。
        val badGather = FoldSpec.of(400.0, 600.0, 40.0, 2.0, 0)
        assertTrue(badGather.invalid)
        assertEquals(FoldSpec.DEFAULT_PER_GATHER, badGather.perGather)
        assertFalse(spec.invalid)
    }

    // —— ② gutterW 负值钳 0 ——

    @Test
    fun `negative gutter clamped to zero`() {
        val clamped = FoldSpec.of(400.0, 600.0, -10.0, 2.0, 8)
        assertTrue(clamped.clamped)
        assertFalse(clamped.tooTight)
        assertEquals(0.0, clamped.gutterW, 1e-9)
    }

    // —— ③ 中缝超三成压到三成标 tooTight ——

    @Test
    fun `gutter over thirty percent sheet width compressed and flagged`() {
        val tight = FoldSpec.of(400.0, 600.0, 200.0, 2.0, 8)
        assertTrue(tight.tooTight)
        assertFalse(tight.clamped)
        assertEquals(400.0 * FoldSpec.GUTTER_RATIO_CAP, tight.gutterW, 1e-9)
    }

    // —— ④ 左右页各让半个中缝且两页等高 ——

    @Test
    fun `each page yields half gutter and shares equal height`() {
        val spread = Spread.spread(spec, 0)
        val left = requireNotNull(spread.left) { "左页应在场" }
        val right = requireNotNull(spread.right) { "右页应在场" }

        val halfGutter = 40.0 / 2.0
        assertEquals(0.0, left.x, 1e-9)
        assertEquals(400.0 - halfGutter, left.w, 1e-9)
        assertEquals(400.0 + halfGutter, right.x, 1e-9)
        assertEquals(400.0 - halfGutter, right.w, 1e-9)
        assertEquals(left.h, right.h, 1e-9)
        assertEquals(600.0, left.h, 1e-9)
    }

    // —— ⑤ leafIndex <0 钳 0 标 clamped ——

    @Test
    fun `negative leaf index clamped to zero and flagged`() {
        val clamped = Spread.spread(spec, -3)
        assertTrue(clamped.clamped)
        val atZero = Spread.spread(spec, 0)
        val atZeroLeft = requireNotNull(atZero.left) { "零页左页应在场" }
        val clampedLeft = requireNotNull(clamped.left) { "钳制左页应在场" }
        val atZeroRight = requireNotNull(atZero.right) { "零页右页应在场" }
        val clampedRight = requireNotNull(clamped.right) { "钳制右页应在场" }
        assertEquals(atZeroLeft.x, clampedLeft.x, 1e-9)
        assertEquals(atZeroRight.x, clampedRight.x, 1e-9)
    }

    // —— ⑥ 中缝让出后页宽 ≤0 判 vanished 返空该页 ——

    @Test
    fun `page width non positive after gutter carved is vanished and null`() {
        // 直构规格绕过归一化，压出中缝吃掉整页宽的退化情形。
        val wideGutter = 800.0
        val vanishSpec = FoldSpec(
            sheetW = 400.0,
            sheetH = 600.0,
            gutterW = wideGutter,
            creepPx = 4.0,
            perGather = 8,
            invalid = false,
            clamped = false,
            tooTight = false,
        )
        val spread = Spread.spread(vanishSpec, 0)
        assertTrue(spread.vanished)
        assertNull(spread.left)
        assertNull(spread.right)
    }

    // —— ⑦ 补偿随叶序增长且不超上限标 capped ——

    @Test
    fun `creep grows with leaf order and caps at upper bound`() {
        val first = Creep.creep(spec, 1)
        val last = Creep.creep(spec, spec.perGather - 1)

        assertTrue(last.compensation > first.compensation)
        assertEquals(spec.creepPx, last.compensation, 1e-9)
        assertTrue(last.capped)
        assertFalse(first.capped)

        val sequence = (1 until spec.perGather).map { Creep.creep(spec, it).compensation }
        assertTrue(sequence.zipWithNext { a, b -> b >= a }.all { it })
        assertTrue(sequence.all { it <= spec.creepPx + 1e-9 })
    }

    // —— ⑧ 同帖首页补偿归 0 标 gatherStart ——

    @Test
    fun `gather first leaf resets creep to zero`() {
        val head = Creep.creep(spec, 0)
        assertTrue(head.gatherStart)
        assertEquals(0.0, head.compensation, 1e-9)

        val nextGatherHead = Creep.creep(spec, spec.perGather)
        assertTrue(nextGatherHead.gatherStart)
        assertEquals(0.0, nextGatherHead.compensation, 1e-9)
    }

    // —— ⑨ 补偿只动横向不改两页高度 ——

    @Test
    fun `creep shift moves horizontal only and keeps heights`() {
        val spread = Spread.spread(spec, 0)
        val left = requireNotNull(spread.left) { "左页应在场" }
        val right = requireNotNull(spread.right) { "右页应在场" }
        val comp = Creep.creep(spec, 3).compensation

        val shifted = Creep.shift(left, comp)
        assertEquals(left.x + comp, shifted.x, 1e-9)
        assertEquals(left.y, shifted.y, 1e-9)
        assertEquals(left.w, shifted.w, 1e-9)
        assertEquals(left.h, shifted.h, 1e-9)
        assertEquals(left.h, right.h, 1e-9)
    }

    // —— ⑩ 对位：容差内 aligned、超出 misaligned 给最大差、单侧 oneSide ——

    @Test
    fun `alignment reports aligned misaligned and oneSide`() {
        val left = PageRect(20.0, 0.0, 360.0, 600.0)
        val right = PageRect(20.0, 0.0, 360.0, 600.0)

        val ok = Align.align(left, right, 0.5)
        assertTrue(ok.aligned)
        assertFalse(ok.misaligned)
        assertFalse(ok.oneSide)
        assertEquals(0.0, ok.maxDiff, 1e-9)

        // 底边 / 顶边错开 2px，超 0.5 容差；最大差取三项之最大。
        val offsetRight = right.copy(y = 2.0)
        val bad = Align.align(left, offsetRight, 0.5)
        assertFalse(bad.aligned)
        assertTrue(bad.misaligned)
        assertFalse(bad.oneSide)
        assertEquals(2.0, bad.maxDiff, 1e-9)

        val oneSide = Align.align(null, right, 0.5)
        assertTrue(oneSide.oneSide)
        assertFalse(oneSide.aligned)
        assertFalse(oneSide.misaligned)

        // 容差 ≤0 回落默认半像素：0.3px 抖动在回落容差内判齐平。
        val loose = Align.align(left, right.copy(y = 0.3), 0.0)
        assertEquals(Align.DEFAULT_TOLERANCE_PX, loose.tolerance, 1e-9)
        assertTrue(loose.aligned)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = FoldStats()

        val invalidSpec = FoldSpec.None
        val clampedSpec = FoldSpec.of(400.0, 600.0, -10.0, 2.0, 8)
        val tightSpec = FoldSpec.of(400.0, 600.0, 200.0, 2.0, 8)
        val vanishSpec = FoldSpec(
            sheetW = 400.0,
            sheetH = 600.0,
            gutterW = 800.0,
            creepPx = 4.0,
            perGather = 8,
            invalid = false,
            clamped = false,
            tooTight = false,
        )

        stats.recordSpec(invalidSpec)
        stats.recordSpec(clampedSpec)
        stats.recordSpec(tightSpec)

        stats.recordSpread(Spread.spread(spec, 0))
        stats.recordSpread(Spread.spread(vanishSpec, 0))

        stats.recordCreep(Creep.creep(spec, spec.perGather - 1))
        stats.recordCreep(Creep.creep(spec, 0))

        val left = PageRect(20.0, 0.0, 360.0, 600.0)
        val right = PageRect(20.0, 0.0, 360.0, 600.0)
        stats.recordAlign(Align.align(left, right, 0.5))
        stats.recordAlign(Align.align(left, right.copy(y = 2.0), 0.5))
        stats.recordAlign(Align.align(null, right, 0.5))

        val snap = stats.snapshot()
        assertEquals(2, snap.leafCount)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.tooTight)
        assertEquals(1, snap.vanished)
        assertEquals(1, snap.capped)
        assertEquals(1, snap.gatherStart)
        assertEquals(1, snap.aligned)
        assertEquals(1, snap.misaligned)
        assertEquals(1, snap.oneSide)
        assertEquals((0.0 + 0.3) / 2.0, snap.avgGutterRatio, 1e-9)
        assertEquals(2.0, snap.maxAlignmentDeviation, 1e-9)
        assertEquals(1, snap.compensatedLeaves)

        assertEquals(FoldStats.Empty, FoldStats().snapshot())
    }
}

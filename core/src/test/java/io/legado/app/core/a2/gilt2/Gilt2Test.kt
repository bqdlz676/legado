package io.legado.app.core.a2.gilt2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * gilt2 三包件（Leaf / Sheen / GiltStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：尺寸 ≤0 判 invalid；金属度越界钳标 clamped；
 * 半角余弦为负标 noSheen 取 0；角度越界归一 0..360 标 wrapped；
 * 统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Gilt2Test {

    /** 正常：观察方向与光源重合，高光强度满值，不判背面、不归一。 */
    @Test
    fun alignedDirectionsFullSheen() {
        val r = Sheen.sweep(observerDeg = 0.0, lightDeg = 0.0)
        assertFalse(r.noSheen)
        assertFalse(r.wrapped)
        assertEquals(1.0, r.intensity, 1e-9)
        assertEquals(0.0, r.halfAngleDeg, 1e-9)
    }

    /** 边界·非法：两方向夹角过半周，半角余弦为负，标 noSheen 高光取 0。 */
    @Test
    fun backsideDirectionNoSheen() {
        val r = Sheen.sweep(observerDeg = 0.0, lightDeg = 270.0)
        assertTrue(r.noSheen)
        assertEquals(0.0, r.intensity, 1e-9)
    }

    /** 边界·非法：负角度归一到圆周内并标 wrapped；夹角过半周同时落 noSheen 支路。 */
    @Test
    fun negativeAngleWrapped() {
        val r = Sheen.sweep(observerDeg = -10.0, lightDeg = 30.0)
        assertTrue(r.wrapped)
        assertTrue(r.noSheen)
        assertEquals(0.0, r.intensity, 1e-9)
    }

    /** 边界·非法：超周角角度归一到圆周内并标 wrapped；归位后与光源同向、高光满值。 */
    @Test
    fun angleOverFullTurnWrapped() {
        val r = Sheen.sweep(observerDeg = 370.0, lightDeg = 10.0)
        assertTrue(r.wrapped)
        assertFalse(r.noSheen)
        assertEquals(1.0, r.intensity, 1e-9)
    }

    /** 正常：350° 与 -10° 同方向，归一后夹角为零、高光满值。 */
    @Test
    fun oppositeRepresentationsAlign() {
        val r = Sheen.sweep(observerDeg = 350.0, lightDeg = -10.0)
        assertTrue(r.wrapped)
        assertFalse(r.noSheen)
        assertEquals(1.0, r.intensity, 1e-9)
    }

    /** 正常：正尺寸、合法金属度，不作废、不截断。 */
    @Test
    fun validFoilAccepted() {
        val leaf = LeafOps.foil(size = 2.0, metal = 0.6)
        assertFalse(leaf.invalid)
        assertFalse(leaf.clamped)
        assertEquals(2.0, leaf.size, 1e-9)
        assertEquals(0.6, leaf.metal, 1e-9)
    }

    /** 非法输入：尺寸 0 判 invalid，箔片尺寸落 0。 */
    @Test
    fun zeroSizeLeafInvalid() {
        val leaf = LeafOps.foil(size = 0.0, metal = 0.5)
        assertTrue(leaf.invalid)
        assertEquals(0.0, leaf.size, 1e-9)
    }

    /** 非法输入：负尺寸同样判 invalid。 */
    @Test
    fun negativeSizeLeafInvalid() {
        val leaf = LeafOps.foil(size = -1.5, metal = 0.5)
        assertTrue(leaf.invalid)
        assertEquals(0.0, leaf.size, 1e-9)
    }

    /** 边界·非法：金属度 >1 被钳到 1.0 并标 clamped。 */
    @Test
    fun metalAboveOneClamped() {
        val leaf = LeafOps.foil(size = 1.0, metal = 1.4)
        assertTrue(leaf.clamped)
        assertEquals(1.0, leaf.metal, 1e-9)
    }

    /** 边界·非法：负金属度被钳到 0.0 并标 clamped。 */
    @Test
    fun negativeMetalClamped() {
        val leaf = LeafOps.foil(size = 1.0, metal = -0.2)
        assertTrue(leaf.clamped)
        assertEquals(0.0, leaf.metal, 1e-9)
    }

    /** 对账：invalid / clamped / noSheen / wrapped 支路标记逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = GiltStatsRecorder()
        recorder.recordLeaf(LeafOps.foil(0.0, 0.5)) // invalid
        recorder.recordLeaf(LeafOps.foil(1.0, 1.4)) // clamped
        recorder.recordSheen(Sheen.sweep(0.0, 270.0)) // noSheen
        recorder.recordSheen(Sheen.sweep(-10.0, 30.0)) // wrapped
        val stats = recorder.snapshot()
        assertEquals(2L, stats.leafCount)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.noSheen)
        assertEquals(1L, stats.wrapped)
    }

    /** 对账：两片金箔平均金属度、两次扫光平均高光强度与实报一致。 */
    @Test
    fun recorderAveragesMatchInputs() {
        val recorder = GiltStatsRecorder()
        val first = LeafOps.foil(1.0, 0.4)
        val second = LeafOps.foil(1.0, 0.8)
        recorder.recordLeaf(first)
        recorder.recordLeaf(second)
        val sheenA = Sheen.sweep(0.0, 0.0)
        val sheenB = Sheen.sweep(0.0, 60.0)
        recorder.recordSheen(sheenA)
        recorder.recordSheen(sheenB)
        val stats = recorder.snapshot()
        assertEquals(0.6, stats.averageMetal, 1e-9)
        assertEquals((sheenA.intensity + sheenB.intensity) / 2.0, stats.averageSheen, 1e-9)
    }

    /** 边界：空快照各项归零，均值 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, GiltStats.Empty.leafCount)
        assertEquals(0L, GiltStats.Empty.noSheen)
        assertEquals(0L, GiltStats.Empty.wrapped)
        assertEquals(0L, GiltStats.Empty.clamped)
        assertEquals(0L, GiltStats.Empty.invalid)
        assertEquals(0.0, GiltStats.Empty.averageMetal, 1e-9)
        assertEquals(0.0, GiltStats.Empty.averageSheen, 1e-9)
    }
}

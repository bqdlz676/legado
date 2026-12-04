package io.legado.app.core.a2.binding2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * binding2 三件（Thread / Layout / BindingStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：针距 ≤0 判 invalid 取默认 6mm；末针排不到脊口标 overflow
 * 截断；鱼尾非上/中/下三值判 invalid 回中；版心宽超页宽 1/2 标 tooWide 按 1/2 截断；
 * 画像收口 overflow/tooWide/invalid 计数、平均针数与平均版心占比。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Binding2Test {

    /** 正常：针距 10、脊长 30，落针 0/10/20/30，正好排满不标 overflow。 */
    @Test
    fun normalStitchFillsSpineExactly() {
        val stitch = Thread.stitch(pitchMm = 10.0, thicknessMm = 5.0, spineLengthMm = 30.0)
        assertFalse(stitch.invalid)
        assertFalse(stitch.overflow)
        assertEquals(listOf(0.0, 10.0, 20.0, 30.0), stitch.positions)
        assertEquals(28.0, stitch.threadLength, 1e-9)
    }

    /** 边界：针距 6、脊长 30 整除，末针落在脊口，不标 overflow。 */
    @Test
    fun exactDivisibleSpineIsNotOverflow() {
        val stitch = Thread.stitch(6.0, 4.0, 30.0)
        assertFalse(stitch.overflow)
        assertEquals(6, stitch.positions.size)
    }

    /** 边界：针距 7、脊长 30，末针 28 落不到脊口，标 overflow 且针位全部 ≤30。 */
    @Test
    fun leftoverPitchMarksOverflowAndTruncates() {
        val stitch = Thread.stitch(7.0, 4.0, 30.0)
        assertTrue(stitch.overflow)
        assertTrue(stitch.positions.all { it <= 30.0 })
        assertEquals(listOf(0.0, 7.0, 14.0, 21.0, 28.0), stitch.positions)
    }

    /** 非法输入：针距为 0 判 invalid，回退默认 6mm。 */
    @Test
    fun zeroPitchIsInvalidAndDefaults() {
        val stitch = Thread.stitch(0.0, 4.0, 30.0)
        assertTrue(stitch.invalid)
        assertEquals(Thread.DEFAULT_PITCH, stitch.pitch, 1e-9)
    }

    /** 非法输入：针距为负判 invalid，同样回退默认针距。 */
    @Test
    fun negativePitchIsInvalid() {
        val stitch = Thread.stitch(-2.0, 4.0, 30.0)
        assertTrue(stitch.invalid)
        assertEquals(Thread.DEFAULT_PITCH, stitch.pitch, 1e-9)
    }

    /** 正常：版心 40、页宽 100，上鱼尾黑口，占比 0.4 不超半幅。 */
    @Test
    fun normalLayoutResolvesTailAndRatio() {
        val layout = Layout.layout(100.0, 40.0, "上", MouthType.BLACK)
        assertFalse(layout.invalid)
        assertFalse(layout.tooWide)
        assertEquals(FishTail.TOP, layout.tail)
        assertEquals(0.4, layout.coreRatio, 1e-9)
    }

    /** 正常：下鱼尾与中鱼尾方向词分别归一。 */
    @Test
    fun bottomAndMiddleTailResolve() {
        val bottom = Layout.layout(100.0, 40.0, "下", MouthType.WHITE)
        val middle = Layout.layout(100.0, 40.0, "center", MouthType.WHITE)
        assertEquals(FishTail.BOTTOM, bottom.tail)
        assertEquals(FishTail.MIDDLE, middle.tail)
    }

    /** 非法输入：鱼尾方向乱码判 invalid，回退中鱼尾。 */
    @Test
    fun unknownTailIsInvalidAndFallsBackMiddle() {
        val layout = Layout.layout(100.0, 40.0, "斜角", MouthType.BLACK)
        assertTrue(layout.invalid)
        assertEquals(FishTail.MIDDLE, layout.tail)
    }

    /** 边界：版心恰为页宽一半，压阈归合法，不标 tooWide。 */
    @Test
    fun coreAtHalfIsNotTooWide() {
        val layout = Layout.layout(100.0, 50.0, "中", MouthType.WHITE)
        assertFalse(layout.tooWide)
        assertEquals(0.5, layout.coreRatio, 1e-9)
    }

    /** 非法品相：版心 60 超半幅，标 tooWide 并按 1/2 截断到 50。 */
    @Test
    fun overHalfCoreMarksTooWideAndClamps() {
        val layout = Layout.layout(100.0, 60.0, "中", MouthType.BLACK)
        assertTrue(layout.tooWide)
        assertEquals(50.0, layout.coreWidth, 1e-9)
        assertEquals(0.5, layout.coreRatio, 1e-9)
    }

    /** 正常：画像收口三路计数，平均针数只摊合法针脚件。 */
    @Test
    fun statsAggregateCountsAndAverages() {
        val threads = listOf(
            Thread.stitch(10.0, 5.0, 30.0),
            Thread.stitch(7.0, 4.0, 30.0),
            Thread.stitch(0.0, 3.0, 30.0),
        )
        val layouts = listOf(
            Layout.layout(100.0, 40.0, "上", MouthType.BLACK),
            Layout.layout(100.0, 60.0, "中", MouthType.WHITE),
            Layout.layout(100.0, 40.0, "乱码", MouthType.BLACK),
        )
        val stats = BindingStatsBuilder.build(threads, layouts)
        assertEquals(3, stats.bindingCount)
        assertEquals(1, stats.overflowCount)
        assertEquals(1, stats.tooWideCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(4.5, stats.averageStitches, 1e-9)
        assertEquals(1.3 / 3.0, stats.averageCoreRatio, 1e-9)
    }

    /** 边界：全非法针脚件时平均针数记 0，不做除零。 */
    @Test
    fun allInvalidStitchAverageIsZero() {
        val threads = listOf(Thread.stitch(-1.0, 2.0, 20.0))
        val stats = BindingStatsBuilder.build(threads, emptyList())
        assertEquals(0.0, stats.averageStitches, 1e-9)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        assertEquals(BindingStats.Empty, BindingStatsBuilder.build(emptyList(), emptyList()))
    }
}

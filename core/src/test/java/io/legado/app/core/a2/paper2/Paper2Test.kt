package io.legado.app.core.a2.paper2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * paper2 三包件（Fibre / Age / PaperStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：密度 ≤0 判 invalid；线段越出纸面标 clipped 并裁剪
 * 端点；泛黄按年份指数饱和；年份缺失标 unknown 用默认老化度；负年份判
 * invalid 归 0；统计快照与操作逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Paper2Test {

    /** 正常：密度决定条数，落纸面内的端点都被裁到边界框内。 */
    @Test
    fun generateSegmentsWithinBounds() {
        val r = Fibre.generate(density = 0.5, width = 100.0, height = 80.0, seed = 7L)
        assertFalse(r.invalid)
        assertEquals(24, r.segments.size)
        for (s in r.segments) {
            assertTrue(s.x1 in 0.0..100.0)
            assertTrue(s.y1 in 0.0..80.0)
            assertTrue(s.x2 in 0.0..100.0)
            assertTrue(s.y2 in 0.0..80.0)
        }
    }

    /** 正常：同种子生成结果可复现，便于回归对账。 */
    @Test
    fun sameSeedReproducible() {
        val a = Fibre.generate(0.8, 120.0, 90.0, seed = 42L)
        val b = Fibre.generate(0.8, 120.0, 90.0, seed = 42L)
        assertEquals(a.segments.size, b.segments.size)
        assertEquals(a.segments, b.segments)
    }

    /** 边界：裁剪条数不超过线段总数，标记与端点裁剪一致。 */
    @Test
    fun clippedCountWithinSegments() {
        val r = Fibre.generate(1.0, 60.0, 40.0, seed = 3L)
        assertTrue(r.clipped >= 0)
        assertTrue(r.clipped <= r.segments.size)
    }

    /** 非法输入：密度为 0 判 invalid，不产出线段。 */
    @Test
    fun zeroDensityInvalid() {
        val r = Fibre.generate(0.0, 100.0, 80.0)
        assertTrue(r.invalid)
        assertTrue(r.segments.isEmpty())
        assertEquals(0, r.clipped)
    }

    /** 非法输入：负密度同样判 invalid。 */
    @Test
    fun negativeDensityInvalid() {
        val r = Fibre.generate(-0.2, 100.0, 80.0)
        assertTrue(r.invalid)
    }

    /** 边界：纸面宽或高为 0 视为非法纸面，不撒纤维。 */
    @Test
    fun zeroPaperSizeInvalid() {
        val byZeroWidth = Fibre.generate(0.5, 0.0, 80.0)
        val byZeroHeight = Fibre.generate(0.5, 100.0, -1.0)
        assertTrue(byZeroWidth.invalid)
        assertTrue(byZeroHeight.invalid)
    }

    /** 正常：零年份老化度为 0，随年份增大老化度上升。 */
    @Test
    fun agingRisesWithYears() {
        val fresh = Age.age(0.0)
        val old = Age.age(50.0)
        assertFalse(fresh.invalid)
        assertEquals(0.0, fresh.aging, 1e-9)
        assertTrue(old.aging > fresh.aging)
        assertTrue(old.aging <= 1.0)
    }

    /** 边界：很大年份老化度渐近饱和，不超过 1。 */
    @Test
    fun agingSaturatesBelowOne() {
        val r = Age.age(1000.0)
        assertTrue(r.aging > 0.99)
        assertTrue(r.aging <= 1.0)
    }

    /** 边界：年份缺失标 unknown，取默认老化度，不按残损处理。 */
    @Test
    fun missingYearUnknownDefault() {
        val r = Age.age(null)
        assertTrue(r.unknown)
        assertFalse(r.invalid)
        assertEquals(Age.DEFAULT_AGING, r.aging, 1e-9)
    }

    /** 非法输入：负年份判 invalid，老化度归 0。 */
    @Test
    fun negativeYearInvalidZero() {
        val r = Age.age(-5.0)
        assertTrue(r.invalid)
        assertEquals(0.0, r.aging, 1e-9)
    }

    /** 对账：纤维条数/裁剪数与老化 unknown/invalid 逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = PaperStatsRecorder()
        val fibre = Fibre.generate(0.5, 100.0, 80.0, seed = 11L)
        recorder.recordFibre(fibre)
        recorder.recordFibre(Fibre.generate(0.0, 100.0, 80.0)) // invalid
        recorder.recordAge(Age.age(null)) // unknown
        recorder.recordAge(Age.age(-2.0)) // invalid
        recorder.recordAge(Age.age(30.0))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.generateCalls)
        assertEquals(fibre.segments.size.toLong(), stats.fibreCount)
        assertEquals(1L, stats.unknown)
        // 依 KDoc（invalid=密度/纸面非法、负年份）：两类 invalid 同桶，纤维 invalid + 负年份 invalid 共 2 次。
        assertEquals(2L, stats.invalid)
        assertTrue(stats.averageAging > 0.0)
    }

    /** 对账：平均老化度只摊有效请求，unknown 与 invalid 都不进分母。 */
    @Test
    fun averageAgingExcludesUnknownAndInvalid() {
        val recorder = PaperStatsRecorder()
        recorder.recordAge(Age.age(20.0))
        recorder.recordAge(Age.age(40.0))
        recorder.recordAge(Age.age(null))
        recorder.recordAge(Age.age(-1.0))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.unknown + stats.invalid)
        val expect = (Age.age(20.0).aging + Age.age(40.0).aging) / 2.0
        assertEquals(expect, stats.averageAging, 1e-9)
    }

    /** 边界：Empty 快照各项归零，平均老化度不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, PaperStats.Empty.generateCalls)
        assertEquals(0L, PaperStats.Empty.fibreCount)
        assertEquals(0.0, PaperStats.Empty.averageAging, 1e-9)
    }
}

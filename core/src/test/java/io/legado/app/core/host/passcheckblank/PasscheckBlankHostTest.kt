package io.legado.app.core.host.passcheckblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 兜底包测试：六种输入各有确定对象；覆盖正常、边界（0、1、极大、NaN）、幂等与空态。
// 断言均给固定种类或确定数值，不用仅 assertNotNull 的占位断言；全程不抛异常。

class PasscheckBlankHostTest {

    @Test
    fun factoryEmptyBrick() {
        // 空茶砖工厂：三项数值回 0，空态 EMPTY，结构非空。
        val r = PasscheckBlankHost.emptyBrick()
        assertEquals(BlankKind.EMPTY_BRICK, r.kind)
        assertEquals(BlankMark.EMPTY, r.mark)
        assertEquals(BlankCode.EMPTY_BRICK, r.code)
        assertEquals(0.0, r.tea, 1e-9)
    }

    @Test
    fun factoryZeroCount() {
        val r = PasscheckBlankHost.zeroCount()
        assertEquals(BlankKind.ZERO_COUNT, r.kind)
        assertEquals(BlankMark.EMPTY, r.mark)
        assertEquals(BlankCode.ZERO_COUNT, r.code)
    }

    @Test
    fun factoryNegativeHorse() {
        val r = PasscheckBlankHost.negativeHorse()
        assertEquals(BlankKind.NEGATIVE_HORSE, r.kind)
        assertEquals(BlankMark.INVALID, r.mark)
        assertEquals(BlankCode.NEGATIVE_HORSE, r.code)
    }

    @Test
    fun factoryAllNan() {
        val r = PasscheckBlankHost.allNan()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankMark.INVALID, r.mark)
        assertEquals(BlankCode.ALL_NAN, r.code)
    }

    @Test
    fun factoryOverLimit() {
        val r = PasscheckBlankHost.overLimit()
        assertEquals(BlankKind.OVER_LIMIT, r.kind)
        assertEquals(BlankMark.CLAMPED, r.mark)
        assertEquals(BlankCode.OVER_LIMIT, r.code)
    }

    @Test
    fun factoryUnderLimit() {
        val r = PasscheckBlankHost.underLimit()
        assertEquals(BlankKind.UNDER_LIMIT, r.kind)
        assertEquals(BlankMark.CLAMPED, r.mark)
        assertEquals(BlankCode.UNDER_LIMIT, r.code)
    }

    @Test
    fun guardRoutesEmptyBrick() {
        val r = PasscheckBlankHost.guard(BlankInput(0.0, 10.0, 3.0))
        assertEquals(BlankKind.EMPTY_BRICK, r.kind)
        assertEquals(0.0, r.tea, 1e-9)
    }

    @Test
    fun guardRoutesZeroCount() {
        val r = PasscheckBlankHost.guard(BlankInput(10.0, 0.0, 3.0))
        assertEquals(BlankKind.ZERO_COUNT, r.kind)
    }

    @Test
    fun guardRoutesNegativeHorse() {
        val r = PasscheckBlankHost.guard(BlankInput(10.0, 10.0, -2.0))
        assertEquals(BlankKind.NEGATIVE_HORSE, r.kind)
        assertEquals(BlankMark.INVALID, r.mark)
    }

    @Test
    fun guardRoutesAllNan() {
        val r = PasscheckBlankHost.guard(BlankInput(Double.NaN, 10.0, 3.0))
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertEquals(BlankMark.INVALID, r.mark)
    }

    @Test
    fun guardRoutesInfinityAllNan() {
        // 无穷大同样属非有限值，按全 NaN 同一路径收口，不抛异常。
        val r = PasscheckBlankHost.guard(BlankInput(Double.POSITIVE_INFINITY, 10.0, 3.0))
        assertEquals(BlankKind.ALL_NAN, r.kind)
    }

    @Test
    fun guardRoutesOverLimit() {
        val r = PasscheckBlankHost.guard(BlankInput(600.0, 10.0, 3.0))
        assertEquals(BlankKind.OVER_LIMIT, r.kind)
        assertEquals(BlankMark.CLAMPED, r.mark)
    }

    @Test
    fun guardRoutesUnderLimit() {
        // 极微：砖重低于下限，收口为 UNDER_LIMIT，数值回 0。
        val r = PasscheckBlankHost.guard(BlankInput(1.0e-12, 10.0, 3.0))
        assertEquals(BlankKind.UNDER_LIMIT, r.kind)
        assertEquals(0.0, r.tea, 1e-9)
    }

    @Test
    fun guardPlainComputes() {
        // 正常批次：200 斤 / 5 马 = 40 斤每马，折马 2 匹，状态 PLAIN。
        val r = PasscheckBlankHost.guard(BlankInput(10.0, 20.0, 5.0))
        assertEquals(BlankKind.PLAIN, r.kind)
        assertEquals(BlankMark.PLAIN, r.mark)
        assertEquals(200.0, r.tea, 1e-9)
        assertEquals(40.0, r.ratio, 1e-9)
        assertEquals(2.0, r.equivalent, 1e-9)
    }

    @Test
    fun plainZeroHorseRatioZero() {
        // 正常口径下驮马数为 0：总量与当量成立，驮载比回 0，不除零。
        val r = PasscheckBlankHost.guard(BlankInput(10.0, 10.0, 0.0))
        assertEquals(100.0, r.tea, 1e-9)
        assertEquals(0.0, r.ratio, 1e-9)
        assertEquals(1.0, r.equivalent, 1e-9)
    }

    @Test
    fun allFactoriesNonNull() {
        // 六种兜底回执均为非空确定对象，字段齐全，无 null 路径。
        val all = listOf(
            PasscheckBlankHost.emptyBrick(),
            PasscheckBlankHost.zeroCount(),
            PasscheckBlankHost.negativeHorse(),
            PasscheckBlankHost.allNan(),
            PasscheckBlankHost.overLimit(),
            PasscheckBlankHost.underLimit(),
        )
        assertEquals(6, all.size)
        assertTrue(all.all { it.note.isNotEmpty() })
    }

    @Test
    fun factoryIdempotent() {
        // 同工厂两次产出逐字段一致，无隐藏随机或时钟依赖。
        val a = PasscheckBlankHost.guard(BlankInput(1.0e-12, 10.0, 3.0))
        val b = PasscheckBlankHost.guard(BlankInput(1.0e-12, 10.0, 3.0))
        assertEquals(a.kind, b.kind)
        assertEquals(a.code, b.code)
        assertEquals(a.tea, b.tea, 1e-9)
    }

    @Test
    fun statsSnapshotSixBuckets() {
        // 六条回执分入六种兜底桶，另记一条正常；分桶合计等于轮次。
        val rec = PasscheckBlankStatsRecorder()
        rec.record(PasscheckBlankHost.emptyBrick())
        rec.record(PasscheckBlankHost.zeroCount())
        rec.record(PasscheckBlankHost.negativeHorse())
        rec.record(PasscheckBlankHost.allNan())
        rec.record(PasscheckBlankHost.overLimit())
        rec.record(PasscheckBlankHost.underLimit())
        rec.record(PasscheckBlankHost.guard(BlankInput(10.0, 20.0, 5.0)))
        val s = rec.snapshot()
        assertEquals(7, s.rounds)
        assertEquals(1, s.emptyBrickCount)
        assertEquals(1, s.zeroCount)
        assertEquals(1, s.negativeHorseCount)
        assertEquals(1, s.allNanCount)
        assertEquals(1, s.overLimitCount)
        assertEquals(1, s.underLimitCount)
        assertEquals(1, s.plainCount)
        assertEquals(6, s.fallbackRounds())
        assertEquals(s.rounds, s.bucketTotal())
    }

    @Test
    fun describeContainsLabel() {
        val r = PasscheckBlankHost.guard(BlankInput(600.0, 10.0, 3.0))
        val text = PasscheckBlankHost.describe(r)
        assertTrue(text.contains(PasscheckBlankHost.kindLabel(r.kind)))
    }

    @Test
    fun fallbackKindsFixedSix() {
        assertEquals(6, PasscheckBlankHost.fallbackKinds().size)
        assertTrue(!PasscheckBlankHost.isFallback(BlankKind.PLAIN))
        assertTrue(PasscheckBlankHost.isFallback(BlankKind.ALL_NAN))
    }

    @Test
    fun codeOfMapping() {
        assertEquals(BlankCode.OVER_LIMIT, PasscheckBlankHost.codeOf(BlankKind.OVER_LIMIT))
        assertEquals(BlankCode.OK, PasscheckBlankHost.codeOf(BlankKind.PLAIN))
    }

    @Test
    fun safeComputationsNoDivideZero() {
        assertEquals(200.0, PasscheckBlankHost.safeTea(10.0, 20.0), 1e-9)
        assertEquals(0.0, PasscheckBlankHost.safeRatio(200.0, 0.0), 1e-9)
        assertEquals(2.0, PasscheckBlankHost.safeEquivalent(200.0), 1e-9)
        assertEquals(0.0, PasscheckBlankHost.safeTea(Double.NaN, 20.0), 1e-9)
    }

    @Test
    fun routeKindMatchesGuard() {
        val input = BlankInput(600.0, 10.0, 3.0)
        assertEquals(PasscheckBlankHost.guard(input).kind, PasscheckBlankHost.routeKind(input))
    }

    @Test
    fun describeKindFixedLabel() {
        val text = PasscheckBlankHost.describeKind(BlankKind.UNDER_LIMIT)
        assertTrue(text.contains(PasscheckBlankHost.kindLabel(BlankKind.UNDER_LIMIT)))
    }

    @Test
    fun statsFallbackRateAndSummary() {
        val rec = PasscheckBlankStatsRecorder()
        rec.record(PasscheckBlankHost.overLimit())
        rec.record(PasscheckBlankHost.guard(BlankInput(10.0, 20.0, 5.0)))
        val s = rec.snapshot()
        assertEquals(0.5, rec.fallbackRate(), 1e-9)
        val summary = rec.toSummary()
        assertEquals(2, summary.total)
        assertEquals(1, summary.fallback)
        assertEquals(1, summary.plain)
    }

    @Test
    fun specConstantsStable() {
        val spec = PasscheckBlankHost.spec()
        assertEquals(100.0, spec.teaPerHorse, 1e-9)
        assertEquals(500.0, spec.maxWeight, 1e-9)
        assertEquals(1.0e-9, spec.minPositive, 1e-12)
    }

    // 砖重恰好等于重量上限 500：极巨判定为 `> MAX_WEIGHT`，等于不算超上限；
    // 砖重非零、砖数非零、驮马非负，手算落入正常 PLAIN。
    @Test
    fun `砖重恰好等于重量上限判正常`() {
        val r = PasscheckBlankHost.guard(BlankInput(500.0, 10.0, 3.0))
        assertEquals(BlankKind.PLAIN, r.kind)
    }

    // 砖重恰好等于极微下限 1e-9：极微判定为 `< MIN_POSITIVE`，等于不算低于下限；
    // 砖数 10、驮马 3 均在界内，手算落入正常 PLAIN。
    @Test
    fun `砖重恰好等于极微下限判正常`() {
        val r = PasscheckBlankHost.guard(BlankInput(1.0e-9, 10.0, 3.0))
        assertEquals(BlankKind.PLAIN, r.kind)
    }
}

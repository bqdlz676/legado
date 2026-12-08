package io.legado.app.core.host.brickteastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 层级包测试：正例 / 边界（0、1、极大、NaN）/ 非法入参 / 幂等 / 空态 / 等值归属齐备。
// 断言均给固定阶位或确定区间，不用仅 assertNotNull 的占位断言。

class BrickteaStepHostTest {

    @Test
    fun zeroAmountZeroMarket() {
        // 零额落零市，属空态兜底，不作非法处理。
        val v = BrickteaStepHost.classify(0.0)
        assertEquals(MarketStep.ZERO, v.step)
        assertEquals(StepMark.PLAIN, v.mark)
        assertEquals(StepCode.OK, v.code)
    }

    @Test
    fun smallPlain() {
        val v = BrickteaStepHost.classify(50.0)
        assertEquals(MarketStep.SMALL, v.step)
    }

    @Test
    fun boundarySmallMaxAttributedLower() {
        // 恰为 100.0 归小市（低阶上沿），临界额不升入常市。
        val v = BrickteaStepHost.classify(100.0)
        assertEquals(MarketStep.SMALL, v.step)
    }

    @Test
    fun justAboveSmallMaxNormal() {
        // 越过 100.0 线才落常市；0.01 的余量足以升格。
        val v = BrickteaStepHost.classify(100.01)
        assertEquals(MarketStep.NORMAL, v.step)
    }

    @Test
    fun normalPlain() {
        val v = BrickteaStepHost.classify(500.0)
        assertEquals(MarketStep.NORMAL, v.step)
    }

    @Test
    fun boundaryNormalMaxAttributedLower() {
        // 恰为 1000.0 归常市，归低阶口径与小市边界一致。
        val v = BrickteaStepHost.classify(1_000.0)
        assertEquals(MarketStep.NORMAL, v.step)
    }

    @Test
    fun grandPlain() {
        val v = BrickteaStepHost.classify(5_000.0)
        assertEquals(MarketStep.GRAND, v.step)
    }

    @Test
    fun boundaryGrandMaxAttributedLower() {
        // 恰为 10000.0 归大市，官市只收越过此线的额数。
        val v = BrickteaStepHost.classify(10_000.0)
        assertEquals(MarketStep.GRAND, v.step)
    }

    @Test
    fun officialPlain() {
        val v = BrickteaStepHost.classify(20_000.0)
        assertEquals(MarketStep.OFFICIAL, v.step)
        assertTrue(BrickteaStepHost.isOfficial(v))
    }

    @Test
    fun nanAmountInvalid() {
        // NaN 无法与边界比较，第一步收口为非法，不抛异常。
        val v = BrickteaStepHost.classify(Double.NaN)
        assertEquals(StepMark.INVALID, v.mark)
        assertEquals(StepCode.NOT_FINITE, v.code)
        assertEquals(MarketStep.ZERO, v.step)
    }

    @Test
    fun negativeAmountInvalid() {
        // 负额无商贸意义，整批复核；零额走零市，二者分桶不混。
        val v = BrickteaStepHost.classify(-5.0)
        assertEquals(StepMark.INVALID, v.mark)
        assertEquals(StepCode.NEGATIVE, v.code)
    }

    @Test
    fun overLimitClampedOfficial() {
        // 极巨入参夹入官市，标 CLAMPED 提示额数待核，不直接判废。
        val v = BrickteaStepHost.classify(1.0e15)
        assertEquals(MarketStep.OFFICIAL, v.step)
        assertEquals(StepMark.CLAMPED, v.mark)
        assertEquals(StepCode.OVER_LIMIT, v.code)
    }

    @Test
    fun justAboveNormalMaxLandsGrand() {
        // 紧邻常市上界外第一值：1000.01 > NORMAL_MAX=1000.0，越线落大市，不留在常市。
        val v = BrickteaStepHost.classify(1_000.01)
        assertEquals(MarketStep.GRAND, v.step)
    }

    @Test
    fun justAboveGrandMaxLandsOfficial() {
        // 紧邻大市上界外第一值：10000.01 > GRAND_MAX=10000.0，越线落官市。
        val v = BrickteaStepHost.classify(10_000.01)
        assertEquals(MarketStep.OFFICIAL, v.step)
    }

    @Test
    fun maxAmountUpperBoundClosedPlainOfficial() {
        // MAX_AMOUNT=1e12 为闭端：恰等于不触发 >上限 钳制，走落阶 else 分支官市，状态 PLAIN、码 OK。
        val v = BrickteaStepHost.classify(BrickteaStepHost.MAX_AMOUNT)
        assertEquals(MarketStep.OFFICIAL, v.step)
        assertEquals(StepMark.PLAIN, v.mark)
        assertEquals(StepCode.OK, v.code)
    }

    @Test
    fun justAboveMaxAmountClampedOfficial() {
        // 紧邻极巨上限外第一值：1e12 + 1 > MAX_AMOUNT，越出闭区间，夹入官市标 CLAMPED。
        val v = BrickteaStepHost.classify(BrickteaStepHost.MAX_AMOUNT + 1.0)
        assertEquals(MarketStep.OFFICIAL, v.step)
        assertEquals(StepMark.CLAMPED, v.mark)
        assertEquals(StepCode.OVER_LIMIT, v.code)
    }

    @Test
    fun bandsListHasFive() {
        // 区间表固定五档，序值由低到高，供陈列与对账。
        val bands = BrickteaStepHost.bands()
        assertEquals(5, bands.size)
        assertEquals(MarketStep.ZERO, bands[0].step)
        assertEquals(MarketStep.OFFICIAL, bands[4].step)
    }

    @Test
    fun classifyIdempotent() {
        // 同额两次判定阶位与状态一致，无隐藏随机或时钟依赖。
        val a = BrickteaStepHost.classify(888.0)
        val b = BrickteaStepHost.classify(888.0)
        assertEquals(a.step, b.step)
        assertEquals(a.mark, b.mark)
        assertEquals(a.code, b.code)
    }

    @Test
    fun tierIndexOrder() {
        // 序值即深浅：零市到官市递增，对比口径单一。
        assertEquals(0, BrickteaStepHost.tierIndex(MarketStep.ZERO))
        assertEquals(4, BrickteaStepHost.tierIndex(MarketStep.OFFICIAL))
    }

    @Test
    fun compareDirection() {
        // 两批按阶位定高低；同阶记 SAME，不掺交易额差值。
        val low = BrickteaStepHost.classify(50.0)
        val high = BrickteaStepHost.classify(20_000.0)
        assertEquals(StepCompareDir.LOWER, BrickteaStepHost.compare(low, high))
        assertEquals(StepCompareDir.HIGHER, BrickteaStepHost.compare(high, low))
        assertEquals(StepCompareDir.SAME, BrickteaStepHost.compare(low, BrickteaStepHost.classify(60.0)))
    }

    @Test
    fun statsSnapshotBuckets() {
        // 五条回执分入五阶；非法与钳制单独成桶，落阶合计等于 PLAIN 轮次。
        val rec = BrickteaStepStatsRecorder()
        rec.record(BrickteaStepHost.classify(0.0))
        rec.record(BrickteaStepHost.classify(50.0))
        rec.record(BrickteaStepHost.classify(500.0))
        rec.record(BrickteaStepHost.classify(5_000.0))
        rec.record(BrickteaStepHost.classify(20_000.0))
        rec.record(BrickteaStepHost.classify(-1.0))
        rec.record(BrickteaStepHost.classify(1.0e15))
        val s = rec.snapshot()
        assertEquals(7, s.rounds)
        assertEquals(1, s.zeroCount)
        assertEquals(1, s.smallCount)
        assertEquals(1, s.normalCount)
        assertEquals(1, s.grandCount)
        assertEquals(1, s.officialCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.clampedCount)
        assertEquals(5, s.tierTotal)
        assertEquals(2, s.highRounds())
    }

    @Test
    fun describeContainsLabel() {
        val v = BrickteaStepHost.classify(5_000.0)
        val text = BrickteaStepHost.describe(v)
        assertTrue(text.contains(BrickteaStepHost.labelOf(v.step)))
        assertTrue(text.contains(BrickteaStepHost.rangeText(v.step)))
    }

    @Test
    fun boundaryRowsFixedAttribution() {
        // 三道边界逐行落“归低阶”口径，文案与判定一致。
        val rows = BrickteaStepHost.boundaryRows()
        assertEquals(3, rows.size)
        assertEquals(100.0, rows[0].value, 1e-9)
        assertTrue(rows.all { it.attribution.contains("归") })
    }

    @Test
    fun minMaxForStep() {
        assertEquals(1_000.0, BrickteaStepHost.maxAmountFor(MarketStep.NORMAL), 1e-9)
        assertEquals(100.0, BrickteaStepHost.minAmountFor(MarketStep.NORMAL), 1e-9)
    }

    @Test
    fun isBoundaryValue() {
        assertTrue(BrickteaStepHost.isBoundary(1_000.0))
        assertTrue(!BrickteaStepHost.isBoundary(999.0))
    }

    @Test
    fun gapToNextPositive() {
        // 常市 500 距常市上限 1000 缺口 500；官市缺口回 0。
        assertEquals(500.0, BrickteaStepHost.gapToNext(500.0), 1e-9)
        assertEquals(0.0, BrickteaStepHost.gapToNext(20_000.0), 1e-9)
    }

    @Test
    fun escalateDeescalateClamp() {
        assertEquals(MarketStep.NORMAL, BrickteaStepHost.escalate(MarketStep.SMALL))
        assertEquals(MarketStep.OFFICIAL, BrickteaStepHost.escalate(MarketStep.OFFICIAL))
        assertEquals(MarketStep.ZERO, BrickteaStepHost.deescalate(MarketStep.ZERO))
    }

    @Test
    fun tierShareNoDivideZero() {
        assertEquals(0.5, BrickteaStepHost.tierShare(1, 2), 1e-9)
        assertEquals(0.0, BrickteaStepHost.tierShare(1, 0), 1e-9)
    }

    @Test
    fun validateCodes() {
        assertEquals(StepCode.OK, BrickteaStepHost.validate(500.0))
        assertEquals(StepCode.NEGATIVE, BrickteaStepHost.validate(-1.0))
        assertEquals(StepCode.NOT_FINITE, BrickteaStepHost.validate(Double.NaN))
    }

    @Test
    fun statsRecordsAndTopTier() {
        val rec = BrickteaStepStatsRecorder()
        rec.record(BrickteaStepHost.classify(50.0))
        rec.record(BrickteaStepHost.classify(60.0))
        rec.record(BrickteaStepHost.classify(5_000.0))
        val s = rec.snapshot()
        val records = s.records()
        assertEquals(5, records.size)
        assertEquals(2, records[1].count)
        assertEquals(MarketStep.SMALL, s.topTier())
        assertTrue(s.summarize().contains("轮次 3"))
    }

    @Test
    fun specConstantsStable() {
        val spec = BrickteaStepHost.spec()
        assertEquals(100.0, spec.smallMax, 1e-9)
        assertEquals(1_000.0, spec.normalMax, 1e-9)
        assertEquals(10_000.0, spec.grandMax, 1e-9)
    }
}

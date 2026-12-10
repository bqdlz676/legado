package io.legado.app.core.a2.campaign2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * campaign2 三件（MarchTracker / RouteDigest / Campaign2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：非法输入走 invalid 兜底不抛异常；负里程与超目标里程夹取标 clamped；
 * 补给不足当日停驻里程记 0；摘要进度按目标里程折算；统计快照空程归 EMPTY。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Campaign2BatchTest {

    /** 正常：两日按计划里程推进，补给逐日扣减，未到达、未停驻。 */
    @Test
    fun advancesPlannedDistancesWithSupplyDecay() {
        val report = MarchTracker.advance(
            targetDistance = 10.0,
            days = 2,
            planned = listOf(4.0, 3.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        assertFalse(report.arrived)
        assertEquals(0, report.haltedDays)
        assertEquals(7.0, report.totalTraveled, 1e-9)
        assertEquals(2, report.days.size)
        // 依生产件 KDoc：supplyBefore 为当日扣粮前补给，首日即初始补给 5.0。
        assertEquals(5.0, report.days[0].supplyBefore, 1e-9)
        assertEquals(4.0, report.days[0].supplyAfter, 1e-9)
        assertEquals(3.0, report.days[1].supplyAfter, 1e-9)
        assertEquals(Campaign2Verdict.Assumed, report.verdict)
    }

    /** 到达：累计里程抵达目标后，剩余日程停驻，不再继续推进。 */
    @Test
    fun arrivesAndHaltsRemainingDays() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 3,
            planned = listOf(4.0, 3.0, 3.0),
            supply = 6.0,
            dailyConsumption = 1.0,
        )
        assertTrue(report.arrived)
        assertTrue(report.days[1].arrived)
        assertTrue(report.days[2].halted)
        assertEquals(1, report.haltedDays)
        assertEquals(5.0, report.totalTraveled, 1e-9)
    }

    /** 正常：摘要进度按目标里程折算，未掉队时 onTrack 为真。 */
    @Test
    fun digestReportsProgressAndOnTrack() {
        val report = MarchTracker.advance(
            targetDistance = 10.0,
            days = 2,
            planned = listOf(4.0, 3.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        val digest = RouteDigestBuilder.digest(report)
        assertEquals(0.7, digest.progress, 1e-9)
        assertEquals(2, digest.activeDays)
        assertTrue(digest.onTrack)
        assertEquals(4.0, digest.maxDaily, 1e-9)
    }

    /** 边界：缺日里程按 0 补，不越界取计划表之外的值。 */
    @Test
    fun missingDayDistanceDefaultsToZero() {
        val report = MarchTracker.advance(
            targetDistance = 10.0,
            days = 2,
            planned = listOf(2.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        assertEquals(0.0, report.days[1].traveled, 1e-9)
        assertEquals(2.0, report.totalTraveled, 1e-9)
    }

    /** 夹取：当日里程超出剩余目标时夹到剩余目标，整程标 clamped。 */
    @Test
    fun overshootClampedToRemainingTarget() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 1,
            planned = listOf(8.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        assertTrue(report.days[0].clamped)
        assertEquals(5.0, report.totalTraveled, 1e-9)
        assertEquals(Campaign2Verdict.Clamped, report.verdict)
    }

    /** 夹取：负里程夹到 0，当日不产生负推进。 */
    @Test
    fun negativePlannedClampedToZero() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 1,
            planned = listOf(-2.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        assertTrue(report.days[0].clamped)
        assertEquals(0.0, report.days[0].traveled, 1e-9)
        assertEquals(Campaign2Verdict.Clamped, report.verdict)
    }

    /** 边界：目标里程为 0 视为立即到达，进度折算为满。 */
    @Test
    fun zeroTargetArrivesImmediately() {
        val report = MarchTracker.advance(
            targetDistance = 0.0,
            days = 1,
            planned = listOf(3.0),
            supply = 5.0,
            dailyConsumption = 1.0,
        )
        val digest = RouteDigestBuilder.digest(report)
        assertTrue(report.arrived)
        assertEquals(1.0, digest.progress, 1e-9)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致，不除零。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Campaign2StatsRecorder().snapshot()
        assertEquals(Campaign2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgProgress, 1e-9)
    }

    /** 非法输入：日程 ≤0 判 invalid，兜底保留 1 日，不抛异常。 */
    @Test
    fun nonPositiveScheduleFallsBackToInvalid() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 0,
            planned = emptyList(),
            supply = 3.0,
            dailyConsumption = 1.0,
        )
        assertEquals(Campaign2Verdict.Invalid, report.verdict)
        assertEquals(1, report.days.size)
        assertTrue(report.days[0].halted)
    }

    /** 非法输入：目标里程为负判 invalid，兜底里程归零。 */
    @Test
    fun negativeTargetIsInvalid() {
        val report = MarchTracker.advance(
            targetDistance = -1.0,
            days = 1,
            planned = listOf(2.0),
            supply = 3.0,
            dailyConsumption = 1.0,
        )
        assertEquals(Campaign2Verdict.Invalid, report.verdict)
        assertEquals(0.0, report.totalTraveled, 1e-9)
    }

    /** 非法输入：补给为 NaN 判 invalid，不落 null、不兜底成随机值。 */
    @Test
    fun nanSupplyIsInvalid() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 1,
            planned = listOf(2.0),
            supply = Double.NaN,
            dailyConsumption = 1.0,
        )
        assertEquals(Campaign2Verdict.Invalid, report.verdict)
        assertEquals(0, report.clampedDays)
    }

    /** 非法输入：日耗 ≤0 兜底取默认值，补给不会永不扣减。 */
    @Test
    fun nonPositiveConsumptionFallsBackToDefault() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 1,
            planned = listOf(2.0),
            supply = 5.0,
            dailyConsumption = 0.0,
        )
        assertEquals(4.0, report.days[0].supplyAfter, 1e-9)
        assertFalse(report.days[0].halted)
    }

    /** 耗尽：当日补给不够一日之耗，停驻里程记 0，余量清零。 */
    @Test
    fun insufficientSupplyHaltsDay() {
        val report = MarchTracker.advance(
            targetDistance = 5.0,
            days = 1,
            planned = listOf(2.0),
            supply = 1.0,
            dailyConsumption = 2.0,
        )
        assertTrue(report.days[0].halted)
        assertEquals(0.0, report.days[0].traveled, 1e-9)
        assertEquals(0.0, report.days[0].supplyAfter, 1e-9)
    }

    /** 正常：统计累加到达、三态计数、累计里程与平均进度。 */
    @Test
    fun recorderAggregatesMarchFacts() {
        val recorder = Campaign2StatsRecorder()
        val good = MarchTracker.advance(5.0, 2, listOf(4.0, 1.0), 6.0, 1.0)
        recorder.record(good, RouteDigestBuilder.digest(good))

        val bad = MarchTracker.advance(5.0, 1, listOf(8.0), 1.0, 2.0)
        recorder.record(bad, RouteDigestBuilder.digest(bad))

        val stats = recorder.snapshot()
        assertEquals(2, stats.marchCount)
        assertEquals(1, stats.arrivedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(5.0, stats.totalTraveled, 1e-9)
        assertTrue(stats.avgProgress > 0.0)
    }

    /** 非法输入：非法报告摘要回落空摘要并标 invalid，不继承里程进度。 */
    @Test
    fun invalidDigestFallsBackToEmpty() {
        val report = MarchTracker.advance(
            targetDistance = -3.0,
            days = 1,
            planned = listOf(2.0),
            supply = 3.0,
            dailyConsumption = 1.0,
        )
        val digest = RouteDigestBuilder.digest(report)
        assertEquals(Campaign2Verdict.Invalid, digest.verdict)
        assertEquals(0.0, digest.progress, 1e-9)
        assertFalse(digest.onTrack)
    }
}

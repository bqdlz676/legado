// W1071 戥杆形制包 · JUnit4 验收
// 覆盖：正常、边界（0/1/极大/NaN）、非法入参、幂等、空态统计。
package io.legado.app.core.host.dengsteelyform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DengSteelyHostTest {

    private val host = DengSteelyHost()

    // 1. 正常入注：杆长 30、皮重 2、称量 50，应判有效。
    @Test
    fun normalDesignIsValid() {
        val m = host.design(30.0, 2.0, 50.0)
        assertEquals(DengSteelyCode.OK, m.errorCode)
    }

    // 2. 力臂比不小于 1：传统戥子短臂挂货、长臂走砣。
    @Test
    fun armRatioNotLessThanOne() {
        val m = host.design(30.0, 2.0, 50.0)
        assertTrue(m.armRatio >= 1.0)
    }

    // 3. 两支点距离之和等于杆长：切分不丢长度。
    @Test
    fun pivotArmsSumToRod() {
        val m = host.design(30.0, 2.0, 50.0)
        assertEquals(30.0, m.pivotFromPan + m.pivotFromTail, 1e-9)
    }

    // 4. 星档间距为正：有效形制下砣臂可分百等分。
    @Test
    fun spacingIsPositive() {
        val m = host.design(30.0, 2.0, 50.0)
        assertTrue(m.spacing > 0.0)
    }

    // 5. 单星分度值等于最大称量除以百等分。
    @Test
    fun divisionValueMatchesLoad() {
        val m = host.design(30.0, 2.0, 50.0)
        assertEquals(50.0 / DENG_DIVISIONS, m.divisionValue, 1e-9)
    }

    // 6. 杆长为零：无臂可言，判杆长非法。
    @Test
    fun zeroRodIsInvalid() {
        val m = host.design(0.0, 2.0, 50.0)
        assertEquals(DengSteelyCode.ROD_INVALID, m.errorCode)
    }

    // 7. 负杆长：越下界，判杆长非法。
    @Test
    fun negativeRodIsInvalid() {
        val m = host.design(-6.0, 2.0, 50.0)
        assertEquals(DengSteelyCode.ROD_INVALID, m.errorCode)
    }

    // 8. 杆长 NaN：脏值先拦下，不进入比例切分。
    @Test
    fun nanRodIsInvalid() {
        val m = host.design(Double.NaN, 2.0, 50.0)
        assertEquals(DengSteelyCode.ROD_INVALID, m.errorCode)
    }

    // 9. 杆长超上限：判杆长超限。
    @Test
    fun oversizeRodIsInvalid() {
        val m = host.design(500.0, 2.0, 50.0)
        assertEquals(DengSteelyCode.ROD_OVER, m.errorCode)
    }

    // 9a. 杆长恰为下限 5 寸：闭区间收下，判有效。
    @Test
    fun rodAtLowerBoundAccepted() {
        // 手算：rod=5.0 不满足 `<DENG_MIN_ROD`，皮重 2<称量 50，全闸通过。
        val m = host.design(DENG_MIN_ROD, 2.0, 50.0)
        assertEquals(DengSteelyCode.OK, m.errorCode)
    }

    // 9b. 杆长低于下限 0.1 寸：判杆长非法（复用 ROD_INVALID）。
    @Test
    fun rodBelowLowerBoundRejected() {
        // 手算：rod=4.9 <5.0，落入下限闸；尚未走到上限与称量判定。
        val m = host.design(4.9, 2.0, 50.0)
        assertEquals(DengSteelyCode.ROD_INVALID, m.errorCode)
    }

    // 9c. 杆长恰为上限 300 寸：闭区间收下，判有效。
    @Test
    fun rodAtUpperBoundAccepted() {
        // 手算：rod=300.0 不满足 `>DENG_MAX_ROD`，其余入参合法。
        val m = host.design(DENG_MAX_ROD, 2.0, 50.0)
        assertEquals(DengSteelyCode.OK, m.errorCode)
    }

    // 9d. 最大称量恰为上限 1000 两：闭区间收下，判有效。
    @Test
    fun loadAtUpperBoundAccepted() {
        // 手算：maxLoad=1000.0 不满足 `>DENG_MAX_LOAD`，皮重 2<1000，全闸通过。
        val m = host.design(30.0, 2.0, DENG_MAX_LOAD)
        assertEquals(DengSteelyCode.OK, m.errorCode)
    }

    // 10. 皮重为负：判皮重非法。
    @Test
    fun negativeTareIsInvalid() {
        val m = host.design(30.0, -1.0, 50.0)
        assertEquals(DengSteelyCode.TARE_NEGATIVE, m.errorCode)
    }

    // 11. 最大称量为零：无星档可刻，判称量非法。
    @Test
    fun zeroLoadIsInvalid() {
        val m = host.design(30.0, 2.0, 0.0)
        assertEquals(DengSteelyCode.LOAD_INVALID, m.errorCode)
    }

    // 12. 最大称量超上限：判称量超限。
    @Test
    fun oversizeLoadIsInvalid() {
        val m = host.design(30.0, 2.0, 5000.0)
        assertEquals(DengSteelyCode.LOAD_OVER, m.errorCode)
    }

    // 13. 皮重压过称量：秤无余量，判皮重压秤。
    @Test
    fun tareOverLoadIsInvalid() {
        val m = host.design(30.0, 60.0, 50.0)
        assertEquals(DengSteelyCode.TARE_OVER_LOAD, m.errorCode)
    }

    // 14. 零皮重：臂比退化为 1，不除零。
    @Test
    fun zeroTareFallsBackToEqualArm() {
        val m = host.design(30.0, 0.0, 50.0)
        assertEquals(DengSteelyCode.OK, m.errorCode)
        assertEquals(1.0, m.armRatio, 1e-9)
    }

    // 15. 幂等：同一入注算两次结果一致。
    @Test
    fun designIsIdempotent() {
        val a = host.design(30.0, 2.0, 50.0)
        val b = host.design(30.0, 2.0, 50.0)
        assertEquals(a.armRatio, b.armRatio, 1e-9)
        assertEquals(a.spacing, b.spacing, 1e-9)
    }

    // 16. 空批统计：均值与极值置零，不产 NaN。
    @Test
    fun emptyStatsAreZeroed() {
        val stats = DengSteelyStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertTrue(stats.avgArmRatio.isFinite())
        assertTrue(stats.avgSpacing.isFinite())
        assertFalse(stats.avgArmRatio.isNaN())
    }

    // 17. 统计错误分布：一条有效一条非法，非法计入台账。
    @Test
    fun statsTallyInvalid() {
        val models = listOf(
            host.design(30.0, 2.0, 50.0),
            host.design(-1.0, 2.0, 50.0)
        )
        val stats = DengSteelyStats().summarize(models)
        assertEquals(2, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(1, stats.invalid)
        assertEquals(1, stats.errorTally[DengSteelyCode.ROD_INVALID])
    }

    // 18. 批量入注：顺序保留，单条越界不连累其余。
    @Test
    fun designAllIsolatesInvalid() {
        val models = host.designAll(listOf(Triple(30.0, 2.0, 50.0), Triple(-1.0, 2.0, 50.0)))
        assertEquals(2, models.size)
        assertEquals(DengSteelyCode.OK, models[0].errorCode)
        assertEquals(DengSteelyCode.ROD_INVALID, models[1].errorCode)
    }

    // 19. 星档表百等分：首颗间距与半星值，末颗抵砣臂、累计满称量。
    @Test
    fun starPositionsListHundredStars() {
        val m = host.design(30.0, 2.0, 50.0)
        val stars = host.starPositions(m)
        assertEquals(100, stars.size)
        assertEquals(1, stars.first().index)
        assertEquals(m.spacing, stars.first().position, 1e-9)
        assertEquals(0.5, stars.first().divisionValue, 1e-9)
        assertEquals(100, stars.last().index)
        assertEquals(m.pivotFromTail, stars.last().position, 1e-9)
        assertEquals(50.0, stars.last().divisionValue, 1e-9)
    }

    // 20. 越界模型不出星档表。
    @Test
    fun starPositionsEmptyForInvalid() {
        val bad = host.design(-1.0, 2.0, 50.0)
        assertTrue(host.starPositions(bad).isEmpty())
    }

    // 21. 零点砣位：正常折算约 0.588，零皮重在支点，越界回零。
    @Test
    fun zeroPositionNormalAndZeroTare() {
        val m = host.design(30.0, 2.0, 50.0)
        assertEquals(0.588235, host.zeroPosition(m), 1e-6)
        assertEquals(0.0, host.zeroPosition(host.design(30.0, 0.0, 50.0)), 1e-9)
        assertEquals(0.0, host.zeroPosition(host.design(-1.0, 2.0, 50.0)), 1e-9)
    }

    // 22. 力矩复核：空盘压住，满载砣位逼近杆尾不算自洽。
    @Test
    fun momentCheckZeroBalancedFullNot() {
        val m = host.design(30.0, 2.0, 50.0)
        val check = host.checkMoments(m)
        assertTrue(check.zeroBalanced)
        assertFalse(check.fullLoadBalanced)
    }

    // 23. 建议级别：本例含一条改进，两条提示。
    @Test
    fun adviseLevelsIncludeImprovement() {
        val advices = host.advise(host.design(30.0, 2.0, 50.0))
        assertTrue(advices.any { it.level == "改进" })
        assertEquals(2, advices.count { it.level == "提示" })
    }

    // 24. 戥型按单星分度值归四档，越界回未定型。
    @Test
    fun gradeByDivisionValue() {
        assertEquals(DengGrade.LARGE, host.gradeOf(host.design(30.0, 2.0, 50.0)))
        assertEquals(DengGrade.MID, host.gradeOf(host.design(30.0, 2.0, 12.0)))
        assertEquals(DengGrade.SMALL, host.gradeOf(host.design(30.0, 2.0, 3.0)))
        // 皮重 2 > 称量 1，落 TARE_OVER_LOAD 非法模型（DengSteelyHost:39-41），gradeOf 回未定型
        assertEquals("未定型", host.gradeOf(host.design(30.0, 2.0, 1.0)))
        assertEquals("未定型", host.gradeOf(host.design(-1.0, 2.0, 50.0)))
    }

    // 25. 统计极值星档戥型归集、建议归集、错误码释义与批评语。
    @Test
    fun statsDerivedMinRodStarsGradeAndVerdict() {
        val statsHost = DengSteelyStats()
        val models = listOf(host.design(30.0, 2.0, 50.0), host.design(-1.0, 2.0, 50.0))
        val stats = statsHost.summarize(models)
        assertEquals(0.5, stats.validRate, 1e-9)
        assertEquals(30.0, stats.minRod, 1e-9)
        assertEquals(100, stats.starTotal)
        assertEquals(1, stats.gradeTally[DengGrade.LARGE])
        val advice = statsHost.adviceTally(models)
        // 非法模型记 1 条改进（Host:139）；有效模型砣尾余量不足 5% 再记 1 条（Host:159-160），合计 2
        assertEquals(2, advice["改进"])
        assertEquals("杆长非法", statsHost.bucketName(DengSteelyCode.ROD_INVALID))
        assertEquals("未归类", statsHost.bucketName(999))
        assertEquals("存在改进项，先返工刻星与支点", statsHost.verdict(stats, advice))
    }
}

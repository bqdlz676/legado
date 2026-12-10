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
}

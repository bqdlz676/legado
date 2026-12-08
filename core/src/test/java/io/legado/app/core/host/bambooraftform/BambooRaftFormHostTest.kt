package io.legado.app.core.host.bambooraftform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bambooraftform 单测（JUnit4）。
 * 覆盖：正常核定、边界值（下限/上限/0/1/极大/NaN）、非法入参、幂等、空态汇总、等值归属。
 */
class BambooRaftFormHostTest {

    @Test
    fun `正常形制核定返回合法结果且三项数值为正`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_OK, r.errorCode)
        assertTrue(r.poleCount > 0)
        assertTrue(r.displacementM3 > 0.0)
        assertTrue(r.ratedLoadKg > 0.0)
    }

    @Test
    fun `竹根数按排宽除以竹径向上取整`() {
        // 1.5 米宽 / 0.06 米径 = 25 根，恰为整数仍取 25
        assertEquals(25, BambooRaftFormHost.poleCount(1.5, 6.0))
    }

    @Test
    fun `竹径下限 1 厘米归属合法`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 1.0)
        assertEquals(BambooRaftFormModel.CODE_OK, r.errorCode)
    }

    @Test
    fun `竹径上限 30 厘米归属合法`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 30.0)
        assertEquals(BambooRaftFormModel.CODE_OK, r.errorCode)
    }

    @Test
    fun `排长下限 0 点 1 米归属合法`() {
        val r = BambooRaftFormHost.form(0.1, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_OK, r.errorCode)
    }

    @Test
    fun `排长上限 100 米归属合法`() {
        val r = BambooRaftFormHost.form(100.0, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_OK, r.errorCode)
    }

    @Test
    fun `排长为零判非法且数值归零`() {
        val r = BambooRaftFormHost.form(0.0, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_LENGTH, r.errorCode)
        assertEquals(0, r.poleCount)
        assertEquals(0.0, r.displacementM3, 1e-9)
        assertEquals(0.0, r.ratedLoadKg, 1e-9)
    }

    @Test
    fun `负排长判非法`() {
        val r = BambooRaftFormHost.form(-3.0, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_LENGTH, r.errorCode)
    }

    @Test
    fun `排宽为零判非法`() {
        val r = BambooRaftFormHost.form(6.0, 0.0, 6.0)
        assertEquals(BambooRaftFormModel.CODE_WIDTH, r.errorCode)
    }

    @Test
    fun `竹径为零判非法不除零`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 0.0)
        assertEquals(BambooRaftFormModel.CODE_DIAMETER, r.errorCode)
    }

    @Test
    fun `竹径为 NaN 判非法`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, Double.NaN)
        assertEquals(BambooRaftFormModel.CODE_DIAMETER, r.errorCode)
    }

    @Test
    fun `排长为 NaN 判非法`() {
        val r = BambooRaftFormHost.form(Double.NaN, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_LENGTH, r.errorCode)
    }

    @Test
    fun `负竹径判非法`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, -2.0)
        assertEquals(BambooRaftFormModel.CODE_DIAMETER, r.errorCode)
    }

    @Test
    fun `极巨排长越上限判非法`() {
        val r = BambooRaftFormHost.form(99999.0, 1.5, 6.0)
        assertEquals(BambooRaftFormModel.CODE_LENGTH, r.errorCode)
    }

    @Test
    fun `极微排宽越下限判非法`() {
        val r = BambooRaftFormHost.form(6.0, 0.0001, 6.0)
        assertEquals(BambooRaftFormModel.CODE_WIDTH, r.errorCode)
    }

    @Test
    fun `同一入参两次核定结果一致满足幂等`() {
        val first = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        val second = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        assertEquals(first, second)
    }

    @Test
    fun `空批汇总返回归零兜底不抛异常`() {
        val stats = BambooRaftFormStatsHost.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.avgRatedLoadKg, 1e-9)
        assertEquals(0.0, BambooRaftFormStatsHost.validRatio(emptyList()), 1e-9)
    }

    @Test
    fun `汇总只累计合法结果非法结果计入无效计数`() {
        val ok = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        val bad = BambooRaftFormHost.form(0.0, 1.5, 6.0)
        val stats = BambooRaftFormStatsHost.summarize(listOf(ok, bad))
        assertEquals(2, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(1, stats.invalid)
        assertTrue(stats.totalRatedLoadKg > 0.0)
    }

    @Test
    fun `额定载重小于净浮力已折安全系数`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        val netBuoyancy = (BambooRaftFormModel.WATER_DENSITY - BambooRaftFormModel.BAMBOO_DENSITY) * r.displacementM3
        assertTrue(r.ratedLoadKg <= netBuoyancy + 1e-9)
    }

    @Test
    fun `零体积载重返回零不除零`() {
        assertEquals(0.0, BambooRaftFormHost.ratedLoadKg(0.0), 1e-9)
        assertEquals(0.0, BambooRaftFormStatsHost.avgLoadPerPole(emptyList()), 1e-9)
    }

    @Test
    fun `validate 按排长排宽竹径分别落码`() {
        assertEquals(BambooRaftFormModel.CODE_OK, BambooRaftFormHost.validate(6.0, 1.5, 6.0))
        assertEquals(BambooRaftFormModel.CODE_LENGTH, BambooRaftFormHost.validate(0.0, 1.5, 6.0))
        assertEquals(BambooRaftFormModel.CODE_WIDTH, BambooRaftFormHost.validate(6.0, 0.0, 6.0))
        assertEquals(BambooRaftFormModel.CODE_DIAMETER, BambooRaftFormHost.validate(6.0, 1.5, 0.0))
    }

    @Test
    fun `poleCount 非整宽向上取整零径归零`() {
        assertEquals(19, BambooRaftFormHost.poleCount(1.5, 8.0))
        assertEquals(0, BambooRaftFormHost.poleCount(1.5, 0.0))
        assertEquals(0, BambooRaftFormHost.poleCount(1.5, -2.0))
    }

    @Test
    fun `displacementM3 零根零径归零`() {
        assertEquals(0.0, BambooRaftFormHost.displacementM3(6.0, 1.5, 0.0, 25), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.displacementM3(6.0, 1.5, 6.0, 0), 1e-9)
    }

    @Test
    fun `checkDimensions 三项合法混排逐项落位`() {
        val ok = BambooRaftFormHost.checkDimensions(6.0, 1.5, 6.0)
        assertTrue(ok.all { it.ok })
        val mixed = BambooRaftFormHost.checkDimensions(0.0, 1.5, 6.0)
        assertEquals(false, mixed[0].ok)
        assertEquals(true, mixed[1].ok)
        assertEquals(true, mixed[2].ok)
    }

    @Test
    fun `hullAreaM2 面积乘积非正归零`() {
        assertEquals(9.0, BambooRaftFormHost.hullAreaM2(6.0, 1.5), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.hullAreaM2(0.0, 1.5), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.hullAreaM2(-6.0, 1.5), 1e-9)
    }

    @Test
    fun `poleDensityPerM2 根数除以面积零根归零`() {
        assertEquals(25.0 / 9.0, BambooRaftFormHost.poleDensityPerM2(25, 9.0), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.poleDensityPerM2(0, 9.0), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.poleDensityPerM2(25, 0.0), 1e-9)
    }

    @Test
    fun `draftEstimate 载重除以排面零载重归零`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        assertEquals(r.ratedLoadKg / (1000.0 * 9.0), BambooRaftFormHost.draftEstimate(r.ratedLoadKg, 6.0, 1.5), 1e-9)
        assertEquals(0.0, BambooRaftFormHost.draftEstimate(0.0, 6.0, 1.5), 1e-9)
    }

    @Test
    fun `loadClassOf 中载档 boundsSummary 含区间`() {
        val r = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        assertEquals(LoadClass.MEDIUM, BambooRaftFormHost.loadClassOf(r))
        assertTrue(BambooRaftFormHost.boundsSummary().contains("排长"))
    }

    @Test
    fun `统计分桶档位合计重载占比单根承载`() {
        val ok = BambooRaftFormHost.form(6.0, 1.5, 6.0)
        val bad = BambooRaftFormHost.form(0.0, 1.5, 6.0)
        val results = listOf(ok, bad)
        val buckets = BambooRaftFormStatsHost.bucketByClass(results)
        assertEquals(1, buckets[LoadClass.MEDIUM.label])
        assertEquals(ok.ratedLoadKg, BambooRaftFormStatsHost.loadTotalOfClass(results, LoadClass.MEDIUM), 1e-9)
        assertEquals(0.0, BambooRaftFormStatsHost.heavyRatio(results), 1e-9)
        assertEquals(ok.ratedLoadKg / ok.poleCount, BambooRaftFormStatsHost.avgLoadPerPole(results), 1e-9)
    }

    @Test
    fun `width boundary endpoints stay valid`() {
        val low = BambooRaftFormHost.form(6.0, BambooRaftFormModel.WIDTH_MIN, 6.0)
        assertEquals(BambooRaftFormModel.CODE_OK, low.errorCode)
        val high = BambooRaftFormHost.form(6.0, BambooRaftFormModel.WIDTH_MAX, 6.0)
        assertEquals(BambooRaftFormModel.CODE_OK, high.errorCode)
    }

    @Test
    fun `load class gates close at hundred fifty and four hundred`() {
        assertEquals(LoadClass.LIGHT, LoadClass.of(149.9))
        assertEquals(LoadClass.MEDIUM, LoadClass.of(150.0))
        assertEquals(LoadClass.HEAVY, LoadClass.of(400.0))
    }
}

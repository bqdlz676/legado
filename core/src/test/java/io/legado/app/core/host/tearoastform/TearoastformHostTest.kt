package io.legado.app.core.host.tearoastform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 茶焙形制推算测试。
 * 覆盖正常推算、边界值、非法入参、非有限数、幂等、空态汇总与失败归零。
 */
class TearoastformHostTest {

    private val host = TearoastformHost()
    private val stats = TearoastformStats()

    @Test
    fun `正常投料推算出干茶量失水率与炭量`() {
        val r = host.compute(10.0, 0.75, 2.0)
        assertEquals(TearoastformConst.OK, r.errorCode)
        assertEquals(0.69, r.waterLossRate, 1e-6)
        assertTrue(r.roastableTeaKg > 0.0)
        assertTrue(r.charcoalKg > 0.0)
    }

    @Test
    fun `鲜叶偏干时失水率钳到零不负挂`() {
        val r = host.compute(10.0, 0.03, 2.0)
        assertEquals(TearoastformConst.OK, r.errorCode)
        assertEquals(0.0, r.waterLossRate, 1e-6)
    }

    @Test
    fun `摊层越厚炭耗越高`() {
        val weight = 10.0
        val moisture = 0.75
        val thin = host.compute(weight, moisture, 2.0)
        val thick = host.compute(weight, moisture, 10.0)
        assertTrue(thick.charcoalKg > thin.charcoalKg)
    }

    @Test
    fun `零鲜叶重判投料越界`() {
        val r = host.compute(0.0, 0.75, 2.0)
        assertEquals(TearoastformConst.ERR_WEIGHT_OUT, r.errorCode)
    }

    @Test
    fun `负鲜叶重判投料越界`() {
        val r = host.compute(-3.0, 0.75, 2.0)
        assertEquals(TearoastformConst.ERR_WEIGHT_OUT, r.errorCode)
    }

    @Test
    fun `含水率超上限判越界`() {
        val r = host.compute(10.0, 0.98, 2.0)
        assertEquals(TearoastformConst.ERR_MOISTURE_OUT, r.errorCode)
    }

    @Test
    fun `含水率为负判越界`() {
        val r = host.compute(10.0, -0.1, 2.0)
        assertEquals(TearoastformConst.ERR_MOISTURE_OUT, r.errorCode)
    }

    @Test
    fun `摊叶厚度超上限判越界`() {
        val r = host.compute(10.0, 0.75, 20.0)
        assertEquals(TearoastformConst.ERR_THICKNESS_OUT, r.errorCode)
    }

    @Test
    fun `摊叶厚度低于下限判越界`() {
        val r = host.compute(10.0, 0.75, 0.2)
        assertEquals(TearoastformConst.ERR_THICKNESS_OUT, r.errorCode)
    }

    @Test
    fun `鲜叶重为 NaN 判非有限`() {
        val r = host.compute(Double.NaN, 0.75, 2.0)
        assertEquals(TearoastformConst.ERR_NOT_FINITE, r.errorCode)
    }

    @Test
    fun `含水率为无穷大判非有限`() {
        val r = host.compute(10.0, Double.POSITIVE_INFINITY, 2.0)
        assertEquals(TearoastformConst.ERR_NOT_FINITE, r.errorCode)
    }

    @Test
    fun `上限边界值照常接受`() {
        val r = host.compute(500.0, 0.95, 15.0)
        assertEquals(TearoastformConst.OK, r.errorCode)
    }

    @Test
    fun `同一输入两次推算结果一致幂等`() {
        val first = host.compute(8.5, 0.72, 3.0)
        val second = host.compute(8.5, 0.72, 3.0)
        assertEquals(first.roastableTeaKg, second.roastableTeaKg, 1e-12)
        assertEquals(first.charcoalKg, second.charcoalKg, 1e-12)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun `失败记录量值全部归零`() {
        val r = host.compute(-1.0, 0.75, 2.0)
        assertEquals(0.0, r.roastableTeaKg, 1e-12)
        assertEquals(0.0, r.waterLossRate, 1e-12)
        assertEquals(0.0, r.charcoalKg, 1e-12)
    }

    @Test
    fun `预校验正常投料返回通过码`() {
        val input = TearoastformInput(10.0, 0.75, 2.0)
        assertEquals(TearoastformConst.OK, host.precheck(input))
    }

    @Test
    fun `预校验负投料返回错误码`() {
        val input = TearoastformInput(-1.0, 0.75, 2.0)
        assertEquals(TearoastformConst.ERR_WEIGHT_OUT, host.precheck(input))
    }

    @Test
    fun `小焙批次档级标注`() {
        val r = host.compute(3.0, 0.75, 2.0)
        assertEquals(TearoastformConst.CLASS_SMALL, r.batchClass)
    }

    // 手算：鲜叶重 `>0`、含水率 `>=0.0`、厚度 `>=0.5`，下限端点含边界；
    // 0.01kg / 含水率 0.0 / 厚度 0.5cm 三参均不越界，落 OK。
    @Test
    fun `下限端点含水率零厚度零点五合法`() {
        val r = host.compute(0.01, 0.0, 0.5)
        assertEquals(TearoastformConst.OK, r.errorCode)
    }

    // 手算：紧邻上限第一值 500.1>500 归 WEIGHT_OUT、0.951>0.95 归 MOISTURE_OUT、15.01>15.0 归 THICKNESS_OUT。
    @Test
    fun `紧邻上限第一值三参分别越界`() {
        assertEquals(TearoastformConst.ERR_WEIGHT_OUT, host.compute(500.1, 0.75, 2.0).errorCode)
        assertEquals(TearoastformConst.ERR_MOISTURE_OUT, host.compute(10.0, 0.951, 2.0).errorCode)
        assertEquals(TearoastformConst.ERR_THICKNESS_OUT, host.compute(10.0, 0.75, 15.01).errorCode)
    }

    // 手算：档级 `<=5.0` 小焙、`<=20.0` 中焙、其余大焙；5.0 与 20.0 含边界，20.1 紧邻上界之外归大焙。
    @Test
    fun `档级界五与二十归属`() {
        assertEquals(TearoastformConst.CLASS_SMALL, host.compute(5.0, 0.75, 2.0).batchClass)
        assertEquals(TearoastformConst.CLASS_MID, host.compute(20.0, 0.75, 2.0).batchClass)
        assertEquals(TearoastformConst.CLASS_LARGE, host.compute(20.1, 0.75, 2.0).batchClass)
    }

    @Test
    fun `批次汇总区分正常与错误并给出合格率`() {
        val results = listOf(
            host.compute(10.0, 0.75, 2.0),
            host.compute(10.0, 0.75, 2.0),
            host.compute(-1.0, 0.75, 2.0)
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(2, summary.okCount)
        assertEquals(1, summary.errorCount)
        assertEquals(2.0 / 3.0, stats.passRatio(results), 1e-9)
    }
}

package io.legado.app.core.host.palmfanform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 形制包测试：覆盖正常推算、量程边界、非法入参、幂等、空态统计与除零防护。
class PalmfanformHostTest {

    private val host = PalmfanformHost()

    @Test
    fun `正常入参形制有效`() {
        val model = host.compute(20.0, 10.0, 12)
        assertEquals(FORM_OK, model.code)
        assertTrue(model.isValid())
    }

    @Test
    fun `扇面面积按半圆盘推算`() {
        val model = host.compute(20.0, 10.0, 12)
        val expected = 0.5 * Math.PI * 10.0 * 10.0
        assertEquals(expected, model.area, 1e-6)
    }

    @Test
    fun `蒲叶张数向上取整`() {
        val model = host.compute(20.0, 10.0, 12)
        assertEquals(2, model.leafCount)
    }

    @Test
    fun `握持力臂含质心偏移`() {
        val model = host.compute(20.0, 10.0, 12)
        val expected = 10.0 + HALF_DISK_CENTER_RATIO * 10.0
        assertEquals(expected, model.arm, 1e-6)
    }

    @Test
    fun `下边界径一厘米有效`() {
        val model = host.compute(DIAMETER_MIN, HANDLE_MIN, RIBS_MIN)
        assertEquals(FORM_OK, model.code)
    }

    @Test
    fun `上边界径六十厘米有效`() {
        val model = host.compute(DIAMETER_MAX, HANDLE_MAX, RIBS_MAX)
        assertEquals(FORM_OK, model.code)
    }

    @Test
    fun `零扇面径判越界`() {
        val model = host.compute(0.0, 10.0, 12)
        assertEquals(FORM_ERR_DIAMETER, model.code)
    }

    @Test
    fun `超上限径判越界`() {
        val model = host.compute(61.0, 10.0, 12)
        assertEquals(FORM_ERR_DIAMETER, model.code)
    }

    @Test
    fun `负柄长判越界`() {
        val model = host.compute(20.0, -1.0, 12)
        assertEquals(FORM_ERR_HANDLE, model.code)
    }

    @Test
    fun `柄长超上限判越界`() {
        val model = host.compute(20.0, 61.0, 12)
        assertEquals(FORM_ERR_HANDLE, model.code)
    }

    @Test
    fun `零扇骨数判非法`() {
        val model = host.compute(20.0, 10.0, 0)
        assertEquals(FORM_ERR_RIBS, model.code)
    }

    @Test
    fun `扇骨数超上限判非法`() {
        val model = host.compute(20.0, 10.0, 33)
        assertEquals(FORM_ERR_RIBS, model.code)
    }

    @Test
    fun `扇面径 NaN 判数值脏`() {
        val model = host.compute(Double.NaN, 10.0, 12)
        assertEquals(FORM_ERR_NUMERIC, model.code)
    }

    @Test
    fun `柄长 NaN 判数值脏`() {
        val model = host.compute(20.0, Double.NaN, 12)
        assertEquals(FORM_ERR_NUMERIC, model.code)
    }

    @Test
    fun `重复推算幂等一致`() {
        val first = host.compute(20.0, 10.0, 12)
        val second = host.compute(20.0, 10.0, 12)
        assertEquals(first.fingerprint(), second.fingerprint())
        assertEquals(first.area, second.area, 1e-9)
    }

    @Test
    fun `极小合法值不除零`() {
        val model = host.compute(1.0, 0.0, 1)
        assertTrue(model.area > 0.0)
        assertTrue(model.ribSpacing() >= 0.0)
    }

    @Test
    fun `批量统计有效与非法计数`() {
        val items = host.computeBatch(
            listOf(
                Triple(20.0, 10.0, 12),
                Triple(0.0, 10.0, 12),
                Triple(20.0, -1.0, 12)
            )
        )
        val stats = PalmfanformStatsCollector().tally(items)
        assertEquals(3, stats.total)
        assertEquals(1, stats.valid)
        assertEquals(2, stats.invalid)
    }

    @Test
    fun `空批量统计回落零不除零`() {
        val stats = PalmfanformStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.averageArea, 1e-9)
        assertEquals(0.0, stats.maxArm, 1e-9)
    }

    @Test
    fun `模型派生查询与摘要口径一致`() {
        val m = host.compute(20.0, 10.0, 12)
        assertEquals(10.0 * Math.PI / 12.0, m.ribSpacing(), 1e-6)
        // why：半圆弧长口径为 π·r（r=径/2=10），主件 PalmfanformModel.kt L107-109；旧值为旧主件行为。
        assertEquals(10.0 * Math.PI, m.arcLength(), 1e-6)
        assertEquals(m.area / 12.0, m.areaPerRib(), 1e-6)
        assertTrue(!m.isLargeFan())
        assertTrue(m.isLightHandle())
        assertEquals("20.0|10.0|12", m.fingerprint())
        assertTrue(m.summary().contains("骨 12"))
        assertTrue(m.summary().contains("叶 2 张"))

        val large = host.compute(30.0, 10.0, 12)
        assertTrue(large.isLargeFan())
    }

    @Test
    fun `Host 校验器与统计辅助函数口径一致`() {
        assertEquals(FORM_OK, host.validate(20.0, 10.0, 12))
        assertEquals(FORM_ERR_DIAMETER, host.validate(0.0, 10.0, 12))
        assertEquals(FORM_ERR_HANDLE, host.validate(20.0, -1.0, 12))
        assertEquals(FORM_ERR_RIBS, host.validate(20.0, 10.0, 0))

        // why：arcLength(径20) 按 π·d/2=π·r，r=10，主件 PalmfanformHost.kt L92-94；旧值为旧主件行为。
        assertEquals(10.0 * Math.PI, host.arcLength(20.0), 1e-6)
        assertEquals(0.0, host.arcLength(0.0), 1e-9)
        assertEquals(2, host.leafBudget(157.0))
        assertEquals(0, host.leafBudget(0.0))
        assertTrue(host.inRange(20.0, 10.0))
        assertTrue(!host.inRange(0.0, 10.0))

        val items = host.computeBatch(
            listOf(
                Triple(20.0, 10.0, 12),
                Triple(0.0, 10.0, 12),
                Triple(20.0, -1.0, 12)
            )
        )
        val collector = PalmfanformStatsCollector()
        assertEquals(1, host.validOnly(items).size)
        assertEquals(2.0 / 3.0, collector.rejectRate(items), 1e-9)
        assertEquals(0, collector.largeFanCount(items))
        assertEquals(1, collector.lightHandleCount(items))
        assertEquals(2, collector.totalLeaves(items))
        // why：totalArc 汇总唯一合法条目（径20，r=10）的半圆弧长 π·r=10π，与主件 arcLength 口径一致；旧值为旧主件行为。
        assertEquals(10.0 * Math.PI, collector.totalArc(items), 1e-6)
    }
}

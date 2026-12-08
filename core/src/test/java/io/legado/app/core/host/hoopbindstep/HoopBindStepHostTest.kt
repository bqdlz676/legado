package io.legado.app.core.host.hoopbindstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 箍桶分阶 Host/Stats 验收：覆盖落阶、边界就高归属、非法入参、幂等与汇总。 */
class HoopBindStepHostTest {

    private val host = HoopBindStepHost()
    private val stats = HoopBindStepStats()
    private val totalHeight = 100.0

    @Test
    fun `桶底附近落选板阶`() {
        val result = host.classify(HoopStageInput(5.0, totalHeight))
        assertEquals(HoopStageCode.OK, result.errorCode)
        assertEquals(HoopStage.SELECT_BOARD, result.stage)
    }

    @Test
    fun `边界 0 点 20 归高阶刨弧`() {
        val result = host.classify(HoopStageInput(20.0, totalHeight))
        assertEquals(HoopStage.PLANE_ARC, result.stage)
    }

    @Test
    fun `边界 0 点 45 归高阶拼桶`() {
        val result = host.classify(HoopStageInput(45.0, totalHeight))
        assertEquals(HoopStage.JOIN_BODY, result.stage)
    }

    @Test
    fun `边界 0 点 70 归高阶上箍`() {
        val result = host.classify(HoopStageInput(70.0, totalHeight))
        assertEquals(HoopStage.PUT_HOOP, result.stage)
    }

    @Test
    fun `边界 0 点 90 归高阶试漏`() {
        val result = host.classify(HoopStageInput(90.0, totalHeight))
        assertEquals(HoopStage.TEST_LEAK, result.stage)
    }

    @Test
    fun `中段 0 点 30 落刨弧阶`() {
        val result = host.classify(HoopStageInput(30.0, totalHeight))
        assertEquals(HoopStage.PLANE_ARC, result.stage)
    }

    @Test
    fun `中段 0 点 55 落拼桶阶`() {
        val result = host.classify(HoopStageInput(55.0, totalHeight))
        assertEquals(HoopStage.JOIN_BODY, result.stage)
    }

    @Test
    fun `上段 0 点 80 落上箍阶`() {
        val result = host.classify(HoopStageInput(80.0, totalHeight))
        assertEquals(HoopStage.PUT_HOOP, result.stage)
    }

    @Test
    fun `近顶 0 点 99 落试漏阶`() {
        val result = host.classify(HoopStageInput(99.0, totalHeight))
        assertEquals(HoopStage.TEST_LEAK, result.stage)
    }

    @Test
    fun `总高 NaN 落有限性码不抛异常`() {
        val result = host.classify(HoopStageInput(10.0, Double.NaN))
        assertEquals(HoopStageCode.ERR_HEIGHT_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `箍位 NaN 落有限性码`() {
        val result = host.classify(HoopStageInput(Double.NaN, totalHeight))
        assertEquals(HoopStageCode.ERR_POSITION_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `总高非正落总高非法码`() {
        val result = host.classify(HoopStageInput(10.0, 0.0))
        assertEquals(HoopStageCode.ERR_TOTAL_HEIGHT_NON_POSITIVE, result.errorCode)
    }

    @Test
    fun `箍位为负落负位码`() {
        val result = host.classify(HoopStageInput(-5.0, totalHeight))
        assertEquals(HoopStageCode.ERR_POSITION_NEGATIVE, result.errorCode)
    }

    @Test
    fun `箍位超高落超顶码`() {
        val result = host.classify(HoopStageInput(120.0, totalHeight))
        assertEquals(HoopStageCode.ERR_POSITION_OVER_TOP, result.errorCode)
    }

    @Test
    fun `正常总高给出四档箍位高度`() {
        val bands = host.bandHeights(totalHeight)
        assertEquals(4, bands.size)
        assertTrue(bands[0] > 0.0)
        assertTrue(bands[3] < totalHeight)
    }

    @Test
    fun `非法总高箍位表为空而非 null`() {
        val bands = host.bandHeights(0.0)
        assertTrue(bands.isEmpty())
    }

    @Test
    fun `同一入参两次落阶幂等相等`() {
        val input = HoopStageInput(60.0, totalHeight)
        assertEquals(host.classify(input), host.classify(input))
    }

    @Test
    fun `批量汇总推进到最高阶并计数`() {
        val results = listOf(
            host.classify(HoopStageInput(5.0, totalHeight)),
            host.classify(HoopStageInput(55.0, totalHeight)),
            host.classify(HoopStageInput(95.0, totalHeight)),
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.totalValid)
        assertEquals(HoopStage.TEST_LEAK, summary.furthestStage)
        assertEquals(1, summary.stageCounts[HoopStage.JOIN_BODY])
    }

    // 对账 · 箍道文案与箍位高度：首道底箍、末道口箍；0.12 处箍位 12 厘米。
    @Test
    fun `band label and band heights`() {
        assertEquals("底箍", host.bandLabel(0))
        assertEquals("口箍", host.bandLabel(3))
        assertEquals("未压箍", host.bandLabel(-1))
        assertEquals(12.0, host.bandHeights(totalHeight)[0], 1e-9)
    }

    // 对账 · 边界跨度、中段比例与箍道数：刨弧拼桶边界差 0.25 对应 25 厘米；上箍中段 0.80；试漏不压箍。
    @Test
    fun `boundary span midpoint and hoop bands`() {
        assertEquals(25.0, stats.boundarySpanCm(totalHeight, 0.45, 0.20), 1e-9)
        assertEquals(0.80, stats.stageMidpointRatio(HoopStage.PUT_HOOP), 1e-9)
        assertEquals(0, stats.hoopBandsForStage(HoopStage.TEST_LEAK))
    }
}

package io.legado.app.core.host.hollowcarvestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 掏膛分阶包测试（JUnit4）。
 * 覆盖五阶落阶、四档边界归属、非法入参、工序推进、幂等与关键阶段判定。
 */
class HollowCarveStepHostTest {

    private val host = HollowCarveStepHost()
    private val stats = HollowCarveStepStats()

    @Test
    fun `厚胎落入选木阶`() {
        val model = host.resolveStage(50.0)
        assertEquals(HollowCarveStage.SELECT_WOOD, model.stage)
    }

    @Test
    fun `边界四十归选木厚侧`() {
        val model = host.resolveStage(40.0)
        assertEquals(HollowCarveStage.SELECT_WOOD, model.stage)
    }

    @Test
    fun `边界二十五归开料厚侧`() {
        val model = host.resolveStage(25.0)
        assertEquals(HollowCarveStage.ROUGH_CUT, model.stage)
    }

    @Test
    fun `边界十二归掏膛厚侧`() {
        val model = host.resolveStage(12.0)
        assertEquals(HollowCarveStage.HOLLOW, model.stage)
    }

    @Test
    fun `边界六归开音孔厚侧`() {
        val model = host.resolveStage(6.0)
        assertEquals(HollowCarveStage.SOUND_HOLE, model.stage)
    }

    @Test
    fun `薄壁落入打磨阶`() {
        val model = host.resolveStage(3.0)
        assertEquals(HollowCarveStage.POLISH, model.stage)
    }

    @Test
    fun `NaN 壁厚判 NaN 错误`() {
        val model = host.resolveStage(Double.NaN)
        assertEquals(HollowCarveStepCode.ERR_NAN, model.statusCode)
    }

    @Test
    fun `负壁厚判负值错误`() {
        val model = host.resolveStage(-2.0)
        assertEquals(HollowCarveStepCode.ERR_NEGATIVE, model.statusCode)
    }

    @Test
    fun `由腹径膛深反推壁厚落阶`() {
        val model = host.resolveFromDimensions(60.0, 30.0)
        assertTrue(model.isResolved)
    }

    @Test
    fun `腹径非正判维度无效`() {
        val model = host.resolveFromDimensions(0.0, 10.0)
        assertEquals(HollowCarveStepCode.ERR_DIM_INVALID, model.statusCode)
    }

    @Test
    fun `相邻工序可推进`() {
        assertTrue(host.canAdvance(HollowCarveStage.SELECT_WOOD, HollowCarveStage.ROUGH_CUT))
    }

    @Test
    fun `跳阶推进不合法`() {
        assertFalse(host.canAdvance(HollowCarveStage.SELECT_WOOD, HollowCarveStage.HOLLOW))
    }

    @Test
    fun `待削壁厚为非负`() {
        val model = host.resolveStage(50.0)
        assertTrue(host.removalToNext(model) >= 0.0)
    }

    @Test
    fun `打磨阶无下一阶`() {
        val model = host.resolveStage(3.0)
        assertEquals("无", host.nextStageLabel(model))
    }

    @Test
    fun `汇总进度与区间文字非空`() {
        val model = host.resolveFromDimensions(60.0, 30.0)
        val summary = stats.summarize(model, host)
        assertTrue(summary.bandText.isNotBlank())
        assertTrue(summary.craftNote.isNotBlank())
    }

    @Test
    fun `两次落阶结果一致幂等`() {
        val first = host.resolveStage(18.0)
        val second = host.resolveStage(18.0)
        assertEquals(first.stage, second.stage)
        assertEquals(first.wallThickness, second.wallThickness, 1e-9)
    }

    @Test
    fun `腹径预检下限`() {
        assertTrue(host.precheckBelly(30.0))
        assertFalse(host.precheckBelly(20.0))
    }

    @Test
    fun `掏膛属关键阶段`() {
        val model = host.resolveStage(18.0)
        assertTrue(stats.isCriticalStage(model))
    }
}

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
    fun `壁厚零闭端落入打磨阶`() {
        // 0.0 非负（不触发 ERR_NEGATIVE），不满足任一阶下界，落打磨阶 [0,6) 闭端下界。
        val model = host.resolveStage(0.0)
        assertEquals(HollowCarveStage.POLISH, model.stage)
        assertTrue(model.isResolved)
    }

    @Test
    fun `边界六开侧紧邻归打磨`() {
        // 6.0 归开音孔厚侧；5.99 不足 6.0 下界，开区间上界外侧紧邻值落打磨阶。
        val model = host.resolveStage(5.99)
        assertEquals(HollowCarveStage.POLISH, model.stage)
    }

    // 手算：四档边界归厚侧，邻外第一值 39.99<40 落开料(2)，24.99<25 落掏膛(3)，11.99<12 落开音孔(4)。
    @Test
    fun `三道阶界邻外第一值落入薄侧阶`() {
        assertEquals(HollowCarveStage.ROUGH_CUT, host.resolveStage(39.99).stage)
        assertEquals(HollowCarveStage.HOLLOW, host.resolveStage(24.99).stage)
        assertEquals(HollowCarveStage.SOUND_HOLE, host.resolveStage(11.99).stage)
    }

    // 手算：腹径预检 `>=MIN_BELLY_FOR_STEP(30.0)`，30.0 压线通过，29.99 邻外第一值不通过。
    @Test
    fun `腹径预检下限邻外第一值不通过`() {
        assertTrue(host.precheckBelly(30.0))
        assertFalse(host.precheckBelly(29.99))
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

    // 对账 · 反推壁厚：腹径 60、膛深 30 单边壁厚 15，落掏膛，下一阶为开音孔。
    @Test
    fun `dimensions derive thickness hollow and next label`() {
        val model = host.resolveFromDimensions(60.0, 30.0)
        assertEquals(15.0, model.wallThickness, 1e-9)
        assertEquals(HollowCarveStage.HOLLOW, model.stage)
        assertEquals("开音孔", host.nextStageLabel(model))
    }

    // 对账 · 工序名顺序与掏膛进度归一。
    @Test
    fun `stage sequence labels and hollow progress`() {
        assertEquals(listOf("选木", "开料", "掏膛", "开音孔", "打磨"), host.stageSequence())
        val hollow = host.resolveStage(18.0)
        assertEquals(0.5, stats.progress(hollow), 1e-9)
    }
}

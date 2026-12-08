package io.legado.app.core.host.sugarmillstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 熬煮分阶测试：覆盖五段落阶、四条边界归属、非法锤度、幂等与汇总口径。
 * 边界归属写死为归高阶，测试同时锁住下界含、上界不含。
 */
class SugarmillStepHostTest {

    @Test
    fun `清汁段低锤度落一阶`() {
        val model = SugarmillStepHost.classify(10.0)
        assertEquals(SugarmillStepModel.STAGE_CLEAR, model.stageCode)
        assertTrue(model.isValid)
    }

    @Test
    fun `开泡段落二阶`() {
        val model = SugarmillStepHost.classify(20.0)
        assertEquals(SugarmillStepModel.STAGE_FOAM, model.stageCode)
    }

    @Test
    fun `密泡段落三阶`() {
        val model = SugarmillStepHost.classify(28.0)
        assertEquals(SugarmillStepModel.STAGE_DENSE, model.stageCode)
    }

    @Test
    fun `砂粒段落四阶`() {
        val model = SugarmillStepHost.classify(40.0)
        assertEquals(SugarmillStepModel.STAGE_GRAIN, model.stageCode)
    }

    @Test
    fun `起锅段落五阶`() {
        val model = SugarmillStepHost.classify(70.0)
        assertEquals(SugarmillStepModel.STAGE_READY, model.stageCode)
    }

    @Test
    fun `边界十六归高阶开泡`() {
        val model = SugarmillStepHost.classify(16.0)
        assertEquals(SugarmillStepModel.STAGE_FOAM, model.stageCode)
    }

    @Test
    fun `边界二十四归高阶密泡`() {
        val model = SugarmillStepHost.classify(24.0)
        assertEquals(SugarmillStepModel.STAGE_DENSE, model.stageCode)
    }

    @Test
    fun `边界三十二归高阶砂粒`() {
        val model = SugarmillStepHost.classify(32.0)
        assertEquals(SugarmillStepModel.STAGE_GRAIN, model.stageCode)
    }

    @Test
    fun `边界六十二归高阶起锅`() {
        val model = SugarmillStepHost.classify(62.0)
        assertEquals(SugarmillStepModel.STAGE_READY, model.stageCode)
    }

    // 手算：落阶 `>=` 归高阶，邻外第一值 31.999<32 落密泡(3)、61.999<62 落砂粒(4)，不越入上一阶。
    @Test
    fun `密泡砂粒分界下邻各留低阶`() {
        assertEquals(SugarmillStepModel.STAGE_DENSE, SugarmillStepHost.classify(31.999).stageCode)
        assertEquals(SugarmillStepModel.STAGE_GRAIN, SugarmillStepHost.classify(61.999).stageCode)
    }

    @Test
    fun `边界下邻十五点九九九仍归清汁`() {
        val model = SugarmillStepHost.classify(15.999)
        assertEquals(SugarmillStepModel.STAGE_CLEAR, model.stageCode)
    }

    @Test
    fun `锤度零落清汁`() {
        val model = SugarmillStepHost.classify(0.0)
        assertEquals(SugarmillStepModel.STAGE_CLEAR, model.stageCode)
    }

    @Test
    fun `NaN 锤度返回非有限码`() {
        val model = SugarmillStepHost.classify(Double.NaN)
        assertEquals(SugarmillStepModel.CODE_NON_FINITE, model.errorCode)
        assertFalse(model.isValid)
    }

    @Test
    fun `负锤度返回负值码`() {
        val model = SugarmillStepHost.classify(-3.0)
        assertEquals(SugarmillStepModel.CODE_NEGATIVE, model.errorCode)
    }

    @Test
    fun `锤度超一百返回超限码`() {
        val model = SugarmillStepHost.classify(105.0)
        assertEquals(SugarmillStepModel.CODE_OVER_LIMIT, model.errorCode)
    }

    // 量程边界：判定式 `brix > 100.0` 才超限（Host:52），上界 100 包容性；
    // 手算 100.0 不命中超限，且 ≥ BOUND_FOUR(62) → 起锅五阶。
    @Test
    fun `锤度恰等于一百仍落起锅阶`() {
        val model = SugarmillStepHost.classify(100.0)
        assertEquals(SugarmillStepModel.CODE_OK, model.errorCode)
        assertTrue(model.isValid)
        assertEquals(SugarmillStepModel.STAGE_READY, model.stageCode)
    }

    @Test
    fun `同一锤度两次判阶一致幂等`() {
        val first = SugarmillStepHost.classify(35.0)
        val second = SugarmillStepHost.classify(35.0)
        assertEquals(first, second)
    }

    @Test
    fun `边界与下邻落入不同阶`() {
        val atBound = SugarmillStepHost.classify(24.0)
        val below = SugarmillStepHost.classify(23.999)
        assertTrue(atBound.stageCode != below.stageCode)
    }

    @Test
    fun `起锅之后无下一阶`() {
        assertNull(SugarmillStepHost.nextStageCode(SugarmillStepModel.STAGE_READY))
    }

    @Test
    fun `汇总按阶计数`() {
        val models = listOf(
            SugarmillStepHost.classify(10.0),
            SugarmillStepHost.classify(20.0),
            SugarmillStepHost.classify(20.0)
        )
        val stats = SugarmillStepStats.summarize(models)
        assertEquals(3, stats.validCount)
        assertEquals(1, SugarmillStepStats.countOf(stats, SugarmillStepModel.STAGE_CLEAR))
        assertEquals(2, SugarmillStepStats.countOf(stats, SugarmillStepModel.STAGE_FOAM))
    }

    @Test
    fun `空批次汇总归零`() {
        val stats = SugarmillStepStats.summarize(emptyList())
        assertEquals(0, stats.validCount)
        assertEquals(0, stats.dominantStage)
        assertEquals(0.0, SugarmillStepStats.averageBrix(emptyList()), 1e-9)
    }

    @Test
    fun `回退工序链判为不连续`() {
        val continuous = listOf(
            SugarmillStepModel.STAGE_CLEAR,
            SugarmillStepModel.STAGE_FOAM,
            SugarmillStepModel.STAGE_DENSE
        )
        val rolledBack = listOf(
            SugarmillStepModel.STAGE_FOAM,
            SugarmillStepModel.STAGE_CLEAR
        )
        assertTrue(SugarmillStepHost.isChainContinuous(continuous))
        assertFalse(SugarmillStepHost.isChainContinuous(rolledBack))
    }
}

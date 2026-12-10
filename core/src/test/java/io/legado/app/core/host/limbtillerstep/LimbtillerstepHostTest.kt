package io.legado.app.core.host.limbtillerstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 分阶包测试：覆盖四档归属、边界等值归属、非法入参、工序推进、幂等与空态统计。
class LimbtillerstepHostTest {

    private val host = LimbtillerstepHost()

    @Test
    fun `轻弩力值落一档`() {
        val model = host.classify(10.0)
        assertEquals(STEP_OK, model.code)
        assertEquals(1, model.grade)
        assertEquals("轻弩", model.gradeName)
    }

    @Test
    fun `中弩力值落二档`() {
        val model = host.classify(40.0)
        assertEquals(2, model.grade)
        assertEquals("中弩", model.gradeName)
    }

    @Test
    fun `重弩力值落三档`() {
        val model = host.classify(90.0)
        assertEquals(3, model.grade)
        assertEquals("重弩", model.gradeName)
    }

    @Test
    fun `强弩力值落四档`() {
        val model = host.classify(150.0)
        assertEquals(4, model.grade)
        assertEquals("强弩", model.gradeName)
    }

    @Test
    fun `边界二十归中弩高阶`() {
        val model = host.classify(BOUND_MID)
        assertEquals(2, model.grade)
        assertTrue(model.atBoundary())
    }

    @Test
    fun `边界六十归重弩高阶`() {
        val model = host.classify(BOUND_HEAVY)
        assertEquals(3, model.grade)
        assertTrue(model.atBoundary())
    }

    @Test
    fun `边界一百二十归强弩高阶`() {
        val model = host.classify(BOUND_STRONG)
        assertEquals(4, model.grade)
        assertTrue(model.atBoundary())
    }

    @Test
    fun `零力落轻弩档`() {
        val model = host.classify(0.0)
        assertEquals(STEP_OK, model.code)
        assertEquals(1, model.grade)
    }

    @Test
    fun `超上限力判越界`() {
        val model = host.classify(301.0)
        assertEquals(STEP_ERR_FORCE, model.code)
    }

    @Test
    fun `负力判越界`() {
        val model = host.classify(-5.0)
        assertEquals(STEP_ERR_FORCE, model.code)
    }

    @Test
    fun `力值 NaN 判数值脏`() {
        val model = host.classify(Double.NaN)
        assertEquals(STEP_ERR_NUMERIC, model.code)
    }

    @Test
    fun `工序推进到下一阶`() {
        val model = host.classify(10.0)
        val advanced = host.advance(model)
        assertEquals(model.stageIndex + 1, advanced.stageIndex)
        assertEquals(STAGE_NAMES[1], advanced.stageName)
    }

    @Test
    fun `末阶校准不再越界推进`() {
        var model = host.classify(150.0)
        repeat(STAGE_NAMES.size) {
            model = host.advance(model)
        }
        assertTrue(model.isFinalStage())
        assertEquals(STAGE_NAMES.last(), model.stageName)
    }

    @Test
    fun `重复落阶幂等一致`() {
        val first = host.classify(40.0)
        val second = host.classify(40.0)
        assertEquals(first.fingerprint(), second.fingerprint())
        assertEquals(first.grade, second.grade)
    }

    @Test
    fun `强弩起步工序为张弦`() {
        val model = host.classify(150.0)
        assertEquals("张弦", model.stageName)
    }

    @Test
    fun `批量统计档位计数`() {
        val items = host.classifyBatch(listOf(10.0, 40.0, 90.0, 150.0, -1.0))
        val stats = LimbtillerstepStatsCollector().tally(items)
        assertEquals(5, stats.total)
        assertEquals(4, stats.valid)
        assertEquals(1, stats.invalid)
        assertEquals(1, stats.grade1)
        assertEquals(1, stats.grade2)
        assertEquals(1, stats.grade3)
        assertEquals(1, stats.grade4)
    }

    @Test
    fun `空批量统计回落零不除零`() {
        val stats = LimbtillerstepStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.averageForce, 1e-9)
        assertEquals(0, stats.finishedCount)
    }

    @Test
    fun `完工率无有效条目回落零`() {
        val rate = LimbtillerstepStatsCollector().finishedRate(emptyList())
        assertEquals(0.0, rate, 1e-9)
    }

    @Test
    fun `废品率为非法条目占比`() {
        val items = host.classifyBatch(listOf(10.0, 40.0, 90.0, 150.0, -1.0))
        assertEquals(1.0 / 5.0, LimbtillerstepStatsCollector().rejectRate(items), 1e-9)
    }

    @Test
    fun `重械件数归重弩加强弩`() {
        val items = host.classifyBatch(listOf(10.0, 40.0, 90.0, 150.0))
        assertEquals(2, LimbtillerstepStatsCollector().heavyCount(items))
    }

    @Test
    fun `边界件数按三条边界累计`() {
        val items = host.classifyBatch(listOf(BOUND_MID, BOUND_HEAVY, BOUND_STRONG))
        assertEquals(3, LimbtillerstepStatsCollector().boundaryCount(items))
    }

    @Test
    fun `平均工序序号按有效条目折算`() {
        val items = host.classifyBatch(listOf(10.0, 40.0, 90.0, 150.0))
        assertEquals(1.5, LimbtillerstepStatsCollector().averageStageIndex(items), 1e-9)
    }

    @Test
    fun `量程自检合法与越界分别判定`() {
        assertTrue(host.inRange(150.0))
        assertTrue(!host.inRange(301.0))
    }

    @Test
    fun `非法模型推进时原样回落`() {
        val invalid = host.classify(-1.0)
        val advanced = host.advance(invalid)
        assertEquals(invalid.stageIndex, advanced.stageIndex)
        assertEquals(invalid.grade, advanced.grade)
    }

    @Test
    fun `stage and grade name fallbacks out of range`() {
        assertEquals(STAGE_NAMES[0], host.stageNameAt(99))
        assertEquals(GRADE_NAMES[0], host.gradeNameOf(99))
    }

    @Test
    fun `next stage clamps at final and stage count`() {
        assertEquals(STAGE_NAMES.size - 1, host.nextStage(STAGE_NAMES.size - 1))
        assertEquals(STAGE_NAMES.size, host.stageCount())
    }

    @Test
    fun `strong count and average progress`() {
        val items = host.classifyBatch(listOf(10.0, 40.0, 90.0, 150.0))
        assertEquals(1, LimbtillerstepStatsCollector().strongCount(items))
        assertEquals(0.5, LimbtillerstepStatsCollector().averageProgress(items), 1e-9)
    }
}

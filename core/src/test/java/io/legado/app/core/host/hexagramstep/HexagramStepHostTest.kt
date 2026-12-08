package io.legado.app.core.host.hexagramstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卦阶切分（step）测试：覆盖六位落阶、五爻并入四阶的等值归属、越界与空态。
 * 等值归属写死：四爻五爻同归四阶，六爻独归上阶，用例逐一锁住该口径。
 */
class HexagramStepHostTest {

    private val host = HexagramStepHost()
    private val stats = HexagramStepStats()

    /** 初爻落初阶。 */
    @Test
    fun `初爻落初阶`() {
        val placement = host.classify(1)
        assertEquals(HexagramStage.STAGE_CHU, placement.stage)
        assertTrue(placement.isValid)
    }

    /** 二爻落二阶。 */
    @Test
    fun `二爻落二阶`() {
        assertEquals(HexagramStage.STAGE_ER, host.classify(2).stage)
    }

    /** 三爻落三阶。 */
    @Test
    fun `三爻落三阶`() {
        assertEquals(HexagramStage.STAGE_SAN, host.classify(3).stage)
    }

    /** 四爻落四阶。 */
    @Test
    fun `四爻落四阶`() {
        assertEquals(HexagramStage.STAGE_SI, host.classify(4).stage)
    }

    /** 等值归属：五爻并入四阶，不另立阶。 */
    @Test
    fun `五爻归四阶`() {
        assertEquals(HexagramStage.STAGE_SI, host.classify(5).stage)
    }

    /** 上爻落上阶。 */
    @Test
    fun `上爻落上阶`() {
        assertEquals(HexagramStage.STAGE_SHANG, host.classify(6).stage)
    }

    /** 边界：位序零判无效。 */
    @Test
    fun `零位序判无效`() {
        val placement = host.classify(0)
        assertFalse(placement.isValid)
    }

    /** 边界：位序七越界判无效。 */
    @Test
    fun `七位序越界`() {
        assertFalse(host.classify(7).isValid)
    }

    /** 非法入参：负位序判无效，不抛异常。 */
    @Test
    fun `负位序判无效`() {
        assertFalse(host.classify(-3).isValid)
    }

    /** 整卦六位落阶通过，各阶计数与明细一致。 */
    @Test
    fun `整卦六位落阶通过`() {
        val outcome = host.classifyHexagram(listOf(1, 2, 3, 4, 5, 6))
        assertEquals(0, outcome.errorCode)
        assertEquals(6, outcome.placements.size)
        assertEquals(2, outcome.stageCounts[3])
    }

    /** 空序列定格错误码一。 */
    @Test
    fun `空序列定格错误`() {
        val outcome = host.classifyHexagram(emptyList())
        assertEquals(1, outcome.errorCode)
        assertTrue(outcome.placements.isEmpty())
    }

    /** 含越界位序定格错误码二，有效位仍给落阶。 */
    @Test
    fun `含越界位序定格错误二`() {
        val outcome = host.classifyHexagram(listOf(1, 9, 3))
        assertEquals(2, outcome.errorCode)
        assertEquals(1, outcome.placements.count { !it.isValid })
    }

    /** 边界表固定五阶，与枚举口径一致。 */
    @Test
    fun `边界表共五阶`() {
        assertEquals(5, host.boundaryRows().size)
    }

    /** 幂等：同位序连续判定两次结果一致。 */
    @Test
    fun `重复判定结果一致`() {
        assertEquals(host.classify(5), host.classify(5))
    }

    /** 统计层：正常样本覆盖率为一，主落阶可读出。 */
    @Test
    fun `正常样本覆盖率与主落阶`() {
        val outcome = host.classifyHexagram(listOf(1, 2, 3, 4, 5, 6))
        val s = stats.summarize(outcome)
        assertEquals(1.0, s.coverage, 1e-9)
        assertEquals(3, s.dominantStage)
        assertTrue(stats.isCountConsistent(s))
    }

    /** 空态统计：覆盖率归零，主落阶为空，不抛异常。 */
    @Test
    fun `空态统计归零`() {
        val s = stats.summarize(host.classifyHexagram(emptyList()))
        assertEquals(0.0, s.coverage, 1e-9)
        assertNull(s.dominantStage)
        assertFalse(stats.isConcentrated(s))
    }

    /** 集中性：五位同落一阶判为集中。 */
    @Test
    fun `同位集中判集中`() {
        val outcome = host.classifyHexagram(listOf(4, 4, 4, 4, 4, 6))
        val s = stats.summarize(outcome)
        assertTrue(stats.isConcentrated(s))
    }

    // 对账 · 越界条数与单阶命中：坏位单独计数，缺阶回零。
    @Test
    fun `invalid count and count of stage`() {
        val outcome = host.classifyHexagram(listOf(1, 9, 3))
        assertEquals(1, host.invalidPlacementCount(outcome))
        assertEquals(1, host.countOfStage(outcome, 2))
        assertEquals(0, host.countOfStage(outcome, 4))
    }

    // 对账 · 贴边界条数：整卦六位均贴本阶边界；越界位阶名回未知阶。
    @Test
    fun `boundary placement count and unknown title`() {
        val outcome = host.classifyHexagram(host.standardPositions())
        assertEquals(6, host.boundaryPlacementCount(outcome))
        assertEquals("未知阶", host.stageTitleOf(7))
    }
}

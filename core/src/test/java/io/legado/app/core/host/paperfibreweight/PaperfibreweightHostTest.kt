package io.legado.app.core.host.paperfibreweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸样双权重排序测试：覆盖两套权重切换、TopK 截断、贡献分解、非法样剔除、空榜与幂等。
 * 分数按 0 到 100 归一化后乘权重，口径与模型层常量一致。
 */
class PaperfibreweightHostTest {

    private val host = PaperfibreweightHost()
    private val stats = PaperfibreweightStats()

    private val samples = listOf(
        PaperfibreSample("A", 80.0, 20.0),
        PaperfibreSample("B", 20.0, 80.0),
        PaperfibreSample("C", 50.0, 50.0)
    )

    /** 均衡方案：三条有效样全部入榜。 */
    @Test
    fun `balanced rank keeps all valid samples`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 3)
        assertEquals(PaperfibreCode.OK, result.errorCode)
        assertEquals(3, result.entries.size)
    }

    /** TopK 截断：K 为 2 时榜单只留前两名。 */
    @Test
    fun `topK truncates to requested size`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
    }

    /** 均衡方案 A 样分数：0.5 乘 0.8 加 0.5 乘 0.2 得 0.5。 */
    @Test
    fun `balanced score matches formula`() {
        val entry = host.rank(samples, WeightScheme.BALANCED, 3).entries.first { it.sampleId == "A" }
        assertEquals(0.5, entry.score, 1e-9)
    }

    /** 重墨方案切换权重：吸墨高的 A 居首，吸墨低的 B 居末。 */
    @Test
    fun `ink first scheme promotes ink heavy sample`() {
        val result = host.rank(samples, WeightScheme.INK_FIRST, 3)
        assertEquals("A", result.entries.first().sampleId)
        assertEquals("B", result.entries.last().sampleId)
    }

    /** 贡献分解：墨量分量加纤维分量等于总分。 */
    @Test
    fun `parts recompose to score`() {
        val entry = host.rank(samples, WeightScheme.BALANCED, 3).entries.first()
        assertTrue(stats.partsMatchScore(entry))
    }

    /** 墨量占比落在 0 到 1 之间；总分为零的边界已在 Host 记 0。 */
    @Test
    fun `ink share stays within zero one`() {
        val result = host.rank(samples, WeightScheme.INK_FIRST, 3)
        assertTrue(result.entries.all { it.inkShare in 0.0..1.0 })
    }

    /** 空样列表：返错误码与空榜，不抛异常。 */
    @Test
    fun `empty sample list returns empty error result`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(PaperfibreCode.ERR_RANGE, result.errorCode)
        assertTrue(result.entries.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    /** NaN 指标样：剔除出榜，只留有效样。 */
    @Test
    fun `nonfinite sample is excluded`() {
        val mixed = listOf(
            PaperfibreSample("A", 80.0, 20.0),
            PaperfibreSample("D", Double.NaN, 20.0)
        )
        val result = host.rank(mixed, WeightScheme.BALANCED, 3)
        assertEquals(1, result.entries.size)
        assertEquals("A", result.entries.first().sampleId)
    }

    /** 负指标样：剔除出榜，不参与排序。 */
    @Test
    fun `negative sample is excluded`() {
        val mixed = listOf(
            PaperfibreSample("A", 80.0, 20.0),
            PaperfibreSample("E", 80.0, -5.0)
        )
        val result = host.rank(mixed, WeightScheme.BALANCED, 3)
        assertEquals(1, result.entries.size)
    }

    /** K 大于样数：返全榜，不截断不越界。 */
    @Test
    fun `k larger than size keeps all entries`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 10)
        assertEquals(3, result.topK.size)
    }

    /** K 为 0：TopK 为空，全量榜单仍在。 */
    @Test
    fun `zero k yields empty topK`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
        assertEquals(3, result.entries.size)
    }

    /** 幂等：同一组样同方案排序两次结果相等。 */
    @Test
    fun `rank is idempotent`() {
        val first = host.rank(samples, WeightScheme.INK_FIRST, 3)
        val second = host.rank(samples, WeightScheme.INK_FIRST, 3)
        assertEquals(first, second)
    }

    /** 批量统计：均衡方案三条均分均为 0.5。 */
    @Test
    fun `stats average score matches`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 3)
        val report = stats.summarize(result)
        assertEquals(0.5, report.avgScore, 1e-9)
        assertEquals(3, report.sampleCount)
    }

    /** 头名取榜首编号：重墨方案头名为 A。 */
    @Test
    fun `stats top sample matches first entry`() {
        val result = host.rank(samples, WeightScheme.INK_FIRST, 3)
        assertEquals("A", stats.topSample(result))
    }

    /** 分量总量核对：墨量与纤维分量累加后占比自洽。 */
    @Test
    fun `overall ink share is consistent`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 3)
        val report = stats.summarize(result)
        assertTrue(report.overallInkShare in 0.0..1.0)
    }

    /** 方案切换改变名次：均衡方案并列按编号序，重墨方案 A 先于 C 先于 B。 */
    @Test
    fun `scheme switch changes order`() {
        val balanced = host.rank(samples, WeightScheme.BALANCED, 3).entries.map { it.sampleId }
        val inkFirst = host.rank(samples, WeightScheme.INK_FIRST, 3).entries.map { it.sampleId }
        assertEquals(listOf("A", "B", "C"), balanced)
        assertEquals(listOf("A", "C", "B"), inkFirst)
    }

    /** 校验分态与归一器直调：错误码、夹界折比、分量与占比互补。 */
    @Test
    fun `validate codes and normalizers direct`() {
        assertEquals(PaperfibreCode.OK, host.validate(PaperfibreSample("A", 80.0, 20.0)))
        assertEquals(PaperfibreCode.ERR_EMPTY_ID, host.validate(PaperfibreSample("  ", 80.0, 20.0)))
        assertEquals(PaperfibreCode.ERR_NONFINITE, host.validate(PaperfibreSample("D", Double.NaN, 20.0)))
        assertEquals(PaperfibreCode.ERR_RANGE, host.validate(PaperfibreSample("E", 80.0, -5.0)))

        assertEquals(1.0, host.normalize(120.0), 1e-9)
        assertEquals(0.0, host.normalize(-5.0), 1e-9)
        assertEquals(0.5, host.normalize(50.0), 1e-9)

        val parts = host.normalizedParts(PaperfibreSample("A", 80.0, 20.0))
        assertEquals(0.8, parts.first, 1e-9)
        assertEquals(0.2, parts.second, 1e-9)

        val decomp = host.decompose(PaperfibreSample("A", 80.0, 20.0), WeightScheme.BALANCED)
        assertEquals(0.4, decomp.first, 1e-9)
        assertEquals(0.1, decomp.second, 1e-9)
        assertEquals(0.5, host.scoreOf(PaperfibreSample("A", 80.0, 20.0), WeightScheme.BALANCED), 1e-9)
        assertEquals(0.0, host.inkShareOf(0.0, 0.0), 1e-9)
        assertEquals(0.8, host.inkShareOf(0.4, 0.1), 1e-9)

        val entry = host.rank(samples, WeightScheme.BALANCED, 3).entries.first { it.sampleId == "A" }
        assertEquals(0.2, entry.fibreShare, 1e-9)
    }

    /** 辅助函数：合格过滤、有效计数、方案反查与人读短句口径一致。 */
    @Test
    fun `helpers schemes filter and describe`() {
        val result = host.rank(samples, WeightScheme.BALANCED, 3)
        assertEquals(3, host.filterPassing(result.entries).size)
        assertEquals(3, host.validSampleCount(samples))
        assertEquals(2, host.schemeCount())
        assertEquals(2, host.schemes().size)
        assertEquals(WeightScheme.INK_FIRST, host.schemeByLabel("重墨"))
        assertEquals(WeightScheme.BALANCED, host.schemeByLabel("未知方案"))
        assertTrue(host.describe(result.entries.first()).contains("#1 A"))
    }
}

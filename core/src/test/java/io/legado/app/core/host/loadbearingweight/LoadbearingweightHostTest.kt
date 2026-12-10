package io.legado.app.core.host.loadbearingweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：排序顺序、贡献分解、TopK 截断、两套方案切换、非法入参、
 * 幂等、空态、统计分流。归一化在批次内进行，断言按批次内复算区间核验。
 */
class LoadbearingweightHostTest {

    private val host = LoadbearingweightHost()

    // 基准三样本：A 重承重费篾，B 轻承重省篾，C 居中
    private fun baseline(): List<WeightItem> = listOf(
        WeightItem("A", 0.9, 8.0),
        WeightItem("B", 0.6, 4.0),
        WeightItem("C", 0.75, 6.0)
    )

    // 均衡方案：复算综合分，顺序应为 B、C、A
    @Test
    fun `均衡方案按综合分降序`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        assertEquals(listOf("B", "C", "A"), result.topK.map { it.id })
    }

    // 省篾优先方案可切换：排序结果非空，方案标识落回显
    @Test
    fun `省篾优先方案可切换`() {
        val result = host.rank(baseline(), WeightScheme.STRIP_SAVING, 3)
        assertEquals(WeightScheme.STRIP_SAVING.code, result.schemeCode)
        assertEquals(3, result.topK.size)
    }

    // 贡献分解：两段占比之和恒为 1
    @Test
    fun `两段占比之和为一`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        for (entry in result.entries.filter { it.errorCode == WeightErrorCode.OK }) {
            val sum = entry.loadShare + entry.stripShare
            assertTrue(Math.abs(sum - 1.0) < 1.0e-9)
        }
    }

    // 承重段占比：等于承重段贡献除以综合分（非零分条目）
    @Test
    fun `承重段占比可复算`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        val entry = result.entries.first { it.id == "C" }
        val expect = WeightScheme.BALANCED.weightLoad * entry.loadScore / entry.score
        assertTrue(Math.abs(entry.loadShare - expect) < 1.0e-9)
    }

    // TopK 条数：K 小于有效条数时取 K
    @Test
    fun `TopK 取前 K 条`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
        assertEquals("B", result.topK.first().id)
    }

    // TopK 首名即全量最高分
    @Test
    fun `首名得分最高`() {
        val result = host.rank(baseline(), WeightScheme.STRIP_SAVING, 3)
        val top = result.topK.first()
        val max = result.entries.filter { it.errorCode == WeightErrorCode.OK }
            .maxByOrNull { it.score }
        assertEquals(max?.id, top.id)
    }

    // NaN 承重比：判非有限值，不进有效集
    @Test
    fun `NaN 承重比判非法`() {
        val items = listOf(WeightItem("X", Double.NaN, 5.0), WeightItem("Y", 0.6, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        val bad = result.entries.first { it.id == "X" }
        assertEquals(WeightErrorCode.ERR_NAN, bad.errorCode)
        assertEquals(-1, bad.rank)
    }

    // 负耗篾：判非法耗篾
    @Test
    fun `负耗篾判非法`() {
        val items = listOf(WeightItem("X", 0.6, -1.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.ERR_NEG_CONSUMPTION, result.entries.first().errorCode)
    }

    // 空标识：判非法空 id
    @Test
    fun `空标识判非法`() {
        val items = listOf(WeightItem("  ", 0.6, 5.0))
        val result = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.ERR_EMPTY_ID, result.entries.first().errorCode)
    }

    // 全同耗篾：归一化区间为 0，耗篾段得分一律满分，不除零
    @Test
    fun `同耗篾退化为满分`() {
        val items = listOf(WeightItem("A", 0.4, 6.0), WeightItem("B", 0.8, 6.0))
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        for (entry in result.entries) {
            assertEquals(1.0, entry.stripScore, 1.0e-9)
        }
    }

    // 幂等：同条目同方案两次排序等值
    @Test
    fun `两次排序结果等值`() {
        val (first, second) = host.rankTwice(baseline(), WeightScheme.BALANCED, 3)
        assertEquals(first, second)
    }

    // 空批次统计：零值对象，方案码保留
    @Test
    fun `空批次统计为零值`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        val stats = host.summarize(result)
        assertEquals(0, stats.totalCount)
        assertEquals("", stats.topId)
        assertEquals(WeightScheme.BALANCED.code, stats.schemeCode)
    }

    // 单条目：名次落 1，综合分可复算
    @Test
    fun `单条目排名为一`() {
        val result = host.rank(listOf(WeightItem("S", 0.8, 3.0)), WeightScheme.BALANCED, 1)
        val entry = result.topK.first()
        assertEquals(1, entry.rank)
        assertEquals(1.0, entry.stripScore, 1.0e-9)
    }

    // 两套方案权重不同：同一条目在两方案下综合分不同（承重 / 耗篾双段有差异时）
    @Test
    fun `两方案得分有差异`() {
        val items = listOf(WeightItem("A", 0.9, 8.0), WeightItem("B", 0.6, 4.0))
        val balanced = host.rank(items, WeightScheme.BALANCED, 2)
        val saving = host.rank(items, WeightScheme.STRIP_SAVING, 2)
        val aBalanced = balanced.entries.first { it.id == "A" }.score
        val aSaving = saving.entries.first { it.id == "A" }.score
        assertTrue(Math.abs(aBalanced - aSaving) > 1.0e-9)
    }

    // 零分兜底：承重与耗篾双段皆零分时，贡献两段各摊一半
    @Test
    fun `零分条目贡献对半兜底`() {
        val items = listOf(
            WeightItem("ZERO", 0.0, 10.0),
            WeightItem("GOOD", 1.0, 2.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        val zero = result.entries.first { it.id == "ZERO" }
        assertEquals(0.5, zero.loadShare, 1.0e-9)
        assertEquals(0.5, zero.stripShare, 1.0e-9)
    }

    // 非法条目不进 TopK：TopK 只从有效集切
    @Test
    fun `非法条目不进 TopK`() {
        val items = listOf(
            WeightItem("BAD", Double.NaN, 5.0),
            WeightItem("OK1", 0.7, 5.0),
            WeightItem("OK2", 0.5, 7.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
        assertTrue(result.topK.none { it.id == "BAD" })
    }

    // 统计：均分、极值、首名标识与有效条数一致
    @Test
    fun `统计均分极值与首名`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        val stats = host.summarize(result)
        assertEquals(3, stats.validCount)
        assertTrue(stats.avgScore > 0.0)
        assertTrue(stats.maxScore >= stats.minScore)
        assertEquals("B", stats.topId)
    }

    // K 超有效条数自动截断；K 为 0 时空 TopK
    @Test
    fun `TopK 边界截断`() {
        val over = host.rank(baseline(), WeightScheme.BALANCED, 10)
        assertEquals(3, over.topK.size)
        val zero = host.rank(baseline(), WeightScheme.BALANCED, 0)
        assertTrue(zero.topK.isEmpty())
    }

    // 得分极差等于最高减最低
    @Test
    fun `得分极差为最高减最低`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        val stats = host.summarize(result)
        assertEquals(stats.maxScore - stats.minScore, stats.scoreSpread, 1.0e-9)
    }

    // 负承重比判非法承重
    @Test
    fun `负承重比判非法`() {
        val result = host.rank(listOf(WeightItem("X", -0.1, 5.0)), WeightScheme.BALANCED, 1)
        assertEquals(WeightErrorCode.ERR_NEG_LOAD, result.entries.first().errorCode)
    }

    // 全非法批统计有效条数归零且首名留空
    @Test
    fun `全非法批统计首名留空`() {
        val result = host.rank(
            listOf(WeightItem("X", Double.NaN, 5.0), WeightItem("Y", 0.6, -1.0)),
            WeightScheme.BALANCED, 1
        )
        val stats = host.summarize(result)
        assertEquals(0, stats.validCount)
        assertEquals("", stats.topId)
        assertEquals(2, stats.invalidCount)
    }

    // 健康度严重度按承重与耗篾分档
    @Test
    fun `健康度严重度分档判定`() {
        assertEquals(0, WeightDiagnostics.severityOf(WeightItem("OK", 0.6, 4.0)))
        assertEquals(1, WeightDiagnostics.severityOf(WeightItem("WEAK", 0.3, 4.0)))
        assertEquals(2, WeightDiagnostics.severityOf(WeightItem("HEAVY", 0.6, 9.0)))
        assertEquals(-1, WeightDiagnostics.severityOf(WeightItem("BAD", Double.NaN, 4.0)))
    }

    // 严重度标签与码值对应
    @Test
    fun `严重度标签映射对应`() {
        assertEquals("健康", WeightDiagnostics.labelOfSeverity(0))
        assertEquals("承重偏弱", WeightDiagnostics.labelOfSeverity(1))
        assertEquals("非法", WeightDiagnostics.labelOfSeverity(-1))
    }

    // 方案说明文案非空
    @Test
    fun `方案说明文案非空`() {
        assertTrue(WeightDiagnostics.describeScheme(WeightScheme.BALANCED).isNotBlank())
        assertTrue(WeightDiagnostics.describeScheme(WeightScheme.STRIP_SAVING).isNotBlank())
    }

    // 严重度阈值边界：承重 0.4 与耗篾 8.0 均不越档；用料偏高标签映射
    @Test
    fun `severity thresholds at boundary`() {
        assertEquals(0, WeightDiagnostics.severityOf(WeightItem("EDGE", 0.4, 8.0)))
        assertEquals("用料偏高", WeightDiagnostics.labelOfSeverity(2))
    }

    // 首名条目承重比与耗篾回显一致
    @Test
    fun `top entry raw values echoed`() {
        val result = host.rank(baseline(), WeightScheme.BALANCED, 3)
        val stats = host.summarize(result)
        assertEquals(0.6, stats.topLoadRatio, 1.0e-9)
        assertEquals(4.0, stats.topConsumption, 1.0e-9)
    }

    // 两套方案承重权重与耗篾权重之和恒为 1
    @Test
    fun `scheme weights sum to one`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightLoad + WeightScheme.BALANCED.weightStrip, 1.0e-12)
        assertEquals(1.0, WeightScheme.STRIP_SAVING.weightLoad + WeightScheme.STRIP_SAVING.weightStrip, 1.0e-12)
    }
}

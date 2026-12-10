package io.legado.app.core.host.scissorpathweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * scissorpathweight 测试：覆盖双权重排序、TopK 收敛、贡献分解、两套方案切换、
 * tiebreak、空态、NaN 兜底与幂等；占比与总分口径逐条核对。
 */
class ScissorPathWeightHostTest {

    private val host = ScissorPathWeightHost()
    private val stats = ScissorPathWeightStats()

    // 样例条目：A 高密度中耗用，B 中密度低耗用，C 高密度高耗用。
    private fun sampleItems(): List<WeightItem> = listOf(
        WeightItem("A", 0.9, 100.0),
        WeightItem("B", 0.6, 50.0),
        WeightItem("C", 0.8, 200.0)
    )

    @Test
    fun `均衡方案按总分降序排定`() {
        // 均衡口径下 A 总分最高，B 次之，C 最低。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertEquals(listOf("A", "B", "C"), board.ranked.map { it.id })
        assertEquals(3, board.total)
    }

    @Test
    fun `TopK 切片条数等于给定K`() {
        // K=2：TopK 两条，名次前二与全量前缀一致。
        val board = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, board.topK.size)
        assertEquals("A", board.topK[0].id)
    }

    @Test
    fun `K超条目数收敛为全量`() {
        // K=99 大于 3 条：TopK 取全量，不抛越界异常。
        val board = host.rank(sampleItems(), WeightScheme.BALANCED, 99)
        assertEquals(3, board.topK.size)
    }

    @Test
    fun `负K与零K返空切片`() {
        // K≤0 视为不要 TopK；全量排序仍保留。
        val neg = host.rank(sampleItems(), WeightScheme.BALANCED, -2)
        val zero = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertTrue(neg.topK.isEmpty())
        assertTrue(zero.topK.isEmpty())
        assertEquals(3, neg.ranked.size)
    }

    @Test
    fun `贡献分解两段占比之和为一`() {
        // 每条两条占比互补：densityShare + paperShare = 1（总分非零）。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        board.ranked.forEach { entry ->
            assertEquals(1.0, entry.contribution.densityShare + entry.contribution.paperShare, 1e-9)
        }
    }

    @Test
    fun `A条目花样段与纸张段贡献可核对`() {
        // A：密度贡献 0.5×0.9=0.45，纸张贡献 0.5×0.5=0.25，总分 0.7。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        val a = board.ranked.first { it.id == "A" }
        assertEquals(0.45, a.contribution.densityContrib, 1e-9)
        assertEquals(0.25, a.contribution.paperContrib, 1e-9)
        assertEquals(0.7, a.score, 1e-9)
    }

    @Test
    fun `密度优先方案提高密度段权重`() {
        // 密度优先：权重 0.7/0.3，方案权重出口可核对。
        val (wD, wP) = host.schemeWeights(WeightScheme.DENSITY_FIRST)
        assertEquals(0.7, wD, 1e-9)
        assertEquals(0.3, wP, 1e-9)
        val board = host.rankAll(sampleItems(), WeightScheme.DENSITY_FIRST)
        assertNotNull(board)
    }

    @Test
    fun `两套方案可切换榜首口径留档`() {
        // 同一批条目分别走两方案：看板 scheme 字段各自对应，不串口径。
        val balanced = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        val densityFirst = host.rankAll(sampleItems(), WeightScheme.DENSITY_FIRST)
        assertEquals("均衡", balanced.scheme.zh)
        assertEquals("密度优先", densityFirst.scheme.zh)
    }

    @Test
    fun `同分先按密度降序再按id升序`() {
        // 两条总分可拉平：x 与 y 密度相同、耗用相同，id 升序兜底。
        val items = listOf(WeightItem("y", 0.5, 100.0), WeightItem("x", 0.5, 100.0))
        val board = host.rankAll(items, WeightScheme.BALANCED)
        assertEquals(listOf("x", "y"), board.ranked.map { it.id })
    }

    @Test
    fun `空批次看板全零不除零`() {
        // 空态：全量与 TopK 均空，汇总各项返零或空串。
        val board = host.rankAll(emptyList(), WeightScheme.BALANCED)
        assertEquals(0, board.total)
        assertTrue(board.ranked.isEmpty())
        val summary = stats.summarize(board)
        assertEquals(0, summary.total)
        assertEquals("", summary.topId)
        assertEquals(0.0, summary.avgScore, 1e-9)
    }

    @Test
    fun `NaN密度回退零密度不抛异常`() {
        // 密度 NaN 按零密度处理；条目仍参与排序且结果对象非 null。
        val items = listOf(WeightItem("z", Double.NaN, 100.0))
        val board = host.rankAll(items, WeightScheme.BALANCED)
        assertNotNull(board)
        assertEquals(0.0, board.ranked.first().score, 1e-9)
    }

    // 密度 +Inf 不命中 NaN 分支，也不得被钳成满格密度；密度段按零密度兜底。
    @Test
    fun `Inf密度回退零密度不拿满格`() {
        val items = listOf(WeightItem("z", Double.POSITIVE_INFINITY, 100.0))
        val board = host.rankAll(items, WeightScheme.BALANCED)
        assertEquals(0.0, board.ranked.first().contribution.densityContrib, 1e-9)
    }

    @Test
    fun `NaN耗用按最省处理不抛异常`() {
        // 耗用 NaN 视为零耗用，利用分取最高；不产生异常与 null。
        val items = listOf(WeightItem("q", 0.5, Double.NaN))
        val board = host.rankAll(items, WeightScheme.BALANCED)
        assertEquals(1.0, board.ranked.first().contribution.paperContrib / 0.5, 1e-9)
    }

    @Test
    fun `同批次连排两次幂等一致`() {
        // 幂等：无缓存无随机，两次排序 id 序列与总分一致。
        val (first, second) = host.rankTwice(sampleItems(), WeightScheme.BALANCED)
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
        assertEquals(first.ranked.map { it.score }, second.ranked.map { it.score })
    }

    @Test
    fun `汇总均分榜首与段占比可核对`() {
        // 三条样例：榜首 A，平均总分与平均占比落在确定区间。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        val summary = stats.summarize(board)
        assertEquals("A", summary.topId)
        assertTrue(summary.avgScore in 0.0..1.0)
        assertEquals(1.0, summary.avgDensityShare + summary.avgPaperShare, 1e-9)
    }

    @Test
    fun `榜首总分与TopK均分可统计`() {
        // 榜首总分即 Top1 分值；TopK 均分不超过榜首总分。
        val board = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(stats.topScore(board), board.ranked.first().score, 1e-9)
        assertTrue(stats.topKAverage(board) <= stats.topScore(board))
    }

    @Test
    fun `两方案名次一致性按同位次计数`() {
        // 两方案对同批条目排序：一致位置数在 0 到总数之间。
        val balanced = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        val densityFirst = host.rankAll(sampleItems(), WeightScheme.DENSITY_FIRST)
        val agree = stats.rankAgreement(balanced, densityFirst)
        assertTrue(agree in 0..3)
    }

    @Test
    fun `贡献分解与总分偏差为零`() {
        // 每条两段贡献之和必须等于总分；偏差最大值应为零。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertEquals(0.0, stats.contributionDeviation(board), 1e-9)
    }

    @Test
    fun `最大耗用为零时纸张利用分给中性`() {
        // 批次全零耗用：纸张利用分 0.5，不除零；密度段照常计分。
        val items = listOf(WeightItem("m", 0.8, 0.0), WeightItem("n", 0.4, 0.0))
        val board = host.rankAll(items, WeightScheme.BALANCED)
        assertEquals("m", board.ranked.first().id)
    }

    @Test
    fun `双方案对照两张看板各自独立`() {
        // 对照出口返均衡与密度优先两张看板，方案名不串。
        val (balanced, densityFirst) = host.compareSchemes(sampleItems())
        assertEquals("均衡", balanced.scheme.zh)
        assertEquals("密度优先", densityFirst.scheme.zh)
    }

    @Test
    fun `名次id序列与条目注记可生成`() {
        // rankIds 与全量排序一致；entryText 含 id 与两段占比文字。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertEquals(listOf("A", "B", "C"), host.rankIds(board))
        val text = host.entryText(board.ranked.first())
        assertTrue(text.contains("A"))
    }

    @Test
    fun `方案清单两套名称齐全`() {
        // 方案出口固定两套；顺序与枚举定义一致。
        assertEquals(listOf("均衡", "密度优先"), host.availableSchemes())
    }

    @Test
    fun `最高最低分与指定名次出口正确`() {
        // 榜首最高分、榜尾最低分；atRank 越界返 null，命中返对应条目。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertEquals(board.ranked.first().score, host.maxScore(board), 1e-9)
        assertEquals(board.ranked.last().score, host.minScore(board), 1e-9)
        assertEquals("B", host.atRank(board, 2)?.id)
        assertEquals(null, host.atRank(board, 9))
    }

    @Test
    fun `倾向判断跨度与达线条目可统计`() {
        // 样例批次：跨度非负，达线条目数在 0 到总数之间。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertTrue(stats.scoreSpread(board) >= 0.0)
        assertTrue(stats.countAboveThreshold(board, 0.5) in 0..3)
        // 依主件 KDoc：后半批为总分低于中位数位置的条目，3 条样本折半向下取整为 1。
        assertEquals(1, stats.lowerHalfCount(board))
    }

    @Test
    fun `平均密度与平均耗用可统计`() {
        // 均值落在原始量纲区间；空看板返零。
        val board = host.rankAll(sampleItems(), WeightScheme.BALANCED)
        assertTrue(stats.averageDensity(board) in 0.0..1.0)
        assertTrue(stats.averagePaperUse(board) > 0.0)
        val empty = host.rankAll(emptyList(), WeightScheme.BALANCED)
        assertEquals(0.0, stats.averageDensity(empty), 1e-9)
    }
}

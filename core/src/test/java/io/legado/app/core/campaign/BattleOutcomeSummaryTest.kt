package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战果统计与史实偏差标注契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：标准胜 / 败局与基准吻合 → Summarized 空偏差；伤亡超界按倍率分级；城池反复易手
 * 出拉锯偏差；缺基准 / 缺回合 → Partial；胜败颠倒 → Contradicted；空回合、负伤亡、区间倒挂、
 * 单位不一致 → InsufficientData，不按默认吻合兜底。
 */
class BattleOutcomeSummaryTest {

    private fun side(
        sideId: String = "red",
        sideName: String = "红方",
        before: Double = 100.0,
        after: Double = 80.0,
        supply: Double = 30.0,
        unit: String = "人",
    ) = BattleOutcomeSummaryContract.SideTurnSnapshot(
        sideId = sideId,
        sideName = sideName,
        strengthBefore = before,
        strengthAfter = after,
        supplyBefore = supply,
        supplyAfter = supply,
        unit = unit,
    )

    private fun event(
        turn: Int,
        sides: List<BattleOutcomeSummaryContract.SideTurnSnapshot>,
        cityChanges: List<BattleOutcomeSummaryContract.CityChange> = emptyList(),
        objectiveAchieved: Boolean? = false,
    ) = BattleOutcomeSummaryContract.TurnEvent(
        turn = turn,
        sides = sides,
        cityChanges = cityChanges,
        objectiveAchieved = objectiveAchieved,
    )

    private fun twoSides(
        redAfter: Double = 80.0,
        blueAfter: Double = 40.0,
        redBefore: Double = 100.0,
        blueBefore: Double = 90.0,
        redSupply: Double = 30.0,
        blueSupply: Double = 20.0,
        unit: String = "人",
    ) = listOf(
        side("red", "红方", redBefore, redAfter, redSupply, unit),
        side("blue", "蓝方", blueBefore, blueAfter, blueSupply, unit),
    )

    private fun baseline(
        winner: String? = "red",
        loser: String? = "blue",
        intervals: List<BattleOutcomeSummaryContract.CasualtyBaseline> = listOf(
            BattleOutcomeSummaryContract.CasualtyBaseline("red", 10.0, 30.0),
            BattleOutcomeSummaryContract.CasualtyBaseline("blue", 30.0, 70.0),
        ),
        holdings: Map<String, String?> = emptyMap(),
        expectedObjective: Boolean? = null,
        unit: String = "人",
    ) = BattleOutcomeSummaryContract.HistoricalBaseline(
        expectedWinnerSideId = winner,
        expectedLoserSideId = loser,
        casualtyIntervals = intervals,
        expectedCityHoldings = holdings,
        expectedObjectiveAchieved = expectedObjective,
        unit = unit,
    )

    private fun summarized(
        result: BattleOutcomeSummaryContract.BattleOutcomeResult,
    ) = result as BattleOutcomeSummaryContract.BattleOutcomeResult.Summarized

    private fun partial(
        result: BattleOutcomeSummaryContract.BattleOutcomeResult,
    ) = result as BattleOutcomeSummaryContract.BattleOutcomeResult.Partial

    private fun contradicted(
        result: BattleOutcomeSummaryContract.BattleOutcomeResult,
    ) = result as BattleOutcomeSummaryContract.BattleOutcomeResult.Contradicted

    private fun insufficient(
        result: BattleOutcomeSummaryContract.BattleOutcomeResult,
    ) = result as BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData

    // ── 主路径 ────────────────────────────────────────────────

    @Test
    fun `standard victory matches baseline with empty deviations`() {
        // 标准胜局：红方末态兵力高于蓝方，双方损耗均落史实区间 → Summarized，无偏差条目。
        val result = BattleOutcomeSummaryContract.Contract.summarize(
            listOf(event(1, twoSides())),
            baseline(),
        )
        assertTrue("回合与基准齐备应汇总完成", result is BattleOutcomeSummaryContract.BattleOutcomeResult.Summarized)
        val summary = summarized(result).summary
        assertEquals("推演胜方应为红方", "red", summary.winnerSideId)
        assertTrue("落区间内不应出偏差条目", summarized(result).deviations.isEmpty())
    }

    @Test
    fun `standard defeat records blue as loser and accumulates losses`() {
        // 标准败局：两回合蓝方兵力持续走低，累计损耗 60 落 30..70 区间，败方记为蓝方。
        // 兵力按连续链记账：回合 2 的 before 承接回合 1 末态（红 80 / 蓝 60）。
        val events = listOf(
            event(1, twoSides(redAfter = 80.0, blueAfter = 60.0)),
            event(2, twoSides(redAfter = 75.0, blueAfter = 30.0, redBefore = 80.0, blueBefore = 60.0)),
        )
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        val summary = summarized(result).summary
        assertEquals("推演败方应为蓝方", "blue", summary.loserSideId)
        assertEquals("蓝方累计损耗 = 90 - 30", 60.0, summary.sideLosses["blue"]!!, 1e-9)
    }

    @Test
    fun `casualty far over interval lands severe over deviation`() {
        // 伤亡超区间：红方损耗 80，区间 10..30，倍率 2.67 > 1.25 → SEVERE / CASUALTY_OVER。
        val events = listOf(
            event(1, listOf(side("red", before = 100.0, after = 20.0), side("blue", after = 10.0))),
        )
        val result = BattleOutcomeSummaryContract.Contract.summarize(
            events,
            baseline(intervals = listOf(BattleOutcomeSummaryContract.CasualtyBaseline("red", 10.0, 30.0))),
        )
        val deviation = summarized(result).deviations.first { it.targetId == "red" }
        assertEquals("大幅超界应为 SEVERE", BattleOutcomeSummaryContract.DeviationLevel.SEVERE, deviation.level)
        assertEquals("类别应为伤亡超界", BattleOutcomeSummaryContract.DeviationCategory.CASUALTY_OVER, deviation.category)
    }

    @Test
    fun `city changing hands twice records repeated trade deviation`() {
        // 城池易手两次：泸州先蓝归红、再红归蓝，计入反复易手表并出拉锯偏差条目。
        val first = BattleOutcomeSummaryContract.CityChange("cheng", "泸州", "blue", "red", 1)
        val second = BattleOutcomeSummaryContract.CityChange("cheng", "泸州", "red", "blue", 2)
        val events = listOf(
            event(1, twoSides(), listOf(first)),
            event(2, twoSides(), listOf(second)),
        )
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        val summary = summarized(result).summary
        assertTrue("反复易手表应含泸州", summary.repeatedTradeCityIds.contains("cheng"))
        assertTrue(
            "应出反复易手偏差条目",
            summarized(result).deviations.any {
                it.category == BattleOutcomeSummaryContract.DeviationCategory.CITY_REPEAT_TRADE && it.targetId == "cheng"
            },
        )
    }

    @Test
    fun `supply exhausted recorded as zero remaining`() {
        // 补给耗尽：蓝方末回合补给余量为 0，汇总按 0 记账，不折成默认储备。
        val events = listOf(event(1, twoSides(blueSupply = 0.0)))
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        assertEquals("蓝方末回合补给余量应为 0", 0.0, summarized(result).summary.sideSupplyLeft["blue"]!!, 1e-9)
    }

    @Test
    fun `missing baseline yields partial summary without comparison`() {
        // 缺基准部分汇总：基准为 null，战果照算，缺失项列明「史实基准」，不做偏差比对。
        val result = BattleOutcomeSummaryContract.Contract.summarize(
            listOf(event(1, twoSides())),
            null,
        )
        assertTrue("缺基准应落部分汇总", result is BattleOutcomeSummaryContract.BattleOutcomeResult.Partial)
        val partial = partial(result)
        assertTrue("缺失项应注明史实基准", partial.missing.any { it.contains("史实基准") })
        assertEquals("已汇总回合数应为 1", 1, partial.summary.turnCount)
    }

    @Test
    fun `victory reversal against history is hard contradiction`() {
        // 胜败颠倒：推演胜方红方，基准胜方蓝方 / 败方红方 → Contradicted，不进偏差分级。
        val result = BattleOutcomeSummaryContract.Contract.summarize(
            listOf(event(1, twoSides())),
            baseline(winner = "blue", loser = "red"),
        )
        assertTrue("胜败颠倒应落硬冲突", result is BattleOutcomeSummaryContract.BattleOutcomeResult.Contradicted)
        assertTrue(
            "冲突理由应写明胜败颠倒",
            contradicted(result).reasons.any { it.contains("胜败颠倒") },
        )
    }

    @Test
    fun `missing middle turn yields partial with gap listed`() {
        // 缺回合：仅存回合 1 与 3，回合 2 断档 → Partial，缺失项逐项列明。
        val events = listOf(event(1, twoSides()), event(3, twoSides()))
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        assertTrue("缺回合应落部分汇总", result is BattleOutcomeSummaryContract.BattleOutcomeResult.Partial)
        assertTrue(
            "缺失项应含回合 2",
            partial(result).missing.any { it == "回合 2 记录缺失" },
        )
    }

    @Test
    fun `city holding mismatch against baseline lands severe`() {
        // 城池归属偏差：泸州终局归红，基准应为蓝 → SEVERE / CITY_HOLDING。
        val change = BattleOutcomeSummaryContract.CityChange("cheng", "泸州", "blue", "red", 1)
        val events = listOf(event(1, twoSides(), listOf(change)))
        val result = BattleOutcomeSummaryContract.Contract.summarize(
            events,
            baseline(holdings = mapOf("cheng" to "blue")),
        )
        val deviation = summarized(result).deviations.first { it.targetId == "cheng" }
        assertEquals("归属相反应为 SEVERE", BattleOutcomeSummaryContract.DeviationLevel.SEVERE, deviation.level)
        assertEquals("类别应为城池归属", BattleOutcomeSummaryContract.DeviationCategory.CITY_HOLDING, deviation.category)
    }

    // ── 边界闸门 ───────────────────────────────────────────────

    @Test
    fun `empty event list rejected as insufficient data`() {
        // 空回合：事件表为空，显式落数据不足，不按「战事平稳」兜底。
        val result = BattleOutcomeSummaryContract.Contract.summarize(emptyList(), null)
        assertTrue("空回合应落数据不足", result is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData)
        assertTrue("数据不足理由不应为空", insufficient(result).reason.isNotBlank())
    }

    @Test
    fun `negative casualty rejected as data anomaly`() {
        // 负伤亡拒绝：红方 after > before，损耗为负，拒绝入账。
        val events = listOf(
            event(1, listOf(side("red", before = 80.0, after = 90.0), side("blue", after = 40.0))),
        )
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, null)
        assertTrue("负伤亡应落数据不足", result is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData)
    }

    @Test
    fun `inverted casualty interval rejected as data anomaly`() {
        // 区间倒挂：下界 60 > 上界 30，显式拒绝，不按窄端夹取兜底。
        val events = listOf(event(1, twoSides()))
        val badBaseline = baseline(
            intervals = listOf(BattleOutcomeSummaryContract.CasualtyBaseline("red", 60.0, 30.0)),
        )
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, badBaseline)
        assertTrue("区间倒挂应落数据不足", result is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData)
    }

    @Test
    fun `unit mismatch between replay and baseline rejected`() {
        // 单位不一致：推演记「人」、基准记「队」，不做换算，落数据不足。
        val events = listOf(event(1, twoSides(unit = "人")))
        val badBaseline = baseline(unit = "队")
        val result = BattleOutcomeSummaryContract.Contract.summarize(events, badBaseline)
        assertTrue("单位不一致应落数据不足", result is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData)
    }

    // ── 口径计算 ───────────────────────────────────────────────

    @Test
    fun `duration computed from first to last turn inclusive`() {
        // 持续时间计算：回合 1..4，历时 4 回合，首 / 末回合号分别为 1 / 4。
        val events = listOf(
            event(1, twoSides()),
            event(2, twoSides()),
            event(3, twoSides()),
            event(4, twoSides()),
        )
        val summary = summarized(BattleOutcomeSummaryContract.Contract.summarize(events, baseline())).summary
        assertEquals("纳入汇总回合数", 4, summary.turnCount)
        assertEquals("首个回合号", 1, summary.firstTurn)
        assertEquals("末个回合号", 4, summary.lastTurn)
        assertEquals("历时回合数 = 末 - 首 + 1", 4, summary.durationTurns)
    }

    @Test
    fun `summarize output is deterministic across repeated calls`() {
        // 确定性：同一输入两次汇总，结论与偏差表逐项相等，顺序不随遍历漂移。
        val change = BattleOutcomeSummaryContract.CityChange("cheng", "泸州", "blue", "red", 1)
        val events = listOf(event(1, twoSides(), listOf(change)), event(2, twoSides()))
        val first = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        val second = BattleOutcomeSummaryContract.Contract.summarize(events, baseline())
        assertEquals("两次汇总结论应逐字相等", first, second)
    }

    @Test
    fun `deviation level boundary exact bound moderate over and severe over`() {
        // 偏差等级边界：损耗恰等于上界吻合；超界 10% 记 MODERATE；超界 50% 记 SEVERE。
        fun events(redAfter: Double) = listOf(
            event(1, listOf(side("red", before = 100.0, after = redAfter), side("blue", after = 40.0))),
        )
        val intervals = listOf(BattleOutcomeSummaryContract.CasualtyBaseline("red", 20.0, 40.0))

        // 恰等于上界 40：区间吻合，不出红方条目。
        val exact = summarized(BattleOutcomeSummaryContract.Contract.summarize(events(60.0), baseline(intervals = intervals)))
        assertTrue("恰等于上界不应出伤亡条目", exact.deviations.none { it.targetId == "red" })

        // 超界 10%（损耗 44，倍率 1.10 ≤ 1.25）：MODERATE。
        val moderate = summarized(BattleOutcomeSummaryContract.Contract.summarize(events(56.0), baseline(intervals = intervals)))
        val moderateDeviation = moderate.deviations.first { it.targetId == "red" }
        assertEquals("小幅超界应为 MODERATE", BattleOutcomeSummaryContract.DeviationLevel.MODERATE, moderateDeviation.level)

        // 超界 50%（损耗 60，倍率 1.50 > 1.25）：SEVERE。
        val severe = summarized(BattleOutcomeSummaryContract.Contract.summarize(events(40.0), baseline(intervals = intervals)))
        val severeDeviation = severe.deviations.first { it.targetId == "red" }
        assertEquals("大幅超界应为 SEVERE", BattleOutcomeSummaryContract.DeviationLevel.SEVERE, severeDeviation.level)
    }
}

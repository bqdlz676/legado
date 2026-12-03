package io.legado.app.core.habit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DailyGoalRebalancePlanner] 目标达成率与缺口摊还纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：达成率可 > 1、小差额不追债、摊还天数与每日上限取严、
 * 休息日不计今日缺口但不清零历史、超额只在上限内结转、空值留痕不猜值、三态 sealed
 * 出口不返 null。每条用例标注「改坏哪条生产规则会让它红」。
 */
class DailyGoalRebalancePlannerTest {

    /** 夹具目标值：30 单位（分钟 / 页同构）。 */
    private val target: Int = 30

    /** 构造一条历史实绩条目；[amount] 为 null 表示当日缺记录。 */
    private fun hist(date: String, amount: Int?): DayActual = DayActual(date, amount)

    /**
     * 快捷裁决入口；历史默认给一条达标日（历史缺口 0），其余边界用例显式传参覆盖。
     */
    private fun plan(
        target: Int = this.target,
        today: Int = target,
        history: List<DayActual>? = listOf(hist("2026-12-01", target)),
        rest: Boolean = false,
        cap: Int = 100,
        days: Int = 3,
        addLimit: Int = 30,
        carryCap: Int? = null,
        threshold: Int = 1,
        unit: GoalUnit = GoalUnit.MINUTES,
    ) = DailyGoalRebalancePlanner.plan(
        unit = unit,
        target = target,
        todayRead = today,
        history = history,
        isRestDay = rest,
        dailyCap = cap,
        amortizeDays = days,
        dailyAddLimit = addLimit,
        surplusCarryCap = carryCap,
        gapThreshold = threshold,
    )

    /** 从 Planned 态取出计划；出口落到 InsufficientData / Unacceptable 时这里先红。 */
    private fun planned(outcome: GoalRebalanceOutcome): GoalPlan {
        assertTrue(outcome is GoalRebalanceOutcome.Planned)
        return (outcome as GoalRebalanceOutcome.Planned).plan
    }

    // ---------- 主路径 ----------

    @Test
    fun `当日达标出 Planned 且达成率为一`() {
        // 红点：达标被算成缺口，或达成率分母口径漂移。
        val p = planned(plan(today = 30))
        assertEquals(1.0, p.achievementRate.toDouble(), 1e-9)
        assertEquals(0, p.remainingQuota)
        assertEquals(0, p.gapToday)
        assertFalse(p.makeupTriggered)
        assertTrue(p.amortization.isEmpty())
    }

    @Test
    fun `未达标剩余配额等于目标减已读`() {
        // 红点：剩余配额取了休息日豁免值或历史缺口值。
        val p = planned(plan(today = 18))
        assertEquals(12, p.remainingQuota)
        assertEquals(12, p.gapToday)
        assertEquals(12, p.totalGap)
        assertTrue(p.makeupTriggered)
    }

    @Test
    fun `超额达成率大于一且结转在上限内`() {
        // 红点：超额达成率被压回 1，或结转未按上限裁剪。
        val p = planned(plan(today = 45, carryCap = 10))
        assertEquals(1.5, p.achievementRate.toDouble(), 1e-9)
        assertEquals(10, p.carriedSurplus)
        assertEquals(5, p.clippedSurplus)
    }

    @Test
    fun `结转上限缺省回落为一个目标量`() {
        // 红点：缺省结转上限被设成 0，合法超额被全部裁掉。
        val p = planned(plan(today = 50, carryCap = null))
        assertEquals(20, p.carriedSurplus)
        assertEquals(0, p.clippedSurplus)
    }

    @Test
    fun `分钟与页单位原样回传不换算`() {
        // 红点：单位在裁决链路被丢错或互转。
        val p = planned(plan(unit = GoalUnit.PAGES))
        assertEquals(GoalUnit.PAGES, p.unit)
    }

    // ---------- 阈值与摊还 ----------

    @Test
    fun `缺口小于阈值不触发补读`() {
        // 红点：小差额也排摊还，陷入焦虑式追债。
        val p = planned(plan(today = 25, threshold = 10))
        assertEquals(5, p.gapToday)
        assertFalse(p.makeupTriggered)
        assertTrue(p.amortization.isEmpty())
        assertEquals(0, p.unAmortizedResidual)
    }

    @Test
    fun `摊还按天数平摊每日追加量`() {
        // 红点：平摊量算错，或摊还列表长度不等于天数。
        val p = planned(plan(today = 0, days = 3, addLimit = 30))
        assertEquals(30, p.totalGap)
        assertEquals(listOf(10, 10, 10), p.amortization)
        assertEquals(0, p.unAmortizedResidual)
    }

    @Test
    fun `每日追加上限更严时按上限裁剪并留残差`() {
        // 红点：上限被摊还日均量顶穿，残差被静默抹平。
        val p = planned(plan(today = 0, days = 3, addLimit = 5))
        assertEquals(listOf(5, 5, 5), p.amortization)
        assertEquals(15, p.unAmortizedResidual)
    }

    @Test
    fun `上限小于缺口残差对账为缺口减上限乘天数`() {
        // 红点：残差口径漏算天数或漏减已摊还量。
        val p = planned(plan(target = 100, today = 0, days = 2, addLimit = 10,
            history = listOf(hist("2026-12-01", 100))))
        assertEquals(listOf(10, 10), p.amortization)
        assertEquals(80, p.unAmortizedResidual)
    }

    @Test
    fun `摊还逐日量均不超过每日追加上限`() {
        // 红点：某一日追加量越过上限，排期被单日压垮。
        val p = planned(plan(target = 1000, today = 0, days = 3, addLimit = 30,
            history = listOf(hist("2026-12-01", 1000))))
        assertTrue(p.amortization.all { it <= 30 })
    }

    @Test
    fun `摊还量与残差之和等于总缺口`() {
        // 红点：摊还分配丢缺口，合计对不上总缺口。
        val p = planned(plan(target = 1000, today = 0, days = 3, addLimit = 30,
            history = listOf(hist("2026-12-01", 1000))))
        assertEquals(p.totalGap, p.amortization.sum() + p.unAmortizedResidual)
    }

    @Test
    fun `缺口极大不溢出且残差可对账`() {
        // 红点：大缺口下整数溢出或残差为负。
        val p = planned(plan(target = 10_000, today = 0, days = 3, addLimit = 30,
            history = listOf(hist("2026-12-01", 10_000))))
        assertEquals(10_000, p.totalGap)
        assertEquals(9_910, p.unAmortizedResidual)
        assertFalse(p.unAmortizedResidual < 0)
    }

    // ---------- 休息日 ----------

    @Test
    fun `休息日不计今日缺口`() {
        // 红点：休息日今日缺口照常进摊还。
        val p = planned(plan(today = 0, rest = true))
        assertEquals(30, p.remainingQuota)
        assertEquals(0, p.gapToday)
        assertEquals(0, p.totalGap)
        assertFalse(p.makeupTriggered)
    }

    @Test
    fun `休息日不清零历史缺口`() {
        // 红点：休息日把历史缺口一并豁免清零。
        val p = planned(
            plan(
                today = 0,
                history = listOf(hist("2026-12-01", 10)),
                rest = true,
            ),
        )
        assertEquals(20, p.historicalGap)
        assertEquals(20, p.totalGap)
        assertTrue(p.makeupTriggered)
    }

    // ---------- 历史序列 ----------

    @Test
    fun `历史多日缺口累计求和`() {
        // 红点：历史缺口只取最近一日或重复计数。
        val p = planned(plan(history = listOf(hist("2026-11-30", 20), hist("2026-12-01", 10))))
        assertEquals(30, p.historicalGap)
    }

    @Test
    fun `历史全零日产生历史缺口`() {
        // 红点：全零日被当成缺记录跳过，历史缺口漏算。
        val p = planned(plan(history = listOf(hist("2026-12-01", 0))))
        assertEquals(30, p.historicalGap)
    }

    @Test
    fun `历史空值日进留痕且不计负缺口`() {
        // 红点：空值日被猜成 0 实绩，或计入负缺口。
        val p = planned(plan(history = listOf(hist("2026-12-01", null), hist("2026-12-02", 20))))
        assertEquals(listOf("2026-12-01"), p.missingHistoryDates)
        assertEquals(10, p.historicalGap)
    }

    @Test
    fun `历史空值日日期按原始顺序留痕`() {
        // 红点：留痕顺序被重排，回源对不上原始序列。
        val p = planned(plan(history = listOf(
            hist("2026-11-29", null),
            hist("2026-11-30", 20),
            hist("2026-12-01", null),
        )))
        assertEquals(listOf("2026-11-29", "2026-12-01"), p.missingHistoryDates)
    }

    @Test
    fun `历史序列为 null 出数据不足态`() {
        // 红点：缺历史被猜成零缺口正常出计划。
        val outcome = plan(history = null)
        assertTrue(outcome is GoalRebalanceOutcome.InsufficientData)
        assertTrue((outcome as GoalRebalanceOutcome.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `历史序列为空出数据不足态`() {
        val outcome = plan(history = emptyList())
        assertTrue(outcome is GoalRebalanceOutcome.InsufficientData)
    }

    @Test
    fun `历史全空值出数据不足态`() {
        val outcome = plan(history = listOf(hist("2026-12-01", null), hist("2026-12-02", null)))
        assertTrue(outcome is GoalRebalanceOutcome.InsufficientData)
    }

    // ---------- 不可受理边界 ----------

    @Test
    fun `目标为零出不可受理且不除零`() {
        // 红点：目标 0 走到达成率除法，除零崩溃或出 NaN。
        val outcome = plan(target = 0, today = 0)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `当日已读为负出不可受理`() {
        val outcome = plan(today = -5)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `历史实绩为负出不可受理`() {
        val outcome = plan(history = listOf(hist("2026-12-01", -1)))
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `单日实绩超过一万出不可受理`() {
        val outcome = plan(today = DailyGoalRebalancePlanner.MAX_DAILY_AMOUNT + 1)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `摊还天数为零出不可受理`() {
        val outcome = plan(days = 0)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `单日上限为负出不可受理`() {
        val outcome = plan(cap = -1)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `每日追加上限为负出不可受理`() {
        val outcome = plan(addLimit = -1)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    @Test
    fun `缺口阈值为负出不可受理`() {
        val outcome = plan(threshold = -1)
        assertTrue(outcome is GoalRebalanceOutcome.Unacceptable)
    }

    // ---------- 封顶 ----------

    @Test
    fun `已读达到单日上限标记封顶`() {
        // 红点：封顶态被漏判，超额部分还继续滚动。
        val atCap = planned(plan(today = 20, cap = 20))
        assertTrue(atCap.capped)
        val below = planned(plan(today = 19, cap = 20))
        assertFalse(below.capped)
    }

    @Test
    fun `上限为零表示不设封顶恒未封顶`() {
        val p = planned(plan(today = 500, cap = 0))
        assertFalse(p.capped)
    }
}

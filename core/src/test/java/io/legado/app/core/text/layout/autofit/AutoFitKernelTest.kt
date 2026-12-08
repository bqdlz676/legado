package io.legado.app.core.text.layout.autofit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号自适应阶梯内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：预算非法回落与越幅钳制、阶梯合并 / 剔除 / 空阶梯、
 * 试落四档、区段三桶、统计与输入一致、Empty 归零。每条用例标注「改坏哪条规则会让它红」。
 * 本文件不改生产件，不跑本地编译；字宽比例由调用方回灌，本层不猜。
 */
class AutoFitKernelTest {

    /** ① 预算任一参数非法，整组回落缺省并标 assumed。 */
    @Test
    fun `invalid budget falls back to defaults marked assumed`() {
        // 红点：非法值被部分采纳，或状态误标 valid，本用例红。
        val budget = AutoFitBudget.build(maxStepDown = 0, maxScaleDrop = 1.5, minScale = -0.1)
        assertEquals(BudgetStatus.ASSUMED, budget.status)
        assertEquals(AutoFitBudget.DEFAULT_MAX_STEP_DOWN, budget.maxStepDown)
        assertEquals(AutoFitBudget.DEFAULT_MAX_SCALE_DROP, budget.maxScaleDrop, 1e-9)
        assertEquals(AutoFitBudget.DEFAULT_MIN_SCALE, budget.minScale, 1e-9)

        val oneIllegal = AutoFitBudget.build(maxStepDown = -2)
        assertEquals(BudgetStatus.ASSUMED, oneIllegal.status)
    }

    /** ② 降幅上限越过 0.2，钳到 0.2 并标 clamped，其余参数保留。 */
    @Test
    fun `over cap drop is clamped to 0 2 marked clamped`() {
        // 红点：越幅仍保留原值，或整组误回落 assumed，本用例红。
        val budget = AutoFitBudget.build(maxStepDown = 2, maxScaleDrop = 0.5, minScale = 0.9)
        assertEquals(BudgetStatus.CLAMPED, budget.status)
        assertEquals(AutoFitBudget.SCALE_DROP_CAP, budget.maxScaleDrop, 1e-9)
        assertEquals(2, budget.maxStepDown)
        assertEquals(0.9, budget.minScale, 1e-9)
    }

    /** ③ 阶梯相邻档差小于 0.01，合并近邻档并标 merged。 */
    @Test
    fun `near equal rungs are merged marked merged`() {
        // 红点：近邻档未合并保留多档，或 merged 标记缺失，本用例红。
        val ladder = Ladder.build(stepDown = 3, minScale = 0.5, perRung = 0.995)
        assertTrue(ladder.merged)
        assertEquals(1, ladder.rungs.size)
    }

    /** ④ 跌破下限的档剔除标 dropped；全剔标 empty。 */
    @Test
    fun `rungs below floor are dropped and all dropped means empty`() {
        // 红点：越下限档混入阶梯，或全剔仍报非空，本用例红。
        val allDropped = Ladder.build(stepDown = 2, minScale = 0.95)
        assertEquals(2, allDropped.droppedCount)
        assertTrue(allDropped.empty)
        assertTrue(allDropped.rungs.isEmpty())

        val partial = Ladder.build(stepDown = 3, minScale = 0.90)
        assertEquals(2, partial.droppedCount)
        assertTrue(!partial.empty)
        assertEquals(1, partial.rungs.size)
    }

    /** ⑤ 首档放得下即 accepted，不再继续降档。 */
    @Test
    fun `first fitting rung is accepted without further drop`() {
        // 红点：放得下仍试下一档，或命中档下标错位，本用例红。
        val budget = AutoFitBudget.Default
        val verdict = Fit.fit(needWidth = 300.0, availWidth = 280.0, baseSize = 16.0,
            ladder = listOf(0.92, 0.8464), budget = budget)
        assertTrue(verdict is FitVerdict.Accepted)
        val accepted = verdict as FitVerdict.Accepted
        assertEquals(0, accepted.rungIndex)
        assertEquals(1, accepted.stepDown)
        assertEquals(0.92, accepted.scale, 1e-9)
        assertEquals(16.0 * 0.92, accepted.size, 1e-9)
    }

    /** ⑥ 全档放不下返原字号标 exhausted，落定字号不低于下限。 */
    @Test
    fun `exhausted returns base size never below floor`() {
        // 红点：exhausted 仍压出小号，或字号跌破 minScale，本用例红。
        val budget = AutoFitBudget.build(maxStepDown = 2)
        val verdict = Fit.fit(needWidth = 400.0, availWidth = 200.0, baseSize = 16.0,
            ladder = listOf(0.92, 0.8464), budget = budget)
        assertTrue(verdict is FitVerdict.Exhausted)
        val exhausted = verdict as FitVerdict.Exhausted
        assertEquals(16.0, exhausted.size, 1e-9)
        assertEquals(2, exhausted.attemptedSteps)
        assertTrue(exhausted.size >= 16.0 * budget.minScale)
    }

    /** ⑦ 可用宽非正标 invalid；所需宽已在可用宽内标 noNeed。 */
    @Test
    fun `invalid room and already fit are distinguished`() {
        // 红点：无剩余宽被当成 noNeed，或已放得下被误试落，本用例红。
        val budget = AutoFitBudget.Default
        assertTrue(Fit.fit(100.0, 0.0, 16.0, listOf(0.92), budget) is FitVerdict.Invalid)
        val noNeed = Fit.fit(100.0, 120.0, 16.0, listOf(0.92), budget)
        assertTrue(noNeed is FitVerdict.NoNeed)
        assertEquals(16.0, (noNeed as FitVerdict.NoNeed).size, 1e-9)
    }

    /** ⑧ 短区段标 tooShort，不参与缩字号。 */
    @Test
    fun `short segments are too short and excluded`() {
        // 红点：短段被当成可参与区段，或候选身份误判，本用例红。
        val verdict = Runs.runs("ab 123 你好")
        assertTrue(verdict is RunsVerdict.TooShort)
        val short = verdict as RunsVerdict.TooShort
        assertEquals(listOf("ab", "123"), short.segments)
    }

    /** ⑨ 整行不可断点长段标 wholeLine；普通行无超宽区段标 clean。 */
    @Test
    fun `whole line over width and clean line are distinguished`() {
        // 红点：整行长段被交回缩字号，或普通中文行被误判候选，本用例红。
        val whole = Runs.runs("https://example.com/very-long-path", lineWidth = 400.0, availWidth = 300.0)
        assertTrue(whole is RunsVerdict.WholeLine)
        assertEquals("https://example.com/very-long-path", (whole as RunsVerdict.WholeLine).segment)

        val clean = Runs.runs("今天天气很好，我们一起去看书")
        assertTrue(clean is RunsVerdict.Clean)
    }

    /** ⑩ 降档数、最大降档、降幅均值、最小命中字号与输入一致。 */
    @Test
    fun `stats aggregates match recorded input`() {
        // 红点：均值 / 最大档 / 最小字号任一口径漂移，本用例红。
        val stats = AutoFitStats()
        stats.recordFit(FitVerdict.Accepted(size = 14.72, scale = 0.92, rungIndex = 0, stepDown = 1))
        stats.recordFit(FitVerdict.Accepted(size = 13.5424, scale = 0.8464, rungIndex = 1, stepDown = 2))
        stats.recordFit(FitVerdict.NoNeed(size = 16.0))
        stats.recordLadder(LadderResult(rungs = listOf(0.92), merged = true, droppedCount = 2, empty = false))
        stats.recordBudget(BudgetStatus.ASSUMED)
        stats.recordBudget(BudgetStatus.CLAMPED)
        stats.recordRuns(RunsVerdict.Clean)
        stats.recordRuns(RunsVerdict.TooShort(listOf("ab")))
        stats.recordRuns(RunsVerdict.WholeLine("https://example.com/x"))

        val snap = stats.snapshot()
        assertEquals(2, snap.acceptedCount)
        assertEquals(1, snap.noNeedCount)
        assertEquals(1, snap.mergedCount)
        assertEquals(2, snap.droppedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.cleanCount)
        assertEquals(1, snap.tooShortCount)
        assertEquals(1, snap.wholeLineCount)
        assertEquals(1.0, snap.averageStepDown, 1e-9)
        assertEquals(2, snap.maxStepDown)
        assertEquals(0.1168, snap.averageDrop, 1e-9)
        val minHitSize = assertNotNull(snap.minHitSize)
        assertEquals(13.5424, minHitSize, 1e-9)
    }

    /** ⑪ 统计 Empty 快照全部归零，最小命中字号为 null。 */
    @Test
    fun `empty snapshot is all zero`() {
        // 红点：Empty 残留默认值，或最小命中字号被补 0，本用例红。
        val empty = AutoFitStats.Empty
        assertEquals(0, empty.invalidCount)
        assertEquals(0, empty.assumedCount)
        assertEquals(0, empty.clampedCount)
        assertEquals(0, empty.mergedCount)
        assertEquals(0, empty.droppedCount)
        assertEquals(0, empty.emptyCount)
        assertEquals(0, empty.acceptedCount)
        assertEquals(0, empty.exhaustedCount)
        assertEquals(0, empty.noNeedCount)
        assertEquals(0, empty.tooShortCount)
        assertEquals(0, empty.wholeLineCount)
        assertEquals(0, empty.cleanCount)
        assertEquals(0.0, empty.averageStepDown, 1e-9)
        assertEquals(0, empty.maxStepDown)
        assertEquals(0.0, empty.averageDrop, 1e-9)
        assertNull(empty.minHitSize)
    }
}

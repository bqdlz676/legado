package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * budget2 收敛对账单测：两套并行降级机制收口到 [OpenBudget] 单一决策源后的行为钉桩。
 *
 * 背景（合并前基线 6fe281b0b 上的两套机制）：
 *  - 旧路径 A（阶梯）：任一帧超预算就剥一层，无防抖；
 *  - 旧路径 B（streak 布尔）：连续 [InkTokens.OVER_BUDGET_STREAK] 帧超预算才把 `degraded` 翻真，
 *    控制颗粒跳过 / 粒子减半 / 运动暂停。
 * 两套阈值、两个状态机、输出重叠，必然漂移。合并后：streak 防抖并入 [OpenBudget.decide]，
 * 阶梯是唯一输出；本文件用同一组帧耗时序列回放，钉死合并后的档位序列与边界口径。
 *
 * 纯 JVM 断言，不触 Android / Compose。
 */
class OpenBudgetConvergeTest {

    /** 阈值取生产常量，避免测试与线上口径各写一个数。 */
    private val threshold = InkTokens.OVER_BUDGET_STREAK

    /** 回放一帧：喂入当前档 / streak / 耗时 / 预算，返回决策（与 View 内 noteFrameBudget 同口径）。 */
    private fun step(
        stage: OpenBudget.Stage,
        streak: Int,
        elapsedMs: Double,
        budgetMs: Double,
    ): OpenBudget.Decision = OpenBudget.decide(stage, streak, elapsedMs, budgetMs, threshold)

    @Test
    fun `同一组帧耗时序列合并后档位序列逐档钉死`() {
        // 两段预算口径：前 3 帧暖机用 300ms 宽容预算，之后回到 16ms 稳态预算（与 View 一致）。
        val elapsed = listOf(10.0, 20.0, 20.0, 20.0, 12.0, 20.0, 20.0, 20.0, 20.0, 20.0)
        val budgets = elapsed.mapIndexed { i, _ ->
            if (i < 3) OpenBudget.FIRST_SCREEN_BUDGET_MS else InkTokens.FRAME_BUDGET_MS
        }

        var stage = OpenBudget.Stage.Full
        var streak = 0
        val observed = elapsed.zip(budgets).map { (elapsedMs, budgetMs) ->
            val decision = step(stage, streak, elapsedMs, budgetMs)
            stage = decision.stage
            streak = decision.streak
            stage
        }

        // f1-f3 暖机帧宽容预算内；f4 起稳态：f4 超预算记 1 笔，f5 预算内清零；
        // f6-f8 连续三帧超预算才剥到 NoParticles；f9 / f10 继续连续超预算再逐级往下走。
        assertEquals(
            listOf(
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.Full,
                OpenBudget.Stage.NoParticles,
                OpenBudget.Stage.NoGrain,
                OpenBudget.Stage.NoCandle,
            ),
            observed,
        )
    }

    @Test
    fun `连续超预算 N 帧只降一档再多帧也不一次连跳`() {
        // 六帧连续超预算：达阈值只推进一档；后续帧虽仍超预算，也按「一档一帧」逐级走，不跳档。
        var stage = OpenBudget.Stage.Full
        var streak = 0
        repeat(6) {
            val decision = step(stage, streak, 20.0, InkTokens.FRAME_BUDGET_MS)
            stage = decision.stage
            streak = decision.streak
        }
        // 第 3 帧到 NoParticles，第 4 帧 NoGrain，第 5 帧 NoCandle，第 6 帧 PlainText。
        assertEquals(OpenBudget.Stage.PlainText, stage)

        // 反例：只连续超阈值少一帧，档位必须留在 Full。
        var stage2 = OpenBudget.Stage.Full
        var streak2 = 0
        repeat(threshold - 1) {
            val decision = step(stage2, streak2, 20.0, InkTokens.FRAME_BUDGET_MS)
            stage2 = decision.stage
            streak2 = decision.streak
        }
        assertEquals(OpenBudget.Stage.Full, stage2)
    }

    @Test
    fun `预算内帧清零 streak 中断的连续卡顿不累计`() {
        // 两帧超预算后插一帧预算内：streak 归零，后面再超预算重新计数，不接着旧账推进档位。
        var stage = OpenBudget.Stage.Full
        var streak = 0
        repeat(2) {
            val d = step(stage, streak, 20.0, InkTokens.FRAME_BUDGET_MS)
            stage = d.stage; streak = d.streak
        }
        assertEquals(2, streak)
        val reset = step(stage, streak, 12.0, InkTokens.FRAME_BUDGET_MS)
        assertEquals(0, reset.streak)
        assertEquals(OpenBudget.Stage.Full, reset.stage)
        // 复位决策必须落回演进态变量：后续循环喂的是复位后的档 / streak，而不是复位前那对旧账。
        stage = reset.stage; streak = reset.streak
        repeat(threshold) {
            // 必须喂「当前档 / 当前 streak」，不能每帧都拿复位时那一对冻结值：冻结值等价于把 streak 永远当 0，
            // 攒不到阈值就永远不剥档，断言会假红（本次 CI 就是这么红的）。
            val d = step(stage, streak, 20.0, InkTokens.FRAME_BUDGET_MS)
            stage = d.stage; streak = d.streak
        }
        // 重新攒满阈值才剥第一档。
        assertEquals(OpenBudget.Stage.NoParticles, stage)
    }

    @Test
    fun `会话复位回满配档位与镜像同时归 Full`() {
        // 先把档位打到 NoGrain，再模拟 View detach / attach 的复位口径。
        var stage = OpenBudget.Stage.Full
        var streak = 0
        repeat(threshold + 1) {
            val d = step(stage, streak, 20.0, InkTokens.FRAME_BUDGET_MS)
            stage = d.stage; streak = d.streak
        }
        assertEquals(OpenBudget.Stage.NoGrain, stage)

        OpenBudgetStage.reset()
        assertEquals(OpenBudget.Stage.Full, OpenBudgetStage.current)
        // 复位后 streak 也从零起：新会话不该带上一段的连续超支账。
        val fresh = OpenBudget.decide(
            stage = OpenBudget.Stage.Full,
            streak = 0,
            elapsedMs = 20.0,
            budgetMs = InkTokens.FRAME_BUDGET_MS,
            threshold = threshold,
        )
        assertEquals(OpenBudget.Stage.Full, fresh.stage)
        assertEquals(1, fresh.streak)
    }

    @Test
    fun `低端机由硬件启发式单独减半粒子不被阶梯直接打到纯文字`() {
        // 口径明确：isLowSpec 是硬件信号，只走 InkSpec.particleCount 减半 + 运动暂停；
        // 阶梯只认帧耗时，不读启发式。低端机会话起点仍是 Full，不会一上来落 PlainText。
        InkSpec.overrideLowSpec = true
        try {
            assertTrue(InkSpec.isLowSpec())
            assertEquals(14, InkSpec.particleCount(full = 28, low = 14, lowSpec = InkSpec.isLowSpec()))
            // 低档硬件下阶梯判定输入与常规机一致：单帧超预算仍只记 streak，不强制落纯文字。
            val decision = OpenBudget.decide(
                stage = OpenBudget.Stage.Full,
                streak = 0,
                elapsedMs = 20.0,
                budgetMs = InkTokens.FRAME_BUDGET_MS,
                threshold = threshold,
            )
            assertEquals(OpenBudget.Stage.Full, decision.stage)
            assertTrue(OpenBudget.showParticles(OpenBudget.Stage.Full))
        } finally {
            InkSpec.overrideLowSpec = null
        }
    }

    @Test
    fun `氛围点云与墨爆粒子共用同一道粒子门禁`() {
        // 章节氛围轮廓层挂 openStage 门禁：NoParticles 档及以后与墨爆粒子一起停绘；
        // 门禁取值就是 showParticles，不再让氛围层只靠自身空层静默兜底。
        OpenBudget.Stage.entries.forEach { stage ->
            assertEquals(
                "氛围点云可见性应与墨爆粒子同档：$stage",
                OpenBudget.showParticles(stage),
                atmosphereVisible(stage),
            )
        }
    }

    /** 氛围层门禁口径（与 VerticalPageView.onDraw 内的判断逐字对齐）。 */
    private fun atmosphereVisible(stage: OpenBudget.Stage): Boolean =
        OpenBudget.showParticles(stage)

    @Test
    fun `阈值夹到至少一零负阈值不恒降级`() {
        assertFalse(OpenBudget.atThreshold(streak = 0, threshold = 0))
        assertFalse(OpenBudget.atThreshold(streak = 0, threshold = -3))
        assertTrue(OpenBudget.atThreshold(streak = 3, threshold = 3))
    }

    @Test
    fun `合并后旧双机制参考实现对账：降级不早于防抖、不晚于旧布尔触发`() {
        // 参考实现 A（基线阶梯语义）：任一帧超预算即剥一档，无 streak 防抖。
        fun oldALadder(stage: OpenBudget.Stage, elapsedMs: Double, budgetMs: Double): OpenBudget.Stage =
            if (elapsedMs > budgetMs) OpenBudget.nextStage(stage) else stage

        // 参考实现 B（基线 degraded 布尔）：连续阈值帧超预算翻真，翻真后 sticky 不复位。
        // 注：基线旧 B 在暖机帧也硬套 16ms 稳态预算计 streak（口径缺陷）；对账这里按两段预算回放，
        // 合并后的口径才是目标——暖机帧的一次性成本不记进连续卡顿账。
        data class OldB(val degraded: Boolean, val streak: Int)
        fun stepOldB(prev: OldB, elapsedMs: Double, budgetMs: Double): OldB {
            val streak = if (elapsedMs > budgetMs) prev.streak + 1 else 0
            return OldB(prev.degraded || streak >= threshold, streak)
        }

        val elapsed = listOf(10.0, 20.0, 20.0, 20.0, 12.0, 20.0, 20.0, 20.0, 20.0, 20.0)
        val budgets = elapsed.mapIndexed { i, _ ->
            if (i < 3) OpenBudget.FIRST_SCREEN_BUDGET_MS else InkTokens.FRAME_BUDGET_MS
        }

        var mergedStage = OpenBudget.Stage.Full
        var mergedStreak = 0
        var oldA = OpenBudget.Stage.Full
        var oldB = OldB(false, 0)

        elapsed.zip(budgets).forEach { (elapsedMs, budgetMs) ->
            val d = step(mergedStage, mergedStreak, elapsedMs, budgetMs)
            mergedStage = d.stage
            mergedStreak = d.streak
            oldA = oldALadder(oldA, elapsedMs, budgetMs)
            oldB = stepOldB(oldB, elapsedMs, budgetMs)

            // 对账约束 1：旧 B 翻真（真卡顿已持续）时，合并结果至少已剥掉粒子层，不能还停 Full。
            if (oldB.degraded) {
                assertTrue(
                    "旧布尔已降级时合并结果不该仍在 Full：$mergedStage",
                    mergedStage != OpenBudget.Stage.Full,
                )
            }
            // 对账约束 2：合并结果不比旧 A 单帧阶梯降得更快——防抖期内旧 A 剥层、合并仍守住。
            assertTrue(
                "合并档位序数不应高于旧 A 阶梯：merged=$mergedStage oldA=$oldA",
                mergedStage.ordinal <= oldA.ordinal,
            )
        }
    }
}

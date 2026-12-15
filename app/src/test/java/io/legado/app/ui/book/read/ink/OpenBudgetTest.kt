package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 首屏预算与降级阶梯单测：阶梯单调只升不降、三装饰开关矩阵、翻页时长冻结。
 * 纯 JVM 断言，不触 Android / Compose。
 *
 * 覆盖口径（对应 N-049 接线验收 + budget2 收敛）：
 *  - 阶梯 Full → NoParticles → NoGrain → NoCandle → PlainText 单向推进，到 PlainText 停住；
 *  - 粒子 / 颗粒 / 烛光三开关在五档下的取值与阶梯语义逐格对齐；
 *  - 连续超预算帧数（streak）达到阈值才推进一档，单帧尖刺不剥层；负 streak 夹零不累加成负；
 *  - 翻页时长冻结常量不被降级路径读取或改写。
 */
class OpenBudgetTest {

    private val stages = OpenBudget.Stage.entries.toList()

    @Test
    fun `阶梯按既定顺序单向推进到纯文字档`() {
        // Full → NoParticles → NoGrain → NoCandle → PlainText，一步一档，不跳档、不回升。
        assertEquals(
            listOf(
                OpenBudget.Stage.Full,
                OpenBudget.Stage.NoParticles,
                OpenBudget.Stage.NoGrain,
                OpenBudget.Stage.NoCandle,
                OpenBudget.Stage.PlainText,
            ),
            generateSequence(OpenBudget.Stage.Full) { OpenBudget.nextStage(it) }
                .take(5)
                .toList(),
        )
    }

    @Test
    fun `到纯文字档后停住不再剥装饰`() {
        // PlainText 是底线：纸底与正文必须留，nextStage 原地返回。
        assertEquals(OpenBudget.Stage.PlainText, OpenBudget.nextStage(OpenBudget.Stage.PlainText))
        assertEquals(OpenBudget.Stage.PlainText, OpenBudget.nextStage(OpenBudget.Stage.NoCandle))
    }

    @Test
    fun `三装饰开关矩阵与五档逐格对齐`() {
        // Full：粒子 / 颗粒 / 烛光全开；NoParticles：剥粒子；NoGrain：再剥颗粒；
        // NoCandle：再剥烛光与暗角；PlainText：只剩纸底与正文。
        val expected = mapOf(
            OpenBudget.Stage.Full to Triple(true, true, true),
            OpenBudget.Stage.NoParticles to Triple(false, true, true),
            OpenBudget.Stage.NoGrain to Triple(false, false, true),
            OpenBudget.Stage.NoCandle to Triple(false, false, false),
            OpenBudget.Stage.PlainText to Triple(false, false, false),
        )
        stages.forEach { stage ->
            val (particles, grain, candle) = expected.getValue(stage)
            assertEquals("$stage 粒子", particles, OpenBudget.showParticles(stage))
            assertEquals("$stage 颗粒", grain, OpenBudget.showGrain(stage))
            assertEquals("$stage 烛光", candle, OpenBudget.showCandlelight(stage))
        }
    }

    @Test
    fun `预算内帧守住满配不累计降级`() {
        // 稳态帧 16ms 预算：10ms 守住满配，streak 归零。
        val decision = OpenBudget.decide(
            stage = OpenBudget.Stage.Full,
            streak = 2,
            elapsedMs = 10.0,
            budgetMs = 16.0,
            threshold = InkTokens.OVER_BUDGET_STREAK,
        )
        assertEquals(OpenBudget.Stage.Full, decision.stage)
        assertEquals(0, decision.streak)
    }

    @Test
    fun `单帧超预算不剥层只记一笔 streak 防抖`() {
        // 单帧尖刺（GC / 着色器首编）不该立刻剥装饰：阶梯只升不降，误降回不来；
        // 第一帧超预算 streak=1，未达阈值 3，档位原样 Full。
        val decision = OpenBudget.decide(
            stage = OpenBudget.Stage.Full,
            streak = 0,
            elapsedMs = 20.0,
            budgetMs = 16.0,
            threshold = InkTokens.OVER_BUDGET_STREAK,
        )
        assertEquals(OpenBudget.Stage.Full, decision.stage)
        assertEquals(1, decision.streak)
    }

    @Test
    fun `负 streak 夹零不累加成负`() {
        // 旧 InkSpec.recordFrame 同口径边界并入 OpenBudget.recordStreak：负 streak 先夹到 0，
        // 超预算只从 0 起 +1，不会累加成负；预算内帧归零。
        assertEquals(1, OpenBudget.recordStreak(streak = -2, elapsedMs = 20.0, budgetMs = 16.0))
        assertEquals(0, OpenBudget.recordStreak(streak = -2, elapsedMs = 12.0, budgetMs = 16.0))
    }

    @Test
    fun `纯文字档再超预算也停在原地`() {
        val decision = OpenBudget.decide(
            stage = OpenBudget.Stage.PlainText,
            streak = 2,
            elapsedMs = 100.0,
            budgetMs = 16.0,
            threshold = InkTokens.OVER_BUDGET_STREAK,
        )
        assertEquals(OpenBudget.Stage.PlainText, decision.stage)
    }

    @Test
    fun `预算写坏按首屏宽容预算兜底而不是永不降级`() {
        // 非正 / 非有限预算回落 FIRST_SCREEN_BUDGET_MS=300ms：预存 streak=2，再来一帧 500ms
        // 超兜底预算且达阈值，降一档；10ms 在兜底预算内守住满配。预算写错不能变成「永不降级」。
        assertEquals(
            OpenBudget.Stage.NoParticles,
            OpenBudget.decide(
                stage = OpenBudget.Stage.Full,
                streak = 2,
                elapsedMs = 500.0,
                budgetMs = -1.0,
                threshold = InkTokens.OVER_BUDGET_STREAK,
            ).stage,
        )
        assertEquals(
            OpenBudget.Stage.Full,
            OpenBudget.decide(
                stage = OpenBudget.Stage.Full,
                streak = 0,
                elapsedMs = 10.0,
                budgetMs = Double.NaN,
                threshold = InkTokens.OVER_BUDGET_STREAK,
            ).stage,
        )
    }

    @Test
    fun `耗时非有限按预算守住不降级`() {
        // NaN / 无穷耗时视作刚好贴预算：不主动降级，避免脏数据把档位打到底。
        assertEquals(
            OpenBudget.Stage.Full,
            OpenBudget.decide(
                stage = OpenBudget.Stage.Full,
                streak = 0,
                elapsedMs = Double.NaN,
                budgetMs = 16.0,
                threshold = InkTokens.OVER_BUDGET_STREAK,
            ).stage,
        )
    }

    @Test
    fun `五档档位名都是非空中文人话`() {
        stages.forEach { stage ->
            val label = OpenBudget.describe(stage)
            assertTrue("$stage 档位名不应为空", label.isNotBlank())
            assertFalse("$stage 档位名不该是英文枚举名", label == stage.name)
        }
    }

    @Test
    fun `翻页时长冻结常量恒为 400 不被降级路径改写`() {
        // 铁律：掉帧时不许缩短翻页动画（掀角变硬切）。降级阶梯只剥装饰，绝不读 / 改这个时长；
        // 五档下常量值钉死在 400，任何人想「降级时把 400ms 调成 200ms」先在这里红。
        stages.forEach { stage ->
            assertEquals(400, OpenBudget.TURN_DURATION_MS_FROZEN)
            // 开关矩阵与阶梯判定都不消费翻页时长：逐档重复取值，值不随档位漂移。
            OpenBudget.showParticles(stage)
            OpenBudget.showGrain(stage)
            OpenBudget.showCandlelight(stage)
            OpenBudget.decide(
                stage = stage,
                streak = 2,
                elapsedMs = 100.0,
                budgetMs = 16.0,
                threshold = InkTokens.OVER_BUDGET_STREAK,
            )
            assertEquals(400, OpenBudget.TURN_DURATION_MS_FROZEN)
        }
    }

    @Test
    fun `首屏宽容预算大于稳态帧预算`() {
        // 两段口径：首屏暖机 300ms 宽容，稳态 16ms；前者必须宽于后者，否则首帧口径失去意义。
        assertTrue(OpenBudget.FIRST_SCREEN_BUDGET_MS > InkTokens.FRAME_BUDGET_MS)
    }
}

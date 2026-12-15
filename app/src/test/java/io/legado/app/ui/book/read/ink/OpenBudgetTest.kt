package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 首屏预算与降级阶梯单测：阶梯单调只升不降、三装饰开关矩阵、翻页时长冻结。
 * 纯 JVM 断言，不触 Android / Compose。
 *
 * 覆盖口径（对应 N-049 接线验收）：
 *  - 阶梯 Full → NoParticles → NoGrain → NoCandle → PlainText 单向推进，到 PlainText 停住；
 *  - 粒子 / 颗粒 / 烛光三开关在五档下的取值与阶梯语义逐格对齐；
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
    fun `预算内不降级超预算降一档`() {
        // 稳态帧 16ms 预算：10ms 守住满配，20ms 剥掉最贵的粒子层。
        assertEquals(OpenBudget.Stage.Full, OpenBudget.decide(OpenBudget.Stage.Full, 10.0, 16.0))
        assertEquals(
            OpenBudget.Stage.NoParticles,
            OpenBudget.decide(OpenBudget.Stage.Full, 20.0, 16.0),
        )
    }

    @Test
    fun `纯文字档再超预算也停在原地`() {
        assertEquals(
            OpenBudget.Stage.PlainText,
            OpenBudget.decide(OpenBudget.Stage.PlainText, 100.0, 16.0),
        )
    }

    @Test
    fun `预算写坏按首屏宽容预算兜底而不是永不降级`() {
        // 非正 / 非有限预算回落 FIRST_SCREEN_BUDGET_MS=300ms：500ms 超兜底预算仍降一档，
        // 10ms 在兜底预算内守住满配；预算写错不能变成「永不降级」。
        assertEquals(
            OpenBudget.Stage.NoParticles,
            OpenBudget.decide(OpenBudget.Stage.Full, 500.0, -1.0),
        )
        assertEquals(
            OpenBudget.Stage.Full,
            OpenBudget.decide(OpenBudget.Stage.Full, 10.0, Double.NaN),
        )
    }

    @Test
    fun `耗时非有限按预算守住不降级`() {
        // NaN / 无穷耗时视作刚好贴预算：不主动降级，避免脏数据把档位打到底。
        assertEquals(
            OpenBudget.Stage.Full,
            OpenBudget.decide(OpenBudget.Stage.Full, Double.NaN, 16.0),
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
            OpenBudget.decide(stage, 100.0, 16.0)
            assertEquals(400, OpenBudget.TURN_DURATION_MS_FROZEN)
        }
    }

    @Test
    fun `首屏宽容预算大于稳态帧预算`() {
        // 两段口径：首屏暖机 300ms 宽容，稳态 16ms；前者必须宽于后者，否则首帧口径失去意义。
        assertTrue(OpenBudget.FIRST_SCREEN_BUDGET_MS > InkTokens.FRAME_BUDGET_MS)
    }
}

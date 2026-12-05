package io.legado.app.core.perf

import io.legado.app.core.perf.SkyDegradeLadder.SkyLadderRequest
import io.legado.app.core.perf.SkyDegradeLadder.SkyLadderVerdict
import io.legado.app.core.perf.SkyDegradeLadder.SkyLevel
import io.legado.app.core.perf.SkyDegradeLadder.TriggerReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SkyDegradeLadder] 星空降级阶梯纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：连续 3 帧超预算才降一档、降档次序（流星→尘粒→magLimit 9→银河）、
 * 恢复迟滞 3 帧健康才回升、低端机三层关闭且 magLimit 封顶 6.5、magLimit 闭区间钳位、
 * 五类 sealed 非法分支、非法帧过滤留痕、档位越界拒绝、同输入两次一致。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class SkyDegradeLadderTest {

    /** 数值断言容差：星等双精度浮点尾差。 */
    private val delta = 1e-6

    /** 造请求快照：默认预算 16ms、普通机、基线档、magLimit 11.5。 */
    private fun evaluate(
        frames: List<Double>,
        budget: Double = 16.0,
        lowEnd: Boolean = false,
        level: Int = 0,
        mag: Double = SkyDegradeLadder.MAG_DEPTH_LIMIT,
    ): SkyLadderVerdict = SkyDegradeLadder.evaluate(
        SkyLadderRequest(
            frameDurationsMs = frames,
            frameBudgetMs = budget,
            lowEndDevice = lowEnd,
            currentLevel = level,
            currentMagLimit = mag,
        ),
    )

    /** 取正常判定产物；红点：结论落进非法分支时此处直接 ClassCastException。 */
    private fun decision(verdict: SkyLadderVerdict) =
        (verdict as SkyLadderVerdict.DecisionMade).decision

    @Test
    fun `基线档健康帧全开三层且 magLimit 深度上限`() {
        // 红点：基线剖面被改，任一开关或 magLimit 立刻错位。
        val result = decision(evaluate(listOf(5.0, 6.0, 7.0)))
        assertEquals(SkyLevel.L0_FULL, result.level)
        assertTrue(result.meteorOn)
        assertTrue(result.dustOn)
        assertTrue(result.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_DEPTH_LIMIT, result.magLimit, delta)
        assertEquals(TriggerReason.STABLE, result.reason)
        assertFalse(result.isMostSevere)
        assertFalse(result.inHysteresisWindow)
        assertEquals(0, result.recoveryFramesRemaining)
    }

    @Test
    fun `连续两帧超预算不降档单帧毛刺不动档位`() {
        // 红点：阈值改成 2 帧，第二帧就误降；本用例钉死必须 3 帧。
        val result = decision(evaluate(listOf(20.0, 20.0, 6.0)))
        assertEquals(SkyLevel.L0_FULL, result.level)
        assertTrue(result.meteorOn)
        assertTrue(result.dustOn)
        assertTrue(result.galaxyOn)
        assertEquals(TriggerReason.STABLE, result.reason)
    }

    @Test
    fun `连续三帧超预算降一档先关流星`() {
        // 红点：降档次序改先关尘粒，L1 开关组合立刻反。
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0)))
        assertEquals(SkyLevel.L1_METEOR_OFF, result.level)
        assertFalse(result.meteorOn)
        assertTrue(result.dustOn)
        assertTrue(result.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_DEPTH_LIMIT, result.magLimit, delta)
        assertEquals(TriggerReason.DEGRADED_OVER_BUDGET, result.reason)
        assertTrue(result.inHysteresisWindow)
    }

    @Test
    fun `L1 再连续三帧超预算降 L2 关尘粒`() {
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0), level = 1))
        assertEquals(SkyLevel.L2_DUST_OFF, result.level)
        assertFalse(result.meteorOn)
        assertFalse(result.dustOn)
        assertTrue(result.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_DEPTH_LIMIT, result.magLimit, delta)
    }

    @Test
    fun `L2 再连续三帧超预算降 L3 magLimit 降到 9`() {
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0), level = 2))
        assertEquals(SkyLevel.L3_MAG_LIMIT, result.level)
        assertFalse(result.meteorOn)
        assertFalse(result.dustOn)
        assertTrue(result.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_DEGRADED_LIMIT, result.magLimit, delta)
    }

    @Test
    fun `L3 再连续三帧超预算降 L4 关银河即最严档`() {
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0), level = 3))
        assertEquals(SkyLevel.L4_GALAXY_OFF, result.level)
        assertFalse(result.meteorOn)
        assertFalse(result.dustOn)
        assertFalse(result.galaxyOn)
        assertTrue(result.isMostSevere)
    }

    @Test
    fun `已在最严档仍超预算不再继续砍层`() {
        // 红点：到顶后仍允许降级，会把功能砍空；本用例钉死 L4 封顶。
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0), level = 4))
        assertEquals(SkyLevel.L4_GALAXY_OFF, result.level)
        assertTrue(result.isMostSevere)
        assertEquals(TriggerReason.HELD, result.reason)
    }

    @Test
    fun `降级后连续三帧健康迟滞回升一档`() {
        // 红点：回升阈值改成 1 帧，临界帧偶发健康就回弹，阈值线振荡。
        val result = decision(evaluate(listOf(4.0, 4.0, 4.0), level = 2))
        assertEquals(SkyLevel.L1_METEOR_OFF, result.level)
        assertEquals(TriggerReason.RECOVERED, result.reason)
    }

    @Test
    fun `健康帧不足三帧保持当前档并报剩余恢复帧数`() {
        // 红点：恢复计数不回传剩余帧，上层无法判断迟滞窗口还差几帧。
        val result = decision(evaluate(listOf(12.0, 4.0, 4.0), level = 1))
        assertEquals(SkyLevel.L1_METEOR_OFF, result.level)
        assertEquals(TriggerReason.HELD, result.reason)
        assertEquals(1, result.recoveryFramesRemaining)
    }

    @Test
    fun `健康线为预算一半恰好 8 毫秒计入恢复计数`() {
        // 红点：健康线比例漂移，8.0ms 这类临界帧归类反。
        val result = decision(evaluate(listOf(8.0, 8.0, 8.0), level = 1))
        assertEquals(SkyLevel.L0_FULL, result.level)
        assertEquals(TriggerReason.RECOVERED, result.reason)
    }

    @Test
    fun `中性带帧既不推进恢复也不重置迟滞计数`() {
        // 红点：中性帧被当成慢帧清零健康计数，或当成健康帧误推进回升。
        val result = decision(evaluate(listOf(20.0, 12.0, 12.0), level = 1))
        assertEquals(SkyLevel.L1_METEOR_OFF, result.level)
        assertEquals(TriggerReason.HELD, result.reason)
        assertEquals(3, result.recoveryFramesRemaining)
    }

    @Test
    fun `低端机三层强制关闭 magLimit 封顶 6 5`() {
        // 红点：低端机剖面漏关任一粒子层，或 magLimit 未压到 6.5。
        val result = decision(evaluate(listOf(6.0, 6.0, 6.0), lowEnd = true))
        assertFalse(result.meteorOn)
        assertFalse(result.dustOn)
        assertFalse(result.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_BRIGHT_ENTITY, result.magLimit, delta)
        assertEquals(TriggerReason.LOW_END, result.reason)
    }

    @Test
    fun `低端机与阶梯值取更严者 magLimit 封顶 6 5`() {
        // 红点：交叉规则取大值，L3 的 9.0 会漏到低端机上。
        val result = decision(evaluate(listOf(6.0, 6.0, 6.0), lowEnd = true, level = 3))
        assertEquals(SkyDegradeLadder.MAG_BRIGHT_ENTITY, result.magLimit, delta)
        assertFalse(result.meteorOn)
        assertFalse(result.dustOn)
        assertFalse(result.galaxyOn)
    }

    @Test
    fun `普通机 magLimit 不低于实体星下限 6 5`() {
        val result = decision(evaluate(listOf(20.0, 20.0, 20.0), level = 4))
        assertTrue(result.magLimit >= SkyDegradeLadder.MAG_BRIGHT_ENTITY - delta)
        assertTrue(result.magLimit <= SkyDegradeLadder.MAG_DEPTH_LIMIT + delta)
    }

    @Test
    fun `预算为零落 InvalidBudget 不推进档位`() {
        val verdict = evaluate(listOf(5.0, 5.0, 5.0), budget = 0.0)
        assertTrue(verdict is SkyLadderVerdict.InvalidBudget)
    }

    @Test
    fun `预算为负或非有限落 InvalidBudget`() {
        assertTrue(evaluate(listOf(5.0), budget = -4.0) is SkyLadderVerdict.InvalidBudget)
        assertTrue(evaluate(listOf(5.0), budget = Double.NaN) is SkyLadderVerdict.InvalidBudget)
    }

    @Test
    fun `帧序列为空落 NoFrames`() {
        val verdict = evaluate(emptyList())
        assertTrue(verdict is SkyLadderVerdict.NoFrames)
        assertEquals(0, (verdict as SkyLadderVerdict.NoFrames).filteredInvalidFrames)
    }

    @Test
    fun `非法帧时长过滤留痕剩余有效帧正常判定`() {
        // 红点：0 / 负 / 超长 / NaN 帧混进计数，会污染连续超预算判定。
        val frames = listOf(0.0, -3.0, 2_000.0, Double.NaN, 5.0, 5.0)
        val result = decision(evaluate(frames))
        assertEquals(4, result.filteredInvalidFrames)
        assertEquals(SkyLevel.L0_FULL, result.level)
    }

    @Test
    fun `过滤后无有效帧落 NoFrames 并留痕`() {
        val verdict = evaluate(listOf(0.0, -1.0, 5_000.0, Double.NaN))
        assertTrue(verdict is SkyLadderVerdict.NoFrames)
        assertEquals(4, (verdict as SkyLadderVerdict.NoFrames).filteredInvalidFrames)
    }

    @Test
    fun `档位序号越界落 InvalidLevel 拒绝判定`() {
        assertTrue(evaluate(listOf(5.0), level = 5) is SkyLadderVerdict.InvalidLevel)
        assertTrue(evaluate(listOf(5.0), level = -1) is SkyLadderVerdict.InvalidLevel)
    }

    @Test
    fun `当前 magLimit 非有限落 InvalidMagLimit`() {
        assertTrue(
            evaluate(listOf(5.0), mag = Double.POSITIVE_INFINITY)
                is SkyLadderVerdict.InvalidMagLimit,
        )
    }

    @Test
    fun `低端机与普通机交替纯函数逐次独立判定`() {
        // 红点：内核持有跨调用可变状态，低端机标记撤掉后开关不回剖面。
        val lowEnd = decision(evaluate(listOf(6.0, 6.0, 6.0), lowEnd = true))
        assertFalse(lowEnd.galaxyOn)
        val normal = decision(evaluate(listOf(6.0, 6.0, 6.0), lowEnd = false, level = 0))
        assertTrue(normal.galaxyOn)
        assertEquals(SkyDegradeLadder.MAG_DEPTH_LIMIT, normal.magLimit, delta)
    }

    @Test
    fun `连续一万帧超预算在最严档封顶不崩`() {
        // 红点：长序列下计数或迁移逻辑退化（越界 / 死循环 / 栈溢出）。
        val longFrames = List(10_000) { 20.0 }
        val result = decision(evaluate(longFrames, level = 4))
        assertEquals(SkyLevel.L4_GALAXY_OFF, result.level)
        assertTrue(result.isMostSevere)
    }

    @Test
    fun `同输入两次判定逐序一致确定性`() {
        val first = decision(evaluate(listOf(20.0, 20.0, 20.0, 6.0), level = 1))
        val second = decision(evaluate(listOf(20.0, 20.0, 20.0, 6.0), level = 1))
        assertEquals(first.level, second.level)
        assertEquals(first.magLimit, second.magLimit, delta)
        assertEquals(first.reason, second.reason)
    }

    @Test
    fun `基线档恢复剩余帧数恒为零`() {
        val result = decision(evaluate(listOf(6.0, 6.0, 6.0)))
        assertEquals(0, result.recoveryFramesRemaining)
        assertFalse(result.inHysteresisWindow)
    }

    @Test
    fun `阶梯表五级开关与 magLimit 逐项钉死`() {
        // 红点：任一档剖面开关 / magLimit 与规格次序不符，逐档对照此处全红。
        val cases = mapOf(
            0 to Triple(true, true, true),
            1 to Triple(false, true, true),
            2 to Triple(false, false, true),
            3 to Triple(false, false, true),
            4 to Triple(false, false, false),
        )
        cases.forEach { (level, switches) ->
            // 中性带帧（介于健康线 8ms 与预算 16ms 之间）：既不推进回升也不触发降档，钉死各档静态剖面。
            val result = decision(evaluate(listOf(12.0, 12.0, 12.0), level = level))
            assertEquals(switches.first, result.meteorOn)
            assertEquals(switches.second, result.dustOn)
            assertEquals(switches.third, result.galaxyOn)
        }
        assertEquals(SkyDegradeLadder.MAG_DEPTH_LIMIT,
            decision(evaluate(listOf(12.0), level = 0)).magLimit, delta)
        assertEquals(SkyDegradeLadder.MAG_DEGRADED_LIMIT,
            decision(evaluate(listOf(12.0), level = 3)).magLimit, delta)
    }
}

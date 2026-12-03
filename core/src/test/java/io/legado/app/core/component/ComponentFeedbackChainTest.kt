package io.legado.app.core.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组件手势 → 反馈编排链单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：点击 / 长按 / 拖拽三类判定；长按压过点击、拖拽压过长按两条互斥优先级；
 * 释放回弹与取消回静息；动效档位取值；抑制登记；空序列 / 时间倒序 / 负位移 / 阈值缺失 /
 * 档位表空 / 缺相位档 / 未收口七类显式拒绝分支；同输入两次编排结果相等（确定性）。
 * 断言全部针对真实编排结果，不写恒真断言，不跑编译（禁本地编译，跑留 B 段）。
 */
class ComponentFeedbackChainTest {

    private val thresholds = FeedbackThresholds.Default
    private val tiers = DefaultFeedbackTiers.all

    private fun event(kind: GestureKind, ts: Long, displacement: Double = 0.0) =
        FeedbackEvent(kind = kind, timestampMillis = ts, displacementPx = displacement)

    private fun chain(events: List<FeedbackEvent>) =
        ComponentFeedbackChain.chain(events, thresholds, tiers)

    @Test
    fun `short press with small movement resolves to tap and chains cleanly`() {
        // 点击判定：短停留（< 长按时长）、小位移（< 拖拽位移）抬起 → TAP，无抑制项。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 40L, displacement = 3.0),
                event(GestureKind.Release, 120L),
            )
        )
        assertTrue("短按小位移应收口为 Chained", result is FeedbackChainResult.Chained)
        val frames = (result as FeedbackChainResult.Chained).frames
        assertEquals("点击链三帧：按压 → 释放 → 回弹", 3, frames.size)
        assertEquals(ChainPhase.PRESSED, frames[0].phase)
        assertEquals(ChainPhase.RELEASED, frames[1].phase)
        assertEquals(ChainPhase.SPRING_BACK, frames[2].phase)
    }

    @Test
    fun `movement over drag threshold resolves to drag`() {
        // 位移超阈转拖拽：移动位移 ≥ 拖拽阈值 → DRAG，帧序列含拖拽相位。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 60L, displacement = 20.0),
                event(GestureKind.Release, 300L),
            )
        )
        assertTrue("越阈位移应收口为 Conflict（拖拽压制其余备选）", result is FeedbackChainResult.Conflict)
        val conflict = result as FeedbackChainResult.Conflict
        assertTrue("帧序列含拖拽相位", conflict.frames.any { it.phase == ChainPhase.DRAGGING })
        assertTrue("拖拽为最高优先胜者", conflict.suppressed.any { it.verdict == GestureVerdict.LONG_PRESS })
    }

    @Test
    fun `duration over long press threshold resolves to long press`() {
        // 时长超阈转长按：停留 ≥ 长按时长、位移未越阈 → LONG_PRESS（由时长证据判定）。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Release, 500L),
            )
        )
        assertTrue("长停留应收口为 Conflict（长按压制点击备选）", result is FeedbackChainResult.Conflict)
        val conflict = result as FeedbackChainResult.Conflict
        assertEquals("长按只压制点击一档", 1, conflict.suppressed.size)
        assertEquals(GestureVerdict.TAP, conflict.suppressed.first().verdict)
    }

    @Test
    fun `long press trigger event resolves to long press`() {
        // 长按触发事件路径：收到 LongPressTrigger → LONG_PRESSED 帧，结论长按。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.LongPressTrigger, 400L),
                event(GestureKind.Release, 500L),
            )
        )
        val conflict = result as FeedbackChainResult.Conflict
        assertTrue("帧序列含长按相位", conflict.frames.any { it.phase == ChainPhase.LONG_PRESSED })
        assertEquals(GestureVerdict.TAP, conflict.suppressed.first().verdict)
    }

    @Test
    fun `long press overrides tap verdict`() {
        // 长按压过点击：停留越时长阈时，快速点击备选被压下并登记抑制，结论不得回落 TAP。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.LongPressTrigger, 400L),
                event(GestureKind.Release, 420L),
            )
        )
        assertTrue("长按竞争不得收口为 Chained（点击）", result !is FeedbackChainResult.Chained)
        val conflict = result as FeedbackChainResult.Conflict
        val suppressedTap = conflict.suppressed.firstOrNull { it.verdict == GestureVerdict.TAP }
        assertNotNull("点击备选必须登记为被抑制项", suppressedTap)
        assertTrue("抑制原因回写压制关系", suppressedTap!!.reason.contains("长按"))
    }

    @Test
    fun `drag overrides long press verdict`() {
        // 拖拽压过长按：先触发长按、后位移越阈 → DRAG 胜出，长按备选登记为被抑制项。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.LongPressTrigger, 400L),
                event(GestureKind.Move, 450L, displacement = 24.0),
                event(GestureKind.Release, 520L),
            )
        )
        val conflict = result as FeedbackChainResult.Conflict
        assertTrue("拖拽帧落链", conflict.frames.any { it.phase == ChainPhase.DRAGGING })
        val suppressedLong = conflict.suppressed.firstOrNull { it.verdict == GestureVerdict.LONG_PRESS }
        assertNotNull("长按备选必须登记为被拖拽抑制", suppressedLong)
        assertTrue("拖拽为最高胜者：抑制表同时含长按与点击", conflict.suppressed.size == 2)
    }

    @Test
    fun `release emits spring back frame after released frame`() {
        // 释放回弹：抬起后依次落 RELEASED 帧与 SPRING_BACK 帧，回弹档缓动名为 spring-rebound。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Release, 120L),
            )
        )
        val frames = (result as FeedbackChainResult.Chained).frames
        assertEquals(ChainPhase.RELEASED, frames[frames.size - 2].phase)
        val springBack = frames.last()
        assertEquals(ChainPhase.SPRING_BACK, springBack.phase)
        assertEquals("spring-rebound", springBack.tier.easingName)
        assertTrue("回弹时长为正", springBack.tier.durationMillis > 0L)
    }

    @Test
    fun `cancel returns to rest without spring back frame`() {
        // 取消回静息：CANCEL 之前落按压帧，取消后不发释放 / 回弹帧，结果为 Cancelled。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 50L, displacement = 2.0),
                event(GestureKind.Cancel, 80L),
            )
        )
        assertTrue("取消应收口为 Cancelled", result is FeedbackChainResult.Cancelled)
        val cancelled = result as FeedbackChainResult.Cancelled
        assertTrue("取消原因非空且可读", cancelled.reason.isNotEmpty())
        assertTrue("取消前只落按压类帧", cancelled.frames.all { it.phase == ChainPhase.PRESSED })
        assertFalse("取消链路不得出现回弹帧", cancelled.frames.any { it.phase == ChainPhase.SPRING_BACK })
        assertFalse("取消链路不得出现释放帧", cancelled.frames.any { it.phase == ChainPhase.RELEASED })
    }

    @Test
    fun `every carried tier keeps duration easing and amplitudes`() {
        // 动效档位取值：每帧档位带回时长、缓动名、三档幅度；默认按压档与拖拽档数值回读。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 60L, displacement = 20.0),
                event(GestureKind.Release, 300L),
            )
        )
        val frames = (result as FeedbackChainResult.Conflict).frames
        assertTrue("帧序列非空", frames.isNotEmpty())
        for (frame in frames) {
            assertTrue("缓动名非空", frame.tier.easingName.isNotEmpty())
            assertTrue("时长非负", frame.tier.durationMillis >= 0L)
            assertTrue("透明度幅度落在 0..1", frame.tier.opacityAmplitude in 0.0..1.0)
        }
        val pressed = frames.first { it.phase == ChainPhase.PRESSED }
        assertEquals(120L, pressed.tier.durationMillis)
        assertEquals("spring-snap", pressed.tier.easingName)
        assertEquals(0.04, pressed.tier.scaleAmplitude.toDouble(), 1e-9)
        val dragging = frames.first { it.phase == ChainPhase.DRAGGING }
        assertEquals(1.0, dragging.tier.displacementAmplitude.toDouble(), 1e-9)
    }

    @Test
    fun `conflict registers suppressed alternatives with reason`() {
        // 抑制登记：拖拽胜出时，长按、点击两档按优先级序登记，每条原因回写胜者与败者。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 60L, displacement = 20.0),
                event(GestureKind.Release, 300L),
            )
        )
        val conflict = result as FeedbackChainResult.Conflict
        assertEquals("拖拽压制长按与点击两项", 2, conflict.suppressed.size)
        assertEquals(GestureVerdict.LONG_PRESS, conflict.suppressed[0].verdict)
        assertEquals(GestureVerdict.TAP, conflict.suppressed[1].verdict)
        for (suppressed in conflict.suppressed) {
            assertTrue("抑制原因非空", suppressed.reason.isNotEmpty())
            assertTrue("原因回写败者档位名", suppressed.reason.contains(suppressed.verdict.label))
        }
    }

    @Test
    fun `empty event sequence is rejected`() {
        // 空序列拒绝：无按下事件，InsufficientData 不落帧。
        val result = ComponentFeedbackChain.chain(emptyList(), thresholds, tiers)
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("空"))
    }

    @Test
    fun `reversed timestamps are rejected`() {
        // 时间倒序拒绝：后一事件时间戳早于前一事件，InsufficientData 回写倒序原因。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 100L),
                event(GestureKind.Release, 60L),
            )
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("倒序"))
    }

    @Test
    fun `negative displacement is rejected`() {
        // 位移负值拒绝：位移不允许为负，InsufficientData 回写位移原因。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 40L, displacement = -5.0),
                event(GestureKind.Release, 120L),
            )
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("位移"))
    }

    @Test
    fun `missing threshold set is rejected`() {
        // 阈值集缺失：thresholds 传 null，走显式拒绝分支，不静默取默认值兜底。
        val result = ComponentFeedbackChain.chain(
            listOf(event(GestureKind.PressDown, 0L)),
            null,
            tiers,
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("阈值"))
    }

    @Test
    fun `empty tier table is rejected`() {
        // 档位表空拒绝：空 Map 走显式拒绝分支，不隐造档位。
        val result = ComponentFeedbackChain.chain(
            listOf(event(GestureKind.PressDown, 0L)),
            thresholds,
            emptyMap(),
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("档位表空"))
    }

    @Test
    fun `missing required phase tier is rejected`() {
        // 缺相位档拒绝：档位表缺拖拽档，InsufficientData 回写所缺相位名。
        val partialTiers = tiers.filterKeys { it != ChainPhase.DRAGGING }
        val result = ComponentFeedbackChain.chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 60L, displacement = 20.0),
                event(GestureKind.Release, 300L),
            ),
            thresholds,
            partialTiers,
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("相位档"))
    }

    @Test
    fun `unterminated sequence without release or cancel is rejected`() {
        // 未收口拒绝：序列末尾既无抬起也无取消，按压悬置，InsufficientData 不落回弹帧。
        val result = chain(
            listOf(
                event(GestureKind.PressDown, 0L),
                event(GestureKind.Move, 60L, displacement = 3.0),
            )
        )
        assertTrue(result is FeedbackChainResult.InsufficientData)
        assertTrue((result as FeedbackChainResult.InsufficientData).reason.contains("未收口"))
    }

    @Test
    fun `same input produces identical result deterministically`() {
        // 确定性：同一输入编排两次，结果结构相等；纯函数无 clock / 随机 / 可变全局。
        val events = listOf(
            event(GestureKind.PressDown, 0L),
            event(GestureKind.LongPressTrigger, 400L),
            event(GestureKind.Move, 450L, displacement = 24.0),
            event(GestureKind.Release, 520L),
        )
        val first = ComponentFeedbackChain.chain(events, thresholds, tiers)
        val second = ComponentFeedbackChain.chain(events, thresholds, tiers)
        assertEquals("两次编排结果必须逐字段相等", first, second)
        assertTrue("确定性样本为竞争收口", first is FeedbackChainResult.Conflict)
    }
}

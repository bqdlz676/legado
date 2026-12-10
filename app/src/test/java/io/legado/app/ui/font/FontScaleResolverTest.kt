package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字号缩放档位与行距联动状态机单测（WB320）。
 *
 * 覆盖：主路径基准初始化 / 档位加减 / 落档、边界夹取（上界 / 下界）、字号与行距联动、
 * 常量锚点、幂等，以及六类拒绝分支（档位为负、档位越上界、基准字号为 0、行距倍率为负、
 * 步进为 0、空事件序列）加边界契约非法与未激活防御分支的结构化原因与快照回传。
 * 纯 JVM 驱动 [FontScaleResolver]，不依赖 Robolectric 与 Android 框架。
 */
class FontScaleResolverTest {

    private companion object {
        const val DELTA = 1e-4f
        const val BASE = 18f
        const val RATIO = 1.8f
        const val MAX_TIER = 4
    }

    private fun bounds(maxTier: Int = MAX_TIER) = FontScaleTierBounds(maxTier)

    private fun resolve(
        tier: Int,
        event: FontScaleEvent,
        base: Float = BASE,
        ratio: Float = RATIO,
        maxTier: Int = MAX_TIER,
    ): FontScaleState = FontScaleResolver.resolve(tier, base, ratio, event, bounds(maxTier))

    private fun baseline(): FontScaleState.Active {
        val state = resolve(0, FontScaleEvent.ResetRequested(BASE, RATIO))
        assertTrue("基准初始化应落激活态，实际：$state", state is FontScaleState.Active)
        return state as FontScaleState.Active
    }

    private fun activeAfter(vararg events: FontScaleEvent): FontScaleState.Active {
        val initial = baseline()
        var acc: FontScaleState = initial
        for (event in events) {
            acc = FontScaleResolver.reduce(acc, event, bounds())
        }
        assertTrue("折叠后应落激活态，实际：$acc", acc is FontScaleState.Active)
        return acc as FontScaleState.Active
    }

    // ---------- 主路径：基准与档位 ----------

    @Test
    fun `reset produces active state at tier zero`() {
        val state = baseline()

        assertEquals(0, state.session.tier)
    }

    @Test
    fun `session font size equals base at tier zero`() {
        val session = baseline().session

        assertEquals(BASE, session.fontSizeSp, DELTA)
    }

    @Test
    fun `line spacing equals font size times ratio`() {
        val session = baseline().session

        assertEquals(session.fontSizeSp * RATIO, session.lineSpacingSp, DELTA)
    }

    @Test
    fun `step up increments tier`() {
        val state = activeAfter(FontScaleEvent.StepChanged(1))

        assertEquals(1, state.session.tier)
    }

    @Test
    fun `font size grows when tier rises`() {
        val session = activeAfter(FontScaleEvent.StepChanged(1)).session

        assertTrue(session.fontSizeSp > BASE)
    }

    @Test
    fun `step down decrements tier`() {
        val raised = activeAfter(
            FontScaleEvent.StepChanged(2),
            FontScaleEvent.StepChanged(-1),
        )

        assertEquals(1, raised.session.tier)
    }

    @Test
    fun `tier set within bounds accepted`() {
        val state = resolve(0, FontScaleEvent.TierSet(3))

        assertTrue(state is FontScaleState.Active)
        assertEquals(3, (state as FontScaleState.Active).session.tier)
    }

    @Test
    fun `same input repeats equal session`() {
        val first = baseline().session
        val second = baseline().session

        assertEquals(first, second)
    }

    @Test
    fun `default constants match spec anchors`() {
        assertEquals(18f, FontScaleLimits.DEFAULT_BASE_SIZE_SP, DELTA)
        assertEquals(1.8f, FontScaleLimits.DEFAULT_LINE_SPACING_RATIO, DELTA)
    }

    // ---------- 边界夹取 ----------

    @Test
    fun `step up clamps at upper bound`() {
        val state = activeAfter(
            FontScaleEvent.StepChanged(MAX_TIER),
            FontScaleEvent.StepChanged(1),
        )

        assertEquals(MAX_TIER, state.session.tier)
    }

    @Test
    fun `step down clamps at lower bound zero`() {
        val state = activeAfter(FontScaleEvent.StepChanged(-1))

        assertEquals(0, state.session.tier)
    }

    @Test
    fun `large positive step clamps upper bound`() {
        val state = resolve(0, FontScaleEvent.StepChanged(100))

        assertTrue(state is FontScaleState.Active)
        assertEquals(MAX_TIER, (state as FontScaleState.Active).session.tier)
    }

    @Test
    fun `large negative step clamps lower bound zero`() {
        val state = resolve(0, FontScaleEvent.StepChanged(-100))

        assertTrue(state is FontScaleState.Active)
        assertEquals(0, (state as FontScaleState.Active).session.tier)
    }

    // ---------- 字号与行距联动 ----------

    @Test
    fun `line spacing tracks font size after tier change`() {
        val session = activeAfter(FontScaleEvent.StepChanged(2)).session

        assertEquals(session.fontSizeSp * session.lineSpacingRatio, session.lineSpacingSp, DELTA)
        assertTrue(session.lineSpacingSp > BASE * RATIO)
    }

    // ---------- 拒绝分支：六类 + 防御 ----------

    @Test
    fun `negative current tier rejected`() {
        val state = resolve(-1, FontScaleEvent.StepChanged(1))

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.NEGATIVE_TIER,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `current tier above upper bound rejected`() {
        val state = resolve(MAX_TIER + 1, FontScaleEvent.StepChanged(0))

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `zero base size rejected`() {
        val state = resolve(0, FontScaleEvent.ResetRequested(0f, RATIO), base = 0f)

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.NON_POSITIVE_BASE_SIZE,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `negative spacing ratio rejected`() {
        val state = resolve(0, FontScaleEvent.ResetRequested(BASE, -0.5f), ratio = -0.5f)

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.NEGATIVE_SPACING_RATIO,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `zero step rejected`() {
        val state = resolve(0, FontScaleEvent.StepChanged(0))

        assertTrue(state is FontScaleRejected)
        assertEquals(FontScaleRejectReason.ZERO_STEP, (state as FontScaleRejected).reason)
    }

    @Test
    fun `empty event sequence rejected`() {
        val state = FontScaleResolver.runSequence(
            bounds = bounds(),
            baseSizeSp = BASE,
            lineSpacingRatio = RATIO,
            events = emptyList<FontScaleEvent>(),
        )

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.EMPTY_EVENT_SEQUENCE,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `invalid bounds rejected`() {
        val state = FontScaleResolver.runSequence(
            bounds = bounds(-1),
            baseSizeSp = BASE,
            lineSpacingRatio = RATIO,
            events = listOf<FontScaleEvent>(FontScaleEvent.ResetRequested(BASE, RATIO)),
        )

        assertTrue(state is FontScaleRejected)
        assertEquals(FontScaleRejectReason.INVALID_BOUNDS, (state as FontScaleRejected).reason)
    }

    @Test
    fun `tier set negative rejected`() {
        val state = resolve(0, FontScaleEvent.TierSet(-2))

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.NEGATIVE_TIER,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `tier set above upper rejected`() {
        val state = resolve(0, FontScaleEvent.TierSet(MAX_TIER + 1))

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND,
            (state as FontScaleRejected).reason,
        )
    }

    @Test
    fun `step from idle rejected as not active`() {
        val state = FontScaleResolver.reduce(
            FontScaleState.Idle,
            FontScaleEvent.StepChanged(1),
            bounds(),
        )

        assertTrue(state is FontScaleRejected)
        assertEquals(FontScaleRejectReason.STATE_NOT_ACTIVE, (state as FontScaleRejected).reason)
    }

    // ---------- 拒绝态契约：快照回传、无空白成功态 ----------

    @Test
    fun `rejected snapshot carries input values`() {
        val state = resolve(3, FontScaleEvent.StepChanged(0), base = 20f, ratio = 1.5f)
        val rejected = state as FontScaleRejected

        assertEquals(3, rejected.snapshot.currentTier)
        assertEquals(20f, rejected.snapshot.baseSizeSp, DELTA)
        assertEquals(1.5f, rejected.snapshot.lineSpacingRatio, DELTA)
        assertEquals(MAX_TIER, rejected.snapshot.maxTier)
    }

    @Test
    fun `rejected detail is non blank and active session absent`() {
        val state = resolve(-4, FontScaleEvent.TierSet(-1))
        val rejected = state as FontScaleRejected

        assertTrue(rejected.detail.isNotBlank())
        assertFalse(state is FontScaleState.Active)
    }

    @Test
    fun `fold stops at first rejection`() {
        val state = FontScaleResolver.runSequence(
            bounds = bounds(),
            baseSizeSp = BASE,
            lineSpacingRatio = RATIO,
            events = listOf<FontScaleEvent>(
                FontScaleEvent.ResetRequested(BASE, RATIO),
                FontScaleEvent.StepChanged(1),
                FontScaleEvent.TierSet(9),
                FontScaleEvent.StepChanged(1),
            ),
        )

        assertTrue(state is FontScaleRejected)
        assertEquals(
            FontScaleRejectReason.TIER_ABOVE_UPPER_BOUND,
            (state as FontScaleRejected).reason,
        )
    }
}

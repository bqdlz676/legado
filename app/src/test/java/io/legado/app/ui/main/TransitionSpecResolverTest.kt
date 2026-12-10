package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架封面 → 阅读页转场动效档解析器单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：共享元素 / 淡入 / 直切三档定稿、系统关闭动画降级直切并留原因、时长超上限夹取、
 * 时长等于上限不夹取、时长 0 / 负拒绝、未知档 / 空白档名拒绝、缓动键空白 / 不在集内拒绝、
 * 默认时长与默认缓动回落、缓动键覆盖、档名键大小写不敏感、同输入幂等、连续两次解析、
 * 空事件序列、三档时长互不相同、结论确定不依赖 hash 序。
 */
class TransitionSpecResolverTest {

    private fun request(
        kindKey: String? = "SHARED_ELEMENT",
        durationMillis: Long? = null,
        easingKey: String? = null,
        animationsEnabled: Boolean = true,
    ) = TransitionSpecRequest(
        kindKey = kindKey,
        durationMillis = durationMillis,
        easingKey = easingKey,
        animationsEnabled = animationsEnabled,
    )

    private fun settled(state: TransitionSpecState): TransitionSpecState.Settled {
        assertTrue("应已定档：$state", state is TransitionSpecState.Settled)
        return state as TransitionSpecState.Settled
    }

    private fun rejected(
        state: TransitionSpecState,
        reason: TransitionSpecRejectReason,
    ): TransitionSpecState.Rejected {
        assertTrue("应被拒绝：$state", state is TransitionSpecState.Rejected)
        val rejected = state as TransitionSpecState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    private fun degraded(
        state: TransitionSpecState,
        reason: TransitionSpecDegradeReason,
    ): TransitionSpecState.DegradedDirect {
        assertTrue("应降级直切：$state", state is TransitionSpecState.DegradedDirect)
        val degraded = state as TransitionSpecState.DegradedDirect
        assertEquals(reason, degraded.reason)
        return degraded
    }

    // ─────────────────────────── 三档定稿主路径 ───────────────────────────

    @Test
    fun `shared element tier settles with 120ms and card enter easing`() {
        val state = settled(TransitionSpecResolver.resolve(request()))

        assertEquals(TransitionSpecKind.SHARED_ELEMENT, state.kind)
        assertEquals(120L, state.durationMillis)
        assertEquals(TransitionEasingKeys.CARD_ENTER, state.easingKey)
        assertFalse(state.clamped)
        assertNull(state.requestedDurationMillis)
    }

    @Test
    fun `fade tier settles with 200ms and mask fade easing`() {
        val state = settled(TransitionSpecResolver.resolve(request(kindKey = "FADE")))

        assertEquals(TransitionSpecKind.FADE, state.kind)
        assertEquals(200L, state.durationMillis)
        assertEquals(TransitionEasingKeys.MASK_FADE, state.easingKey)
        assertFalse(state.clamped)
    }

    @Test
    fun `direct tier settles instant with none easing`() {
        val state = settled(TransitionSpecResolver.resolve(request(kindKey = "DIRECT")))

        assertEquals(TransitionSpecKind.DIRECT, state.kind)
        assertEquals(0L, state.durationMillis)
        assertEquals(TransitionEasingKeys.NONE, state.easingKey)
        assertFalse(state.clamped)
    }

    @Test
    fun `kind key is case insensitive`() {
        val lower = settled(TransitionSpecResolver.resolve(request(kindKey = "fade")))
        val upper = settled(TransitionSpecResolver.resolve(request(kindKey = "FADE")))

        assertEquals(TransitionSpecKind.FADE, lower.kind)
        assertEquals(TransitionSpecKind.FADE, upper.kind)
        assertEquals(lower, upper)
    }

    // ─────────────────────────── 降级：系统动画关闭 ───────────────────────────

    @Test
    fun `system animation off degrades to direct with reason`() {
        val state = TransitionSpecResolver.resolve(
            request(kindKey = "SHARED_ELEMENT", animationsEnabled = false),
        )
        val degraded = degraded(state, TransitionSpecDegradeReason.SYSTEM_ANIMATION_OFF)

        assertEquals(TransitionSpecKind.SHARED_ELEMENT, degraded.requestedKind)
    }

    @Test
    fun `system animation off records null requested kind when kind unknown`() {
        val state = TransitionSpecResolver.resolve(
            request(kindKey = "NO_SUCH_KIND", animationsEnabled = false),
        )
        val degraded = degraded(state, TransitionSpecDegradeReason.SYSTEM_ANIMATION_OFF)

        assertNull(degraded.requestedKind)
    }

    // ─────────────────────────── 时长夹取与边界 ───────────────────────────

    @Test
    fun `duration above upper bound is clamped and reported`() {
        val state = settled(
            TransitionSpecResolver.resolve(request(durationMillis = 500L)),
        )

        assertEquals(TransitionSpecState.MAX_DURATION_MILLIS, state.durationMillis)
        assertTrue(state.clamped)
        assertEquals(500L, state.requestedDurationMillis)
    }

    @Test
    fun `duration equal upper bound settles without clamp`() {
        val state = settled(
            TransitionSpecResolver.resolve(
                request(kindKey = "FADE", durationMillis = TransitionSpecState.MAX_DURATION_MILLIS),
            ),
        )

        assertEquals(TransitionSpecState.MAX_DURATION_MILLIS, state.durationMillis)
        assertFalse(state.clamped)
        assertEquals(TransitionSpecState.MAX_DURATION_MILLIS, state.requestedDurationMillis)
    }

    @Test
    fun `zero duration is rejected`() {
        val state = TransitionSpecResolver.resolve(request(durationMillis = 0L))

        rejected(state, TransitionSpecRejectReason.NON_POSITIVE_DURATION)
    }

    @Test
    fun `negative duration is rejected`() {
        val state = TransitionSpecResolver.resolve(request(durationMillis = -40L))

        rejected(state, TransitionSpecRejectReason.NON_POSITIVE_DURATION)
    }

    // ─────────────────────────── 拒绝：档与缓动 ───────────────────────────

    @Test
    fun `unknown kind is rejected`() {
        val state = TransitionSpecResolver.resolve(request(kindKey = "ZOOM_BLUR"))

        rejected(state, TransitionSpecRejectReason.UNKNOWN_KIND)
    }

    @Test
    fun `blank kind key is rejected`() {
        val state = TransitionSpecResolver.resolve(request(kindKey = "   "))

        rejected(state, TransitionSpecRejectReason.UNKNOWN_KIND)
    }

    @Test
    fun `blank easing key is rejected`() {
        val state = TransitionSpecResolver.resolve(request(easingKey = "  "))

        rejected(state, TransitionSpecRejectReason.BLANK_EASING)
    }

    @Test
    fun `easing key outside set is rejected`() {
        val state = TransitionSpecResolver.resolve(request(easingKey = "spring_bounce"))

        rejected(state, TransitionSpecRejectReason.UNKNOWN_EASING)
    }

    // ─────────────────────────── 覆盖与默认回落 ───────────────────────────

    @Test
    fun `default easing applies when easing key absent`() {
        val state = settled(TransitionSpecResolver.resolve(request(kindKey = "FADE")))

        assertEquals(TransitionEasingKeys.MASK_FADE, state.easingKey)
    }

    @Test
    fun `easing override within set is accepted`() {
        val state = settled(
            TransitionSpecResolver.resolve(
                request(kindKey = "FADE", easingKey = TransitionEasingKeys.PAGE_PEEL),
            ),
        )

        assertEquals(TransitionEasingKeys.PAGE_PEEL, state.easingKey)
    }

    // ─────────────────────────── 幂等 / 确定性 / 序列 ───────────────────────────

    @Test
    fun `same input resolves identically twice`() {
        val first = TransitionSpecResolver.resolve(request(durationMillis = 180L))
        val second = TransitionSpecResolver.resolve(request(durationMillis = 180L))

        assertEquals(first, second)
    }

    @Test
    fun `two consecutive resolutions keep latest valid result`() {
        val events = listOf(
            TransitionSpecEvent.Resolve(request(kindKey = "NO_SUCH_KIND")),
            TransitionSpecEvent.Resolve(request(kindKey = "FADE", durationMillis = 160L)),
        )
        val state = TransitionSpecResolver.resolveAll(TransitionSpecState.Initial, events)
        val settled = settled(state)

        assertEquals(TransitionSpecKind.FADE, settled.kind)
        assertEquals(160L, settled.durationMillis)
    }

    @Test
    fun `empty event sequence returns initial`() {
        val state = TransitionSpecResolver.resolveAll(TransitionSpecState.Initial, emptyList())

        assertEquals(TransitionSpecState.Initial, state)
    }

    @Test
    fun `three tier default durations are distinct`() {
        val shared = TransitionSpecKind.SHARED_ELEMENT.defaultDurationMillis
        val fade = TransitionSpecKind.FADE.defaultDurationMillis
        val direct = TransitionSpecKind.DIRECT.defaultDurationMillis

        assertNotEquals(shared, fade)
        assertNotEquals(fade, direct)
        assertNotEquals(shared, direct)
    }

    @Test
    fun `results are deterministic across repeated mixed inputs`() {
        val requests = listOf(
            request(kindKey = "SHARED_ELEMENT", easingKey = TransitionEasingKeys.OVERSHOOT),
            request(kindKey = "FADE", durationMillis = 220L),
            request(kindKey = "DIRECT"),
        )

        val firstRound = requests.map { TransitionSpecResolver.resolve(it) }
        val secondRound = requests.map { TransitionSpecResolver.resolve(it) }

        assertEquals(firstRound, secondRound)
    }

    @Test
    fun `easing keys registered in fixed order all belong to closed set`() {
        assertEquals(TransitionEasingKeys.ORDER.size, TransitionEasingKeys.ALL.size)
        assertTrue(TransitionEasingKeys.ORDER.all { it in TransitionEasingKeys.ALL })
    }
}

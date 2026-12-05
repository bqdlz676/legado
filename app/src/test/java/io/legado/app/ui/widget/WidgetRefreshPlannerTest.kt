package io.legado.app.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 部件刷新节流规划器单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：间隔已过且内容有变立即刷新、间隔窗口内合并挂起、首轮历史缺失放行、空态降级、
 * 指纹未变跳过；四类拒绝分支（间隔为负、时钟回拨、条目数为负、空触发序列）；边界取值
 * （恰等间隔、差一毫秒到边界）；归约合并计数、末条结论胜出、空态优先于未变闸、幂等与
 * 请求快照留痕。
 */
class WidgetRefreshPlannerTest {

    private fun request(
        history: WidgetRefreshHistory = WidgetRefreshHistory.Known(lastRefreshMs = 10_000L),
        nowMs: Long = 15_000L,
        minIntervalMs: Long = WidgetRefreshThresholds.DEFAULT_MIN_INTERVAL_MS,
        entryCount: Int = 3,
        fingerprint: String = "fp-new",
        previousFingerprint: String = "fp-old",
    ) = WidgetRefreshRequest(
        history = history,
        nowMs = nowMs,
        minIntervalMs = minIntervalMs,
        entryCount = entryCount,
        fingerprint = fingerprint,
        previousFingerprint = previousFingerprint,
    )

    private fun refreshNow(state: WidgetRefreshState): WidgetRefreshState.RefreshNow {
        assertTrue("应立即刷新：$state", state is WidgetRefreshState.RefreshNow)
        return state as WidgetRefreshState.RefreshNow
    }

    private fun deferred(state: WidgetRefreshState): WidgetRefreshState.DeferWithinInterval {
        assertTrue("应间隔内合并：$state", state is WidgetRefreshState.DeferWithinInterval)
        return state as WidgetRefreshState.DeferWithinInterval
    }

    private fun rejected(
        state: WidgetRefreshState,
        reason: WidgetRefreshRejectReason,
    ): WidgetRefreshState.Rejected {
        assertTrue("应被拒绝：$state", state is WidgetRefreshState.Rejected)
        val rejected = state as WidgetRefreshState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 主路径：三族接受态 ───────────────────────────

    @Test
    fun `refresh now when interval elapsed and content changed`() {
        // 默认节流间隔 60_000ms，本用例放宽到 4_000ms 使 elapsed 5_000 落在带外可立即刷新。
        val state = refreshNow(WidgetRefreshPlanner.plan(request(minIntervalMs = 4_000L)))

        assertEquals(5_000L, state.elapsedMs)
        assertEquals(false, state.firstLaunch)
        assertEquals("fp-new", state.request.fingerprint)
    }

    @Test
    fun `defer within interval when trigger inside window`() {
        val state = deferred(WidgetRefreshPlanner.plan(request(nowMs = 11_000L)))

        assertEquals(59_000L, state.remainingMs)
        assertEquals(1, state.coalescedTriggerCount)
    }

    @Test
    fun `missing history goes refresh now with first launch flag`() {
        val state = refreshNow(
            WidgetRefreshPlanner.plan(request(history = WidgetRefreshHistory.Missing)),
        )

        assertEquals(0L, state.elapsedMs)
        assertEquals(true, state.firstLaunch)
    }

    @Test
    fun `empty shelf degrades to empty state instead of crashing`() {
        val state = WidgetRefreshPlanner.plan(request(entryCount = 0, fingerprint = "same"))

        assertTrue("应空态降级：$state", state is WidgetRefreshState.EmptyShelf)
        assertEquals(0, (state as WidgetRefreshState.EmptyShelf).request.entryCount)
    }

    @Test
    fun `skip redraw when fingerprint unchanged`() {
        val state = WidgetRefreshPlanner.plan(
            request(fingerprint = "same", previousFingerprint = "same"),
        )

        assertTrue("应未变跳过：$state", state is WidgetRefreshState.SkippedUnchanged)
        val skipped = state as WidgetRefreshState.SkippedUnchanged
        assertEquals("same", skipped.fingerprint)
        assertEquals("same", skipped.request.previousFingerprint)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `reject negative min interval`() {
        val state = WidgetRefreshPlanner.plan(request(minIntervalMs = -1L))

        val rejected = rejected(state, WidgetRefreshRejectReason.MIN_INTERVAL_NEGATIVE)
        assertEquals(-1L, rejected.request.minIntervalMs)
    }

    @Test
    fun `reject clock rollback`() {
        val state = WidgetRefreshPlanner.plan(
            request(history = WidgetRefreshHistory.Known(lastRefreshMs = 20_000L), nowMs = 10_000L),
        )

        rejected(state, WidgetRefreshRejectReason.CLOCK_ROLLBACK)
    }

    @Test
    fun `reject negative entry count`() {
        val state = WidgetRefreshPlanner.plan(request(entryCount = -1))

        val rejected = rejected(state, WidgetRefreshRejectReason.ENTRY_COUNT_NEGATIVE)
        assertEquals(-1, rejected.request.entryCount)
    }

    @Test
    fun `plan all empty sequence rejected`() {
        val state = WidgetRefreshPlanner.planAll(emptyList<WidgetRefreshEvent>())

        rejected(state, WidgetRefreshRejectReason.TRIGGER_SEQUENCE_EMPTY)
    }

    // ─────────────────────────── 边界取值 ───────────────────────────

    @Test
    fun `refresh now at exact interval boundary`() {
        val state = refreshNow(
            WidgetRefreshPlanner.plan(
                request(history = WidgetRefreshHistory.Known(lastRefreshMs = 0L), nowMs = 60_000L),
            ),
        )

        assertEquals(60_000L, state.elapsedMs)
    }

    @Test
    fun `defer one millisecond before boundary`() {
        val state = deferred(
            WidgetRefreshPlanner.plan(
                request(history = WidgetRefreshHistory.Known(lastRefreshMs = 0L), nowMs = 59_999L),
            ),
        )

        assertEquals(1L, state.remainingMs)
    }

    // ─────────────────────────── 归约与合并计数 ───────────────────────────

    @Test
    fun `plan all coalesces repeated triggers into one pending refresh`() {
        val events = listOf<WidgetRefreshEvent>(
            WidgetRefreshEvent.Trigger(request(nowMs = 11_000L)),
            WidgetRefreshEvent.Trigger(request(nowMs = 11_500L)),
            WidgetRefreshEvent.Trigger(request(nowMs = 12_000L)),
        )

        val state = deferred(WidgetRefreshPlanner.planAll(events))

        assertEquals(3, state.coalescedTriggerCount)
    }

    @Test
    fun `plan all last refresh now wins after defers`() {
        val events = listOf<WidgetRefreshEvent>(
            WidgetRefreshEvent.Trigger(request(nowMs = 11_000L)),
            WidgetRefreshEvent.Trigger(request(nowMs = 11_500L)),
            WidgetRefreshEvent.Trigger(request(history = WidgetRefreshHistory.Known(0L), nowMs = 90_000L)),
        )

        val state = refreshNow(WidgetRefreshPlanner.planAll(events))
        assertEquals(90_000L, state.elapsedMs)
    }

    @Test
    fun `plan all mixed sequence final defer carries coalesced count`() {
        val events = listOf<WidgetRefreshEvent>(
            WidgetRefreshEvent.Trigger(request(nowMs = 11_000L)),
            WidgetRefreshEvent.Trigger(
                request(history = WidgetRefreshHistory.Known(0L), nowMs = 90_000L),
            ),
            WidgetRefreshEvent.Trigger(request(nowMs = 11_200L)),
            WidgetRefreshEvent.Trigger(request(nowMs = 11_400L)),
        )

        val state = deferred(WidgetRefreshPlanner.planAll(events))
        assertEquals(2, state.coalescedTriggerCount)
    }

    // ─────────────────────────── 闸序与留痕 ───────────────────────────

    @Test
    fun `empty shelf wins over unchanged fingerprint gate`() {
        val state = WidgetRefreshPlanner.plan(
            request(entryCount = 0, fingerprint = "same", previousFingerprint = "same"),
        )

        assertTrue("空态应优先于未变闸：$state", state is WidgetRefreshState.EmptyShelf)
    }

    @Test
    fun `missing history with negative now not rejected as rollback`() {
        val state = WidgetRefreshPlanner.plan(
            request(history = WidgetRefreshHistory.Missing, nowMs = -5_000L),
        )

        assertTrue("历史缺失不走时钟回拨闸：$state", state is WidgetRefreshState.RefreshNow)
    }

    @Test
    fun `defer verdict keeps request snapshot`() {
        val snapshot = request(entryCount = 4, fingerprint = "fp-snapshot")
        val state = deferred(WidgetRefreshPlanner.plan(snapshot))

        assertEquals(4, state.request.entryCount)
        assertEquals("fp-snapshot", state.request.fingerprint)
    }

    @Test
    fun `rejected verdict keeps request snapshot`() {
        val snapshot = request(minIntervalMs = -3L)
        val state = WidgetRefreshPlanner.plan(snapshot)

        val rejected = rejected(state, WidgetRefreshRejectReason.MIN_INTERVAL_NEGATIVE)
        assertEquals(-3L, rejected.request.minIntervalMs)
    }

    @Test
    fun `same request yields idempotent verdict fields`() {
        val snapshot = request(minIntervalMs = 4_000L)
        val first = WidgetRefreshPlanner.plan(snapshot)
        val second = WidgetRefreshPlanner.plan(snapshot)

        assertEquals(first::class.java, second::class.java)
        val firstNow = first as WidgetRefreshState.RefreshNow
        val secondNow = second as WidgetRefreshState.RefreshNow
        assertEquals(firstNow.elapsedMs, secondNow.elapsedMs)
        assertEquals(firstNow.firstLaunch, secondNow.firstLaunch)
    }

    @Test
    fun `distinct fingerprints do not skip redraw`() {
        val state = WidgetRefreshPlanner.plan(
            request(fingerprint = "fp-b", previousFingerprint = "fp-a", minIntervalMs = 4_000L),
        )

        assertTrue("指纹有变不应跳过：$state", state is WidgetRefreshState.RefreshNow)
    }
}

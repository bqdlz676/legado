package io.legado.app.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB291 · 搜索输入防抖窗口与连续输入合并判定单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：空闲首输入开窗口、窗口内多次输入合并计数累加并重置基线、心跳未到期回写基线、
 * 恰好到期 / 超期落触发、收口态心跳幂等、等待中提交立即触发并取消等待、无待办提交拒绝、
 * 收口态提交不二次触发、六类边界拒绝（窗口非正零与负、耗时负值、耗时倒退、空串 / 半角空格 /
 * 全角空格、无待办提交）、拒绝态快照回读并吸收后续事件、同帧确定序（先到期后提交不重发、
 * 先提交后到期不重发）、收口后新输入另起一轮、事件序列合并触发、缺省常量为正。
 * 断言全部针对真实裁决结果，不断言恒真。
 */
class SearchDebounceJudgerTest {

    private companion object {
        const val WINDOW: Long = 300L
        const val WITHIN: Long = 120L
        const val AT: Long = 300L
    }

    private fun reduce(
        state: SearchDebounceState,
        event: SearchDebounceEvent,
        elapsedMs: Long = 0L,
        windowMs: Long = WINDOW,
    ): SearchDebounceState = SearchDebounceJudger.reduce(state, event, elapsedMs, windowMs)

    private fun rejectedReason(state: SearchDebounceState): SearchDebounceRejectReason {
        assertTrue("应落拒绝态，实际 $state", state is SearchDebounceState.Rejected)
        return (state as SearchDebounceState.Rejected).reason
    }

    private fun waitingOf(text: String, count: Int = 1, elapsedMs: Long = 0L) =
        SearchDebounceState.Waiting(text = text, mergedCount = count, elapsedMs = elapsedMs)

    // —— 空闲首输入 ——

    @Test
    fun `type nonblank from idle starts waiting with count one`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Type("三国"))
        assertTrue(state is SearchDebounceState.Waiting)
        val waiting = state as SearchDebounceState.Waiting
        assertEquals("三国", waiting.text)
        assertEquals(1, waiting.mergedCount)
        assertEquals(0L, waiting.elapsedMs)
    }

    @Test
    fun `empty string input rejected as blank and keeps idle snapshot`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Type(""))
        val reason = rejectedReason(state)
        assertTrue(reason is SearchDebounceRejectReason.BlankInput)
        assertEquals(SearchDebounceState.Idle, (state as SearchDebounceState.Rejected).previous)
    }

    @Test
    fun `halfwidth spaces only input rejected as blank`() {
        val state = reduce(waitingOf("三国"), SearchDebounceEvent.Type("   "))
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.BlankInput)
        assertEquals(waitingOf("三国"), (state as SearchDebounceState.Rejected).previous)
    }

    @Test
    fun `fullwidth spaces only input rejected as blank`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Type("　　"))
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.BlankInput)
    }

    // —— 窗口内连续输入合并 ——

    @Test
    fun `second type merges into window and resets baseline`() {
        val state = reduce(waitingOf("三"), SearchDebounceEvent.Type("三国"))
        assertTrue(state is SearchDebounceState.Waiting)
        val waiting = state as SearchDebounceState.Waiting
        assertEquals("三国", waiting.text)
        assertEquals(2, waiting.mergedCount)
        assertEquals(0L, waiting.elapsedMs)
    }

    @Test
    fun `third type accumulates merged count three`() {
        val second = reduce(waitingOf("三"), SearchDebounceEvent.Type("三国"))
        val third = reduce(second, SearchDebounceEvent.Type("三国演义"))
        assertTrue(third is SearchDebounceState.Waiting)
        assertEquals(3, (third as SearchDebounceState.Waiting).mergedCount)
        assertEquals("三国演义", third.text)
    }

    // —— 心跳推进与到期触发 ——

    @Test
    fun `tick below window stays waiting and writes elapsed`() {
        val state = reduce(waitingOf("三国", elapsedMs = 40L), SearchDebounceEvent.Tick, WITHIN)
        assertTrue(state is SearchDebounceState.Waiting)
        assertEquals(WITHIN, (state as SearchDebounceState.Waiting).elapsedMs)
    }

    @Test
    fun `tick at threshold fires with merged text`() {
        val state = reduce(waitingOf("三国", count = 2), SearchDebounceEvent.Tick, AT)
        assertTrue(state is SearchDebounceState.Fired)
        val fired = state as SearchDebounceState.Fired
        assertEquals("三国", fired.text)
        assertEquals(2, fired.mergedCount)
    }

    @Test
    fun `tick beyond threshold fires`() {
        val state = reduce(waitingOf("三国"), SearchDebounceEvent.Tick, AT + 150L)
        assertTrue(state is SearchDebounceState.Fired)
        assertEquals("三国", (state as SearchDebounceState.Fired).text)
    }

    @Test
    fun `idle tick stays idle`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Tick, WITHIN)
        assertTrue(state is SearchDebounceState.Idle)
    }

    @Test
    fun `fired tick stays fired and does not refire`() {
        val fired = SearchDebounceState.Fired(text = "三国", mergedCount = 2)
        val state = reduce(fired, SearchDebounceEvent.Tick, AT + 100L)
        assertEquals(fired, state)
    }

    @Test
    fun `submitted tick stays submitted and does not resend`() {
        val submitted = SearchDebounceState.Submitted("三国")
        val state = reduce(submitted, SearchDebounceEvent.Tick, AT + 100L)
        assertEquals(submitted, state)
    }

    // —— 提交分支 ——

    @Test
    fun `submit waiting fires immediately and cancels waiting`() {
        val state = reduce(waitingOf("三国", count = 2, elapsedMs = 60L), SearchDebounceEvent.Submit)
        assertTrue(state is SearchDebounceState.Submitted)
        assertEquals("三国", (state as SearchDebounceState.Submitted).text)
    }

    @Test
    fun `submit on idle rejected without pending`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Submit)
        val reason = rejectedReason(state)
        assertTrue(reason is SearchDebounceRejectReason.SubmitWithoutPending)
        assertEquals(SearchDebounceState.Idle, (state as SearchDebounceState.Rejected).previous)
    }

    @Test
    fun `submit on fired does not double fire`() {
        val fired = SearchDebounceState.Fired(text = "三国", mergedCount = 1)
        val state = reduce(fired, SearchDebounceEvent.Submit)
        assertEquals(fired, state)
    }

    @Test
    fun `submit on submitted is idempotent`() {
        val submitted = SearchDebounceState.Submitted("三国")
        val state = reduce(submitted, SearchDebounceEvent.Submit)
        assertEquals(submitted, state)
    }

    // —— 边界拒绝态 ——

    @Test
    fun `tick negative elapsed rejected`() {
        val state = reduce(waitingOf("三国"), SearchDebounceEvent.Tick, -1L)
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.NegativeElapsed)
    }

    @Test
    fun `tick regressed below baseline rejected`() {
        val state = reduce(waitingOf("三国", elapsedMs = 200L), SearchDebounceEvent.Tick, 100L)
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.ElapsedRegressed)
    }

    @Test
    fun `zero window rejected as nonpositive`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Type("三国"), windowMs = 0L)
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.NonPositiveWindow)
    }

    @Test
    fun `negative window rejected as nonpositive`() {
        val state = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Tick, 50L, windowMs = -20L)
        assertTrue(rejectedReason(state) is SearchDebounceRejectReason.NonPositiveWindow)
    }

    @Test
    fun `rejected state absorbs further events`() {
        val rejected = reduce(SearchDebounceState.Idle, SearchDebounceEvent.Type(""))
        val state = reduce(rejected, SearchDebounceEvent.Type("三国"))
        assertEquals(rejected, state)
    }

    // —— 提交与到期同帧确定序 ——

    @Test
    fun `expiry then submit stays fired without double fire`() {
        val expired = reduce(waitingOf("三国", count = 2), SearchDebounceEvent.Tick, AT)
        assertTrue(expired is SearchDebounceState.Fired)
        val afterSubmit = reduce(expired, SearchDebounceEvent.Submit)
        assertEquals(expired, afterSubmit)
    }

    @Test
    fun `submit then tick stays submitted without resend`() {
        val submitted = reduce(waitingOf("三国", elapsedMs = 60L), SearchDebounceEvent.Submit)
        assertTrue(submitted is SearchDebounceState.Submitted)
        val afterTick = reduce(submitted, SearchDebounceEvent.Tick, AT + 200L)
        assertEquals(submitted, afterTick)
    }

    // —— 收口后另起一轮 ——

    @Test
    fun `type after fired starts fresh window count one`() {
        val fired = SearchDebounceState.Fired(text = "三国", mergedCount = 3)
        val state = reduce(fired, SearchDebounceEvent.Type("水浒"))
        assertTrue(state is SearchDebounceState.Waiting)
        val waiting = state as SearchDebounceState.Waiting
        assertEquals("水浒", waiting.text)
        assertEquals(1, waiting.mergedCount)
    }

    @Test
    fun `type after submitted starts fresh waiting`() {
        val submitted = SearchDebounceState.Submitted("三国")
        val state = reduce(submitted, SearchDebounceEvent.Type("水浒"))
        assertTrue(state is SearchDebounceState.Waiting)
        assertEquals("水浒", (state as SearchDebounceState.Waiting).text)
    }

    // —— 序列归约与常量 ——

    @Test
    fun `reduceAll merges two inputs and fires at threshold`() {
        val events = listOf(
            SearchDebounceEvent.Type("三"),
            SearchDebounceEvent.Type("三国"),
            SearchDebounceEvent.Tick,
        )
        val state = SearchDebounceJudger.reduceAll(
            SearchDebounceJudger.initial(),
            events,
            elapsedMs = AT,
        )
        assertTrue(state is SearchDebounceState.Fired)
        val fired = state as SearchDebounceState.Fired
        assertEquals("三国", fired.text)
        assertEquals(2, fired.mergedCount)
    }

    @Test
    fun `reduceAll empty sequence returns initial`() {
        val state = SearchDebounceJudger.reduceAll(SearchDebounceJudger.initial(), emptyList())
        assertTrue(state is SearchDebounceState.Idle)
    }

    @Test
    fun `default window policy constant is positive`() {
        assertTrue(SearchDebouncePolicy.WINDOW_MS > 0L)
        assertEquals(WINDOW, SearchDebouncePolicy.WINDOW_MS)
    }
}

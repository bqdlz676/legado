package io.legado.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB318 浏览器返回栈与外部跳转拦截单测（纯 JVM，只用 org.junit，不触 Android 运行时）。
 *
 * 覆盖口径：初始态、入栈压栈、连续重复去重、非连续回访、逐级返回、空栈关闭、
 * 栈深上限淘汰与临界、上限为 0、空白地址、外部协议拦截、白名单命中 / 未命中、
 * 拦截与拒绝均不改原栈。
 */
class BrowserBackstackResolverTest {

    private fun accepted(d: BrowserBackstackDecision): BrowserBackstackState {
        assertTrue("事件应被接受：$d", d is BrowserBackstackDecision.Accepted)
        return (d as BrowserBackstackDecision.Accepted).state
    }

    private fun rejected(
        d: BrowserBackstackDecision,
        reason: BrowserRejectReason,
    ): BrowserBackstackState {
        assertTrue("事件应被拒绝：$d", d is BrowserBackstackDecision.Rejected)
        val rejected = d as BrowserBackstackDecision.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    private fun intercepted(
        d: BrowserBackstackDecision,
        reason: BrowserInterceptReason,
    ): BrowserBackstackDecision.ExternalIntercepted {
        assertTrue("事件应被外部拦截：$d", d is BrowserBackstackDecision.ExternalIntercepted)
        val intercepted = d as BrowserBackstackDecision.ExternalIntercepted
        assertEquals(reason, intercepted.reason)
        return intercepted
    }

    private fun closed(d: BrowserBackstackDecision): BrowserBackstackState {
        assertTrue("事件应裁决关闭：$d", d is BrowserBackstackDecision.ClosedByBack)
        return (d as BrowserBackstackDecision.ClosedByBack).state
    }

    // ─────────────────────────── 初始态 ───────────────────────────

    @Test
    fun `initial state carries empty entries and empty whitelist`() {
        val state = BrowserBackstackState.Initial
        assertTrue(state.isEmpty)
        assertEquals(null, state.currentAddress)
        assertTrue(state.allowedHostSuffixes.isEmpty())
    }

    // ─────────────────────────── 入栈压栈 ───────────────────────────

    @Test
    fun `open address pushes entry onto stack`() {
        val state = accepted(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/page"),
                3,
            ),
        )
        assertEquals(listOf("https://a.example.com/page"), state.entries)
    }

    @Test
    fun `consecutive duplicate address is not pushed again`() {
        val first = accepted(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/first"),
                3,
            ),
        )
        val second = accepted(
            BrowserBackstackResolver.reduce(
                first,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/first"),
                3,
            ),
        )
        assertEquals(1, second.entries.size)
        assertEquals(listOf("https://a.example.com/first"), second.entries)
    }

    @Test
    fun `non consecutive revisit keeps both entries`() {
        var state = accepted(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/a"),
                3,
            ),
        )
        state = accepted(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/b"),
                3,
            ),
        )
        state = accepted(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/a"),
                3,
            ),
        )
        assertEquals(listOf("https://a.example.com/a", "https://a.example.com/b", "https://a.example.com/a"), state.entries)
    }

    // ─────────────────────────── 返回裁决 ───────────────────────────

    @Test
    fun `go back on single entry closes browser`() {
        val state = BrowserBackstackState(
            entries = listOf("https://a.example.com/only"),
            allowedHostSuffixes = emptySet(),
        )
        val after = closed(BrowserBackstackResolver.reduce(state, BrowserBackstackEvent.GoBack, 3))
        assertTrue(after.isEmpty)
    }

    @Test
    fun `go back from multi entry stack pops one level`() {
        val state = BrowserBackstackState(
            entries = listOf("https://a.example.com/a", "https://a.example.com/b"),
            allowedHostSuffixes = emptySet(),
        )
        val after = accepted(BrowserBackstackResolver.reduce(state, BrowserBackstackEvent.GoBack, 3))
        assertEquals(listOf("https://a.example.com/a"), after.entries)
    }

    @Test
    fun `go back on empty stack closes browser`() {
        val after = closed(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.GoBack,
                3,
            ),
        )
        assertTrue(after.isEmpty)
    }

    // ─────────────────────────── 栈深上限 ───────────────────────────

    @Test
    fun `push beyond depth limit evicts oldest entry`() {
        var state = BrowserBackstackState.Initial
        val addresses = listOf(
            "https://a.example.com/a",
            "https://a.example.com/b",
            "https://a.example.com/c",
        )
        for (address in addresses) {
            state = accepted(
                BrowserBackstackResolver.reduce(
                    state,
                    BrowserBackstackEvent.OpenAddress(address),
                    2,
                ),
            )
        }
        assertEquals(listOf("https://a.example.com/b", "https://a.example.com/c"), state.entries)
    }

    @Test
    fun `push at depth limit keeps all entries in order`() {
        var state = BrowserBackstackState.Initial
        val addresses = listOf(
            "https://a.example.com/a",
            "https://a.example.com/b",
            "https://a.example.com/c",
        )
        for (address in addresses) {
            state = accepted(
                BrowserBackstackResolver.reduce(
                    state,
                    BrowserBackstackEvent.OpenAddress(address),
                    3,
                ),
            )
        }
        assertEquals(addresses, state.entries)
    }

    @Test
    fun `depth limit zero rejects open address`() {
        val after = rejected(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/x"),
                0,
            ),
            BrowserRejectReason.STACK_DEPTH_LIMIT_INVALID,
        )
        assertTrue(after.isEmpty)
    }

    // ─────────────────────────── 空白地址 ───────────────────────────

    @Test
    fun `blank address rejected`() {
        val after = rejected(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress(""),
                3,
            ),
            BrowserRejectReason.ADDRESS_BLANK,
        )
        assertTrue(after.isEmpty)
    }

    @Test
    fun `whitespace only address rejected`() {
        val after = rejected(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("   \t "),
                3,
            ),
            BrowserRejectReason.ADDRESS_BLANK,
        )
        assertTrue(after.isEmpty)
    }

    // ─────────────────────────── 外部协议拦截 ───────────────────────────

    @Test
    fun `mailto scheme intercepted as external`() {
        val decision = BrowserBackstackResolver.reduce(
            BrowserBackstackState.Initial,
            BrowserBackstackEvent.OpenAddress("mailto:foo@example.com"),
            3,
        )
        val intercepted = intercepted(decision, BrowserInterceptReason.EXTERNAL_SCHEME)
        assertEquals("mailto:foo@example.com", intercepted.address)
        assertTrue(intercepted.state.isEmpty)
    }

    @Test
    fun `tel scheme intercepted as external`() {
        val decision = BrowserBackstackResolver.reduce(
            BrowserBackstackState.Initial,
            BrowserBackstackEvent.OpenAddress("tel:10086"),
            3,
        )
        intercepted(decision, BrowserInterceptReason.EXTERNAL_SCHEME)
    }

    @Test
    fun `javascript scheme intercepted as external`() {
        val decision = BrowserBackstackResolver.reduce(
            BrowserBackstackState.Initial,
            BrowserBackstackEvent.OpenAddress("javascript:void(0)"),
            3,
        )
        intercepted(decision, BrowserInterceptReason.EXTERNAL_SCHEME)
    }

    @Test
    fun `legado deep link scheme allowed internally`() {
        val state = accepted(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("legado://import?url=1"),
                3,
            ),
        )
        assertEquals(listOf("legado://import?url=1"), state.entries)
    }

    // ─────────────────────────── 域名白名单 ───────────────────────────

    @Test
    fun `non whitelisted https host intercepted`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com"),
        )
        val decision = BrowserBackstackResolver.reduce(
            state,
            BrowserBackstackEvent.OpenAddress("https://other.org/page"),
            3,
        )
        intercepted(decision, BrowserInterceptReason.DOMAIN_NOT_WHITELISTED)
    }

    @Test
    fun `whitelisted exact host allowed`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com"),
        )
        val after = accepted(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://example.com/home"),
                3,
            ),
        )
        assertEquals(1, after.entries.size)
    }

    @Test
    fun `whitelisted suffix subdomain allowed`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com"),
        )
        val after = accepted(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://shop.example.com/x"),
                3,
            ),
        )
        assertEquals(1, after.entries.size)
    }

    @Test
    fun `host resembling suffix but not subdomain blocked`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com"),
        )
        val decision = BrowserBackstackResolver.reduce(
            state,
            BrowserBackstackEvent.OpenAddress("https://evil-example.com/x"),
            3,
        )
        intercepted(decision, BrowserInterceptReason.DOMAIN_NOT_WHITELISTED)
    }

    @Test
    fun `empty whitelist allows any https host`() {
        val after = accepted(
            BrowserBackstackResolver.reduce(
                BrowserBackstackState.Initial,
                BrowserBackstackEvent.OpenAddress("https://freehost.org/path"),
                3,
            ),
        )
        assertEquals(listOf("https://freehost.org/path"), after.entries)
    }

    @Test
    fun `whitelist match ignores port`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com"),
        )
        val after = accepted(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://example.com:8080/p"),
                3,
            ),
        )
        assertEquals(1, after.entries.size)
    }

    // ─────────────────────────── 不改原栈 ───────────────────────────

    @Test
    fun `intercepted event leaves original stack unchanged`() {
        val state = BrowserBackstackState(
            entries = listOf("https://a.example.com/keep"),
            allowedHostSuffixes = emptySet(),
        )
        val decision = BrowserBackstackResolver.reduce(
            state,
            BrowserBackstackEvent.OpenAddress("mailto:foo@example.com"),
            3,
        )
        intercepted(decision, BrowserInterceptReason.EXTERNAL_SCHEME)
        assertEquals(listOf("https://a.example.com/keep"), state.entries)
    }

    @Test
    fun `rejected blank address leaves original stack unchanged`() {
        val state = BrowserBackstackState(
            entries = listOf("https://a.example.com/keep"),
            allowedHostSuffixes = emptySet(),
        )
        rejected(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("   "),
                3,
            ),
            BrowserRejectReason.ADDRESS_BLANK,
        )
        assertEquals(listOf("https://a.example.com/keep"), state.entries)
    }

    @Test
    fun `rejected limit zero leaves original stack unchanged`() {
        val state = BrowserBackstackState(
            entries = listOf("https://a.example.com/keep"),
            allowedHostSuffixes = emptySet(),
        )
        rejected(
            BrowserBackstackResolver.reduce(
                state,
                BrowserBackstackEvent.OpenAddress("https://a.example.com/new"),
                0,
            ),
            BrowserRejectReason.STACK_DEPTH_LIMIT_INVALID,
        )
        assertEquals(listOf("https://a.example.com/keep"), state.entries)
    }

    @Test
    fun `whitelist state carries configured suffixes`() {
        val state = BrowserBackstackState(
            entries = emptyList(),
            allowedHostSuffixes = setOf("example.com", "legado.cn"),
        )
        assertTrue(state.isEmpty)
        assertEquals(setOf("example.com", "legado.cn"), state.allowedHostSuffixes)
    }
}

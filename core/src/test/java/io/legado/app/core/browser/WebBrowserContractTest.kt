package io.legado.app.core.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-WEBVIEW-01 书源/帮助 WebView 紧凑菜单 + 离线错误页内核契约测试。
 *
 * 覆盖派单 §⑤ 全部断言：场景过滤、未知回落、单实例复用、拒绝预热、释放后重建、
 * 离线错误页可重试、加载失败不白屏、白名单拦截、retry 重载动作、空链接不崩、
 * kill switch 复位、未知动作不崩。纯 JVM，不接 Android 运行时。
 */
class WebBrowserContractTest {

    private val allowedPredicate: (String) -> Boolean = { true }
    private val deniedPredicate: (String) -> Boolean = { false }

    // ── 紧凑菜单模型 ────────────────────────────────────────────────────────

    @Test
    fun `source menu exposes all five compact items`() {
        val items = CompactWebMenuModel.itemsFor(WebMenuScene.SOURCE)
        assertEquals(5, items.size)
        assertEquals(
            listOf("menu_readmode", "menu_saveflow", "fitscreen", "fav", "copylink"),
            items.map { it.id },
        )
        // 每项必备五字段：id/title/enabled/active/actionKey，标题非空。
        assertTrue(items.all { it.title.isNotBlank() })
        assertTrue(items.all { it.enabled })
        assertTrue(items.all { it.actionKey.isNotBlank() })
    }

    @Test
    fun `help menu filters non-essential items`() {
        val items = CompactWebMenuModel.itemsFor(WebMenuScene.HELP)
        assertEquals(listOf("fitscreen", "copylink"), items.map { it.id })
        assertFalse(items.any { it.id == "menu_readmode" })
        assertFalse(items.any { it.id == "menu_saveflow" })
        assertFalse(items.any { it.id == "fav" })
    }

    @Test
    fun `unknown scene falls back to minimal non-empty menu`() {
        // null 场景、空串、未知键三条入口都必须回落最小菜单，不返回空列表。
        assertTrue(CompactWebMenuModel.itemsFor(null).isNotEmpty())
        assertTrue(CompactWebMenuModel.itemsFor("").isNotEmpty())
        assertTrue(CompactWebMenuModel.itemsFor("unknown_scene").isNotEmpty())

        val items = CompactWebMenuModel.itemsFor("unknown_scene")
        assertEquals(listOf("copylink"), items.map { it.id })
    }

    @Test
    fun `toggle active unknown id returns list unchanged`() {
        val items = CompactWebMenuModel.itemsFor(WebMenuScene.SOURCE)
        val toggled = CompactWebMenuModel.toggleActive(items, "no_such_id")
        assertEquals(items, toggled)
    }

    // ── 单实例复用策略 ────────────────────────────────────────────────────

    @Test
    fun `repeated acquire reuses single instance token`() {
        val policy = WebInstancePolicy()
        val first = policy.acquire()
        val second = policy.acquire()
        // 重复租用不新建第二实例：两次标记相同，状态保持 IN_USE。
        assertEquals(first, second)
        assertEquals(InstanceState.IN_USE, policy.state())
        assertEquals(first, policy.activeToken())
    }

    @Test
    fun `prewarm request is rejected and creates no pool`() {
        val policy = WebInstancePolicy()
        // 池不预热：任意数量预热请求都显式拒绝，不产生常驻实例。
        assertFalse(policy.prewarm(0))
        assertFalse(policy.prewarm(3))
        assertFalse(policy.prewarm(-1))
        assertEquals(InstanceState.IDLE, policy.state())
        assertNull(policy.activeToken())
    }

    @Test
    fun `rebuild after release reinstates single instance`() {
        val policy = WebInstancePolicy()
        val first = policy.acquire()
        policy.release()
        assertEquals(InstanceState.RELEASED, policy.state())

        val rebuilt = policy.acquire()
        // 释放后再租用：重建唯一个实例，标记更新；仍只有一个存活实例。
        assertTrue(rebuilt != first)
        assertEquals(rebuilt, policy.activeToken())
        assertEquals(InstanceState.IN_USE, policy.state())
    }

    @Test
    fun `rebuild advances instance sequence while reuse keeps same token`() {
        val policy = WebInstancePolicy()
        val first = policy.acquire()
        // 首次租用：序号 1，标记 web-instance-1。
        assertEquals("web-instance-1", first)
        // 重复租用：序号不递增，标记原样复用。
        assertEquals(first, policy.acquire())
        policy.release()
        val rebuilt = policy.acquire()
        // 释放后重建：序号递增到 2，新标记 web-instance-2。
        assertEquals("web-instance-2", rebuilt)
        assertEquals(InstanceState.IN_USE, policy.state())
    }

    @Test
    fun `reset to idle kill switch clears instance without crash`() {
        val policy = WebInstancePolicy()
        policy.acquire()
        policy.acquire()
        policy.resetToIdle()
        // kill switch：状态异常强制回 IDLE，清空存活标记，不残留第二实例。
        assertEquals(InstanceState.IDLE, policy.state())
        assertNull(policy.activeToken())
        // 复位后可正常再次租用唯一实例。
        val reacquired = policy.acquire()
        assertNotNull(reacquired)
        assertEquals(InstanceState.IN_USE, policy.state())
    }

    // ── 离线错误页与加载分类 ───────────────────────────────────────────────

    @Test
    fun `offline open shows retryable built-in error page`() {
        val outcome = WebLoadClassifier.classify(
            url = "https://example.com/source",
            offline = true,
            loadFailed = false,
            whitelist = allowedPredicate,
        )
        assertEquals(LoadOutcome.OFFLINE_ERROR, outcome.outcome)
        assertNotNull(outcome.errorPage)
        assertTrue(outcome.retryable)
        assertTrue(outcome.errorPage!!.retryAvailable)
        assertTrue(outcome.errorPage!!.backAvailable)
        // 错误页标题与原因非空白，不白屏。
        assertTrue(outcome.errorPage!!.title.isNotBlank())
        assertTrue(outcome.errorPage!!.reason.isNotBlank())
    }

    @Test
    fun `load failure shows error page instead of blank`() {
        val outcome = WebLoadClassifier.classify(
            url = "https://example.com/help",
            offline = false,
            loadFailed = true,
            whitelist = allowedPredicate,
        )
        assertEquals(LoadOutcome.FAILED, outcome.outcome)
        assertNotNull(outcome.errorPage)
        assertTrue(outcome.errorPage!!.title.isNotBlank())
        assertTrue(outcome.errorPage!!.reason.isNotBlank())
        assertTrue(outcome.retryable)
    }

    @Test
    fun `blocked url shows blocked error page not retryable`() {
        val outcome = WebLoadClassifier.classify(
            url = "https://evil.example.com/",
            offline = false,
            loadFailed = false,
            whitelist = deniedPredicate,
        )
        assertEquals(LoadOutcome.BLOCKED_ERROR, outcome.outcome)
        assertNotNull(outcome.errorPage)
        assertFalse(outcome.errorPage!!.retryAvailable)
        assertFalse(outcome.retryable)
        assertNull(outcome.errorPage!!.retryAction)
    }

    @Test
    fun `retry action carries original url and reload key`() {
        val page = OfflineErrorPageModel.offline("https://example.com/source")
        assertNotNull(page.retryAction)
        assertEquals("https://example.com/source", page.retryAction!!.url)
        assertEquals(ReloadAction.ACTION_RELOAD, page.retryAction!!.action)
    }

    @Test
    fun `blank or null url does not crash`() {
        // 空链接两条入口都不得抛异常，回落失败错误页，不白屏。
        val blank = WebLoadClassifier.classify(
            url = "   ",
            offline = false,
            loadFailed = false,
            whitelist = allowedPredicate,
        )
        assertEquals(LoadOutcome.FAILED, blank.outcome)
        assertNotNull(blank.errorPage)
        assertFalse(blank.retryable)

        val nullUrl = WebLoadClassifier.classify(
            url = null,
            offline = false,
            loadFailed = false,
            whitelist = allowedPredicate,
        )
        assertEquals(LoadOutcome.FAILED, nullUrl.outcome)
        assertNotNull(nullUrl.errorPage)
    }

    @Test
    fun `allowed url yields null error page`() {
        val outcome = WebLoadClassifier.classify(
            url = "https://example.com/source",
            offline = false,
            loadFailed = false,
            whitelist = allowedPredicate,
        )
        assertEquals(LoadOutcome.ALLOWED, outcome.outcome)
        assertNull(outcome.errorPage)
        assertEquals("allowed", outcome.reasonCode)
    }
}

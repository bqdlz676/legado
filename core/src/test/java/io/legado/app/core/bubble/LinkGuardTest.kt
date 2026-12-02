package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LinkGuard] 跳转前链接白名单与形态校验单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：http / https / mailto / tel 放行、未知协议与 javascript 拒绝、协议与主机大小写归一、
 * http/https 缺主机拒绝、空字节 / 超长 / 空串 / 纯空白拒绝、锚点 / 绝对路径 / 相对路径归类、
 * 幂等。每条用例标注「改坏哪条规则会让它红」。
 */
class LinkGuardTest {

    /** 取 Accepted 分支；非 Accepted 直接红，避免空断言冒充通过。 */
    private fun accepted(state: LinkGuardState): LinkGuardState.Accepted {
        assertTrue(state is LinkGuardState.Accepted)
        return state as LinkGuardState.Accepted
    }

    /** 取 Classified 分支；非该态直接红。 */
    private fun classified(state: LinkGuardState): LinkGuardState.Classified {
        assertTrue(state is LinkGuardState.Classified)
        return state as LinkGuardState.Classified
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(state: LinkGuardState): LinkGuardState.Rejected {
        assertTrue(state is LinkGuardState.Rejected)
        return state as LinkGuardState.Rejected
    }

    // ---- 白名单协议放行 ----

    @Test
    fun `https 带主机放行并携带归一主机`() {
        val state = LinkGuard.check("https://example.com/a")
        val ok = accepted(state)
        assertEquals("https", ok.scheme)
        assertEquals("example.com", ok.host)
        assertEquals("https://example.com/a", ok.model.original)
    }

    @Test
    fun `http 带主机放行`() {
        val state = LinkGuard.check("http://example.com/entry")
        val ok = accepted(state)
        assertEquals("http", ok.scheme)
        assertEquals("example.com", ok.host)
    }

    @Test
    fun `mailto 协议放行且无主机`() {
        val state = LinkGuard.check("mailto:reader@example.com")
        val ok = accepted(state)
        assertEquals("mailto", ok.scheme)
        assertNull(ok.host)
    }

    @Test
    fun `tel 协议放行且无主机`() {
        val state = LinkGuard.check("tel:10086")
        val ok = accepted(state)
        assertEquals("tel", ok.scheme)
        assertNull(ok.host)
    }

    // ---- 拒绝：协议越面 ----

    @Test
    fun `未知协议拒绝并带原因码`() {
        val state = LinkGuard.check("file:///sdcard/note.txt")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.SCHEME_NOT_ALLOWED, rej.reason)
        assertTrue(rej.message.isNotBlank())
        assertEquals("file:///sdcard/note.txt", rej.original)
    }

    @Test
    fun `javascript 危险协议拒绝不静默放行`() {
        val state = LinkGuard.check("javascript:alert(1)")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.SCHEME_NOT_ALLOWED, rej.reason)
        assertTrue(rej.message.contains("javascript"))
    }

    // ---- 归一 ----

    @Test
    fun `协议大写归一后放行`() {
        val state = LinkGuard.check("HTTPS://Example.com/A")
        val ok = accepted(state)
        assertEquals("https", ok.scheme)
        assertEquals("example.com", ok.host)
    }

    @Test
    fun `主机大小写归一为小写并剥离端口`() {
        val state = LinkGuard.check("https://Example.COM:8080/path")
        val ok = accepted(state)
        assertEquals("example.com", ok.host)
    }

    // ---- 拒绝：缺主机 ----

    @Test
    fun `https 缺主机拒绝`() {
        val state = LinkGuard.check("https:///path")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.HOST_MISSING, rej.reason)
    }

    @Test
    fun `http 空主机段拒绝`() {
        val state = LinkGuard.check("http://")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.HOST_MISSING, rej.reason)
    }

    // ---- 拒绝：畸形 / 超长 / 空输入 ----

    @Test
    fun `含空字节拒绝`() {
        val state = LinkGuard.check("https://example.com\u0000/path")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.CONTAINS_NULL_BYTE, rej.reason)
    }

    @Test
    fun `超长链接拒绝`() {
        val long = "x".repeat(LinkGuardBudget.MAX_URL_LENGTH + 1)
        val state = LinkGuard.check(long)
        val rej = rejected(state)
        assertEquals(LinkRejectReason.TOO_LONG, rej.reason)
        assertEquals(long, rej.original)
    }

    @Test
    fun `空串拒绝并带原因`() {
        val state = LinkGuard.check("")
        val rej = rejected(state)
        assertEquals(LinkRejectReason.EMPTY_INPUT, rej.reason)
        assertTrue(rej.message.isNotBlank())
        assertEquals("", rej.original)
    }

    @Test
    fun `纯空白拒绝`() {
        val state = LinkGuard.check("   ")
        assertEquals(LinkRejectReason.EMPTY_INPUT, rejected(state).reason)
    }

    // ---- 无协议归类 ----

    @Test
    fun `井号开头归入站内锚点`() {
        val state = LinkGuard.check("#section-3")
        val cls = classified(state)
        assertEquals(LinkCategory.ANCHOR, cls.category)
        assertNull(cls.model.scheme)
        assertNull(cls.model.host)
    }

    @Test
    fun `斜杠开头归入站点绝对路径`() {
        val state = LinkGuard.check("/chapter/3")
        val cls = classified(state)
        assertEquals(LinkCategory.ABSOLUTE_PATH, cls.category)
    }

    @Test
    fun `无协议无斜杠开头归入相对路径`() {
        val state = LinkGuard.check("chapter/3.html")
        val cls = classified(state)
        assertEquals(LinkCategory.RELATIVE_PATH, cls.category)
    }

    // ---- 幂等 ----

    @Test
    fun `同输入两次校验逐字段一致`() {
        val raw = "https://Example.com/a?x=1#frag"
        val first = LinkGuard.check(raw)
        val second = LinkGuard.check(raw)
        assertTrue(first == second)
        assertEquals("example.com", accepted(second).host)
    }

    @Test
    fun `归类输入两次结论一致`() {
        val raw = "#anchor-7"
        assertTrue(LinkGuard.check(raw) == LinkGuard.check(raw))
        assertEquals(LinkCategory.ANCHOR, classified(LinkGuard.check(raw)).category)
    }
}

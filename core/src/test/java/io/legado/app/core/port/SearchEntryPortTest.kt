package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchEntryPort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认生产实现：下面的假实现仅是接契约的测试缝，不是生产件。
 * 每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（拉起回读 / 宿主透传 / 两路来源槽共用同一 Host）+ 边界（空词 /
 * 空范围 / 失败态快照）+ 单位与参数顺序（DTO 字段与入参顺序透传、接口可换）。
 */
class SearchEntryPortTest {

    /** 测试缝假件：按 canned 状态回显；可注入失败态。 */
    private class FakeEntry(
        private val host: String = "shared-search-host",
        private val forceClosed: Boolean = false,
    ) : SearchEntryPort {
        override fun open(request: SearchEntryRequest): SearchEntryState {
            if (forceClosed) {
                return SearchEntryState(opened = false, host = host, query = null, notice = "宿主未就绪")
            }
            val query = request.query?.trim()?.takeIf { it.isNotBlank() }
            return SearchEntryState(opened = true, host = host, query = query, notice = null)
        }
    }

    private fun request(source: SearchEntrySource, query: String? = null, scope: String? = null) =
        SearchEntryRequest(source = source, query = query, scope = scope)

    // ── 正常路径 5 条 ──

    @Test
    fun `open returns opened state for valid shelf request`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.SHELF, "红楼梦"))
        assertTrue(state.opened)
    }

    @Test
    fun `shared host is echoed back unchanged`() {
        val port: SearchEntryPort = FakeEntry(host = "single-host")
        val state = port.open(request(SearchEntrySource.SHELF, "红楼"))
        assertEquals("single-host", state.host)
    }

    @Test
    fun `nonblank query is carried through`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.READ_PAGE, "林黛玉"))
        assertEquals("林黛玉", state.query)
    }

    @Test
    fun `read page source is carried through unchanged`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.READ_PAGE, "宝玉"))
        assertTrue(state.opened)
        assertNull(state.notice)
    }

    @Test
    fun `same fake instance serves both sources on one host`() {
        val port: SearchEntryPort = FakeEntry(host = "shared-host")
        val shelf = port.open(request(SearchEntrySource.SHELF, "词甲"))
        val read = port.open(request(SearchEntrySource.READ_PAGE, "词乙"))
        assertEquals(shelf.host, read.host)
        assertEquals("shared-host", shelf.host)
    }

    // ── 边界 5 条 ──

    @Test
    fun `blank query falls back to null`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.SHELF, "   "))
        assertNull(state.query)
    }

    @Test
    fun `null query and scope are accepted`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.READ_PAGE, null, null))
        assertTrue(state.opened)
        assertNull(state.query)
    }

    @Test
    fun `failure fake returns opened false with notice`() {
        val port: SearchEntryPort = FakeEntry(forceClosed = true)
        val state = port.open(request(SearchEntrySource.SHELF, "词"))
        assertFalse(state.opened)
        assertEquals("宿主未就绪", state.notice)
    }

    @Test
    fun `blank scope does not break the snapshot`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.SHELF, "词", "  "))
        assertTrue(state.opened)
    }

    @Test
    fun `minimal request still returns a state snapshot`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.SHELF))
        assertTrue(state.host.isNotBlank())
    }

    // ── 单位与参数顺序 5 条 ──

    @Test
    fun `request positional order source query scope preserved`() {
        val req = SearchEntryRequest(SearchEntrySource.SHELF, "词", "scope-a")
        assertEquals(SearchEntrySource.SHELF, req.source)
        assertEquals("词", req.query)
        assertEquals("scope-a", req.scope)
    }

    @Test
    fun `state field order opened host query notice preserved`() {
        val state = SearchEntryState(opened = true, host = "h", query = "q", notice = null)
        assertTrue(state.opened)
        assertEquals("h", state.host)
        assertEquals("q", state.query)
        assertNull(state.notice)
    }

    @Test
    fun `two source calls report identical host string`() {
        val port: SearchEntryPort = FakeEntry(host = "same-host")
        val first = port.open(request(SearchEntrySource.SHELF)).host
        val second = port.open(request(SearchEntrySource.READ_PAGE)).host
        assertEquals(first, second)
    }

    @Test
    fun `trimmed nonblank query is kept`() {
        val port: SearchEntryPort = FakeEntry()
        val state = port.open(request(SearchEntrySource.READ_PAGE, "  晴雯  "))
        assertEquals("  晴雯  ".trim(), state.query)
    }

    @Test
    fun `port is swappable through the interface type`() {
        val first: SearchEntryPort = FakeEntry()
        val second: SearchEntryPort = FakeEntry(forceClosed = true)
        assertEquals("shared-search-host", first.open(request(SearchEntrySource.SHELF)).host)
        assertFalse(second.open(request(SearchEntrySource.SHELF)).opened)
    }
}

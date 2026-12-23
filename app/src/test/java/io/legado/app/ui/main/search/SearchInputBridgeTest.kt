package io.legado.app.ui.main.search

import io.legado.app.core.host.searchinput.InputMark
import io.legado.app.core.host.searchinput.InputStage
import io.legado.app.core.host.searchinput.SearchInputHost
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 固定时钟桩：不读系统钟，回读同一时刻。 */
private class FixedClock(private val ms: Long) : ClockPort {
    override fun nowMillis(): Long = ms
}

/**
 * [SearchInputBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：外圈上限默认取 app 既有常量；空查询 / 组合态守卫口径与归约器既有口径对齐。
 * ② 确实走 core：事件经桥进入 core Host，stats 计数与回执标记可观测。
 * ③ 差异边界：超长文本按 core 内圈上限截断；空串 / 组合态提交被 core 驳回。
 */
class SearchInputBridgeTest {

    private fun bridge() = SearchInputBridge(FixedClock(1_000L))

    @Test
    fun `外圈上限默认对齐 app 既有查询与历史常量`() {
        val b = bridge()
        assertEquals(SearchTokens.QUERY_MAX_LEN, b.appQueryMaxLen())
        assertEquals(SearchTokens.HISTORY_LIMIT, b.appHistoryMax())
    }

    @Test
    fun `提交进入 core 后回执为已接受且历史置首`() {
        val b = bridge()
        b.type("  论语  ", composing = false)
        val mark = b.submit()
        assertEquals(InputMark.SUBMITTED, mark)
        assertTrue(b.stats().eventTotal >= 2)
        assertEquals("论语", b.history().first())
        assertEquals(InputStage.Ready, b.stage())
    }

    @Test
    fun `超长文本按 core 内圈上限截断到二百字符`() {
        val b = bridge()
        val long = "词".repeat(SearchInputHost.MAX_QUERY_LEN + 50)
        b.type(long, composing = false)
        assertEquals(SearchInputHost.MAX_QUERY_LEN, b.query().raw.length)
        assertEquals(InputMark.CLAMPED, b.lastMark())
    }

    @Test
    fun `空串提交被 core 驳回且历史不动`() {
        val b = bridge()
        b.type("   ", composing = false)
        val mark = b.submit()
        assertEquals(InputMark.REJECTED, mark)
        assertTrue(b.history().isEmpty())
        assertEquals(InputStage.Empty, b.stage())
    }

    @Test
    fun `组合态内提交被 core 驳回`() {
        val b = bridge()
        b.type("lun", composing = true)
        val mark = b.submit()
        assertEquals(InputMark.REJECTED, mark)
        assertNull(b.query().lastSubmitted)
    }
}

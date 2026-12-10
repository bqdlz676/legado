package io.legado.app.ui.main.search

import io.legado.app.core.host.searchsuggest.SuggestItem
import io.legado.app.core.host.searchsuggest.SuggestStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchSuggestBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：app 来源档位标记保留在条目上，不被 core 排序抹除。
 * ② 确实走 core：建议经桥进入 core Host，ordered / deprioritized 计数与四态可观测。
 * ③ 差异边界：非前缀条目兜底置后；超时保持 pending 并清条目；空关键词落 Empty。
 */
class SearchSuggestBridgeTest {

    private fun bridge() = SearchSuggestBridge()

    @Test
    fun `来源档位标记随条目保留不被排序抹除`() {
        val b = bridge()
        b.input("book")
        b.result(listOf(SuggestItem("book", "usage", 9)))
        assertEquals("usage", b.snapshot().items.first().source)
    }

    @Test
    fun `建议结果进入 core 后排序计数与降级态可观测`() {
        val b = bridge()
        b.input("book")
        b.result(
            listOf(
                SuggestItem("book", "usage", 9),
                SuggestItem("other", "seed", 5),
            ),
        )
        assertTrue(b.stats().ordered >= 1)
        assertEquals(1L, b.stats().deprioritized)
        assertEquals(SuggestStage.Degraded, b.stage())
    }

    @Test
    fun `超时保持 pending 且条目清空`() {
        val b = bridge()
        b.input("book")
        b.timeout()
        assertTrue(b.snapshot().pending)
        assertTrue(b.snapshot().items.isEmpty())
        assertEquals(1L, b.stats().timedOut)
    }

    @Test
    fun `空关键词落 Empty 态`() {
        val b = bridge()
        b.input("")
        assertEquals(SuggestStage.Empty, b.stage())
        assertTrue(b.snapshot().items.isEmpty())
    }
}

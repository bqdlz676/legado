package io.legado.app.ui.main.search

import io.legado.app.core.host.searchhint.HintCandidate
import io.legado.app.core.host.searchhint.HintStage
import io.legado.app.core.host.searchhint.HintTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SearchHintBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：截断上限默认取 app 既有热门档常量。
 * ② 确实走 core：候选经桥进入 core Host，档位 / 排序计数与四态可观测。
 * ③ 差异边界：超上限条目逐条计 dropped；未命中候选不进上屏；数据缺失落 Failed。
 */
class SearchHintBridgeTest {

    private fun bridge() = SearchHintBridge()

    @Test
    fun `截断上限默认对齐 app 既有热门档常量`() {
        val b = bridge()
        assertEquals(SearchTokens.HOT_LIMIT, b.maxResults())
    }

    @Test
    fun `候选进入 core 后前缀档位与上屏序列可观测`() {
        val b = bridge()
        b.input("论")
        b.result(listOf(HintCandidate("论语", "ly", "usage")))
        assertEquals(1, b.ranked().size)
        assertEquals(HintTier.PREFIX, b.ranked().first().tier)
        assertEquals(HintStage.Ready, b.stage())
    }

    @Test
    fun `超出截断上限的命中条目计 dropped`() {
        val b = bridge()
        b.input("论")
        val candidates = List(SearchTokens.HOT_LIMIT + 3) { HintCandidate("论语$it", "ly", "usage") }
        b.result(candidates)
        assertEquals(3L, b.stats().droppedTail)
        assertEquals(SearchTokens.HOT_LIMIT, b.ranked().size)
    }

    @Test
    fun `未命中候选不进上屏清单`() {
        val b = bridge()
        b.input("论")
        b.result(listOf(HintCandidate("孟子", "mz", "seed")))
        assertTrue(b.ranked().isEmpty())
    }

    @Test
    fun `数据缺失回执进入 Failed 态`() {
        val b = bridge()
        b.failure("no-source")
        assertEquals(HintStage.Failed, b.stage())
    }
}

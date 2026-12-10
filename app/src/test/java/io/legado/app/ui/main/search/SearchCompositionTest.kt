package io.legado.app.ui.main.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组词闸门纯函数用例：每条「输入 → 期望」，供独立复核逐条打勾。
 */
class SearchCompositionTest {

    @Test
    fun `组词中一律不发自动检索`() {
        assertFalse(SearchComposition.shouldAutoSearch(true, "sh", "", 10_000))
        // 哪怕词已经和上次不同、时间也够久，组词中依然不发（候选字母不算意图）
        assertFalse(SearchComposition.shouldAutoSearch(true, "shizhuan", "书", 10_000))
    }

    @Test
    fun `组词结束且窗口足够才发`() {
        assertTrue(SearchComposition.shouldAutoSearch(false, "史传", "", 300))
        assertFalse(SearchComposition.shouldAutoSearch(false, "史传", "", 299))
    }

    @Test
    fun `组词结束但同词不重发`() {
        assertFalse(SearchComposition.shouldAutoSearch(false, "史传", "史传", 10_000))
    }

    @Test
    fun `组词结束但空词不发`() {
        assertFalse(SearchComposition.shouldAutoSearch(false, "", "", 10_000))
        assertFalse(SearchComposition.shouldAutoSearch(false, "   ", "", 10_000))
    }

    @Test
    fun `只有从组词态退出才要求重新起算窗口`() {
        assertTrue(SearchComposition.restartWindowOnCompositionEnd(true, false))
        assertFalse(SearchComposition.restartWindowOnCompositionEnd(false, false))
        assertFalse(SearchComposition.restartWindowOnCompositionEnd(true, true))
        assertFalse(SearchComposition.restartWindowOnCompositionEnd(false, true))
    }
}

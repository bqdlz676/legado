package io.legado.app.ui.main.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 输入即查去抖判定单测（U8，纯 JVM）。
 *
 * 对应切片-13「输入时下方渐显结果列表」：不发空词、不重发同词、窗口内连打只发末次。
 */
class SearchDebounceTest {

    private val window = SearchTokens.QUERY_DEBOUNCE_MS

    @Test
    fun `空词与纯空白不触发检索`() {
        assertFalse(SearchDebounce.shouldFire("", "", window))
        assertFalse(SearchDebounce.shouldFire("   ", "", window))
    }

    @Test
    fun `首次输入停手满窗即触发`() {
        assertTrue(SearchDebounce.shouldFire("史记", "", window))
        assertTrue(SearchDebounce.shouldFire("史", "", window))
    }

    @Test
    fun `同一词已经自动检索过就不再重发`() {
        assertFalse(SearchDebounce.shouldFire("史记", "史记", window))
        // 归一化后等价（多打一个空格）同样不重发。
        assertFalse(SearchDebounce.shouldFire("  史记  ", "史记", window))
    }

    @Test
    fun `窗口内连打不触发，满窗后触发`() {
        assertFalse(SearchDebounce.shouldFire("史记", "", window - 1))
        assertTrue(SearchDebounce.shouldFire("史记", "", window))
    }

    @Test
    fun `改词后即使窗口内也允许触发（画面层计时器已重启）`() {
        assertFalse(SearchDebounce.shouldFire("史记", "史记", window + 1))
        assertTrue(SearchDebounce.shouldFire("史记项羽", "史记", window))
    }
}

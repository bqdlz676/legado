package io.legado.app.core.robust

import io.legado.app.core.robust.EmptyDataFallback.Companion.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空数据三态：验的是「三态互斥」与「非法输入不抛异常」。
 * 为什么这些断言值得写：空白页是用户最常见的「以为坏了」，三态一旦串味，界面就会撒谎。
 */
class EmptyDataFallbackTest {

    @Test
    fun `加载中压过失败_重试瞬间不弹错误`() {
        val state = resolve(loading = true, error = "超时", count = 0)
        assertEquals(EmptyDataFallback.Loading, state)
    }

    @Test
    fun `失败带可读原因且默认可重试`() {
        val state = resolve(loading = false, error = "网络不可用", count = 0)
        assertTrue(state is EmptyDataFallback.Failed)
        state as EmptyDataFallback.Failed
        assertEquals("网络不可用", state.reason)
        assertTrue(state.retryable)
    }

    @Test
    fun `空原因按默认失败文案而不是当成功`() {
        val state = resolve(loading = false, error = "   ", count = 0)
        assertTrue(state is EmptyDataFallback.Failed)
        assertEquals(EmptyDataFallback.DEFAULT_FAIL_REASON, (state as EmptyDataFallback.Failed).reason)
    }

    @Test
    fun `空态标题与提示为空白时回落默认值`() {
        val state = resolve(loading = false, error = null, count = 0, emptyTitle = " ", emptyHint = "")
        state as EmptyDataFallback.Empty
        assertEquals(EmptyDataFallback.DEFAULT_EMPTY_TITLE, state.title)
        assertEquals(EmptyDataFallback.DEFAULT_EMPTY_HINT, state.hint)
    }

    @Test
    fun `负数条数按零处理走空态而不是有数据`() {
        val state = resolve(loading = false, error = null, count = -7)
        assertEquals(EmptyDataFallback.Empty(EmptyDataFallback.DEFAULT_EMPTY_TITLE, EmptyDataFallback.DEFAULT_EMPTY_HINT), state)
    }

    @Test
    fun `有数据时给条数`() {
        val state = resolve(loading = false, error = null, count = 12)
        assertEquals(EmptyDataFallback.Data(12), state)
    }
}

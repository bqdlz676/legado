package io.legado.app.ui2.sourcepage

import io.legado.app.ui2.sourcepage.state.SourceItemUi
import io.legado.app.ui2.sourcepage.state.SourceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 书源页四态 headline / canRetry 与条目相对时间文案；纯 JVM 单测，不碰 Compose。 */
class SourceStateTest {

    private val nowMs = 1_000_000_000_000L

    private fun item(lastCheckMs: Long, enabled: Boolean = true) =
        SourceItemUi(id = "1", name = "示例源", url = "https://example.com/a", group = "网文", enabled = enabled, lastCheckMs = lastCheckMs)

    @Test
    fun `loading headline and no retry`() {
        assertEquals("正在载入书源", SourceUiState.Loading.headline())
        assertFalse(SourceUiState.Loading.canRetry())
    }

    @Test
    fun `ready headline counts sources`() {
        val state = SourceUiState.Ready(listOf(item(nowMs), item(nowMs), item(nowMs)))
        assertEquals("共 3 条书源", state.headline())
        assertFalse(state.canRetry())
    }

    @Test
    fun `ready empty list headline zero`() {
        val state = SourceUiState.Ready(emptyList())
        assertEquals("共 0 条书源", state.headline())
        assertFalse(state.canRetry())
    }

    @Test
    fun `empty default reason asks import and retriable`() {
        val state = SourceUiState.Empty("")
        assertEquals("还没导入书源", state.headline())
        assertTrue(state.canRetry())
    }

    @Test
    fun `empty disabled reason headline`() {
        val state = SourceUiState.Empty("全部停用")
        assertEquals("全部书源已停用", state.headline())
        assertTrue(state.canRetry())
    }

    @Test
    fun `empty search reason headline`() {
        val state = SourceUiState.Empty("搜索无结果")
        assertEquals("搜索结果为空", state.headline())
        assertTrue(state.canRetry())
    }

    @Test
    fun `failed headline passes message`() {
        val state = SourceUiState.Failed("网络超时")
        assertEquals("网络超时", state.headline())
        assertTrue(state.canRetry())
    }

    @Test
    fun `failed blank message falls back`() {
        val state = SourceUiState.Failed("   ")
        assertEquals("书源载入失败", state.headline())
        assertTrue(state.canRetry())
    }

    @Test
    fun `status text never checked zero`() {
        assertEquals("尚未检查", item(0L).statusText(nowMs))
    }

    @Test
    fun `status text never checked negative`() {
        assertEquals("尚未检查", item(-5L).statusText(nowMs))
    }

    @Test
    fun `status text just now within minute`() {
        assertEquals("刚刚", item(nowMs - 30_000L).statusText(nowMs))
    }

    @Test
    fun `status text minutes ago`() {
        assertEquals("5 分钟前", item(nowMs - 5 * 60_000L).statusText(nowMs))
    }

    @Test
    fun `status text hours ago`() {
        assertEquals("3 小时前", item(nowMs - 3 * 3_600_000L).statusText(nowMs))
    }

    @Test
    fun `status text days ago`() {
        assertEquals("2 天前", item(nowMs - 2 * 86_400_000L).statusText(nowMs))
    }

    @Test
    fun `status text long ago beyond week`() {
        assertEquals("较久以前", item(nowMs - 10 * 86_400_000L).statusText(nowMs))
    }

    @Test
    fun `status text clock skew falls back just now`() {
        assertEquals("刚刚", item(nowMs + 60_000L).statusText(nowMs))
    }
}

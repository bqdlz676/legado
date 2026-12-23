package io.legado.app.ui.book.source.manage

import io.legado.app.data.entities.BookSourcePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书源管理空态档位纯推导断言。
 * 优先级口径：错误 > 离线 > 检索无果 > 空库（见 SourceManageUiState.emptySlot）。
 * 纯 JVM 构造状态，不碰网络 / ViewModel / Compose。
 */
class SourceManageEmptySlotTest {

    @Test
    fun `error 态压过离线态`() {
        val state = SourceManageUiState(error = "载入失败", offline = true, query = "kw")
        assertEquals(SourceManageEmptySlot.ERROR, state.emptySlot)
    }

    @Test
    fun `离线态优先于检索无果`() {
        val state = SourceManageUiState(error = null, offline = true, query = "kw")
        assertEquals(SourceManageEmptySlot.OFFLINE, state.emptySlot)
    }

    @Test
    fun `在线有检索词无命中归无果档`() {
        val state = SourceManageUiState(error = null, offline = false, query = "kw")
        assertEquals(SourceManageEmptySlot.QUERY_EMPTY, state.emptySlot)
    }

    @Test
    fun `在线空检索词归空库档`() {
        val state = SourceManageUiState(error = null, offline = false, query = "")
        assertEquals(SourceManageEmptySlot.ALL_EMPTY, state.emptySlot)
    }

    @Test
    fun `离线空检索词仍归离线档`() {
        val state = SourceManageUiState(error = null, offline = true, query = "")
        assertEquals(SourceManageEmptySlot.OFFLINE, state.emptySlot)
    }

    @Test
    fun `离线且有缓存条目出离线提示条`() {
        val state = SourceManageUiState(
            offline = true,
            items = listOf(BookSourcePart(bookSourceUrl = "s1")),
        )
        assertTrue(state.showOfflineBanner)
    }

    @Test
    fun `离线但列表为空不出提示条仍走整页离线档`() {
        val state = SourceManageUiState(offline = true, items = emptyList())
        assertFalse(state.showOfflineBanner)
        assertEquals(SourceManageEmptySlot.OFFLINE, state.emptySlot)
    }

    @Test
    fun `在线有缓存条目不出提示条`() {
        val state = SourceManageUiState(
            offline = false,
            items = listOf(BookSourcePart(bookSourceUrl = "s1")),
        )
        assertFalse(state.showOfflineBanner)
    }
}

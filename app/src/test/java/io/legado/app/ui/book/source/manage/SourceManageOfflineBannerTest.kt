package io.legado.app.ui.book.source.manage

import io.legado.app.data.entities.BookSourcePart
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书源管理离线轻提示条四态纯判定断言。
 *
 * 口径见 [shouldShowOfflineBanner]：
 *  - 有网 + 非空 → 不显示；
 *  - 离线 + 非空 → 显示；
 *  - 离线 + 筛选后为空 → 空态优先，横幅让位；
 *  - 无数据 → 空态，不出横幅。
 *
 * 纯 JVM 构造状态，不碰网络 / ViewModel / Compose；判定函数与 UI 渲染解耦。
 */
class SourceManageOfflineBannerTest {

    @Test
    fun `online with non-empty list does not show offline banner`() {
        assertFalse(
            shouldShowOfflineBanner(isOffline = false, listNonEmpty = true, filteredEmpty = false),
        )
    }

    @Test
    fun `offline with non-empty list shows offline banner`() {
        assertTrue(
            shouldShowOfflineBanner(isOffline = true, listNonEmpty = true, filteredEmpty = false),
        )
    }

    @Test
    fun `offline filtered-empty list keeps empty state and suppresses banner`() {
        assertFalse(
            shouldShowOfflineBanner(isOffline = true, listNonEmpty = true, filteredEmpty = true),
        )
    }

    @Test
    fun `no data shows empty state without offline banner`() {
        assertFalse(
            shouldShowOfflineBanner(isOffline = true, listNonEmpty = false, filteredEmpty = false),
        )
    }

    @Test
    fun `state property delegates to the pure four-state judgment`() {
        val nonEmptyOffline = SourceManageUiState(
            offline = true,
            items = listOf(BookSourcePart(bookSourceUrl = "s1")),
        )
        assertTrue(nonEmptyOffline.showOfflineBanner)

        val filteredEmptyOffline = SourceManageUiState(
            offline = true,
            query = "no-match-keyword",
            items = emptyList(),
        )
        assertFalse(filteredEmptyOffline.showOfflineBanner)
        assertTrue(filteredEmptyOffline.emptySlot == SourceManageEmptySlot.OFFLINE)

        val noDataOffline = SourceManageUiState(offline = true, items = emptyList())
        assertFalse(noDataOffline.showOfflineBanner)

        val onlineNonEmpty = SourceManageUiState(
            offline = false,
            items = listOf(BookSourcePart(bookSourceUrl = "s2")),
        )
        assertFalse(onlineNonEmpty.showOfflineBanner)
    }
}

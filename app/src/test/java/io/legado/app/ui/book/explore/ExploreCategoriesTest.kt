package io.legado.app.ui.book.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExploreCategoriesTest {
    @Test
    fun `rows preserve every category in order with at most three balanced rows`() {
        for (count in 0..150) {
            val categories = (0 until count).toList()
            val rows = splitExploreCategoryRows(categories)
            assertEquals(categories, rows.flatten())
            assertTrue(rows.size <= 3)
            assertTrue(rows.all { it.isNotEmpty() })
            if (rows.isNotEmpty()) {
                assertTrue(rows.maxOf { it.size } - rows.minOf { it.size } <= 1)
            }
        }
        assertEquals(listOf(8, 7, 7), splitExploreCategoryRows((0 until 22).toList()).map { it.size })
    }

    @Test
    fun `switching category invalidates both stale success and stale failure`() {
        val state = ExplorePaginationState()
        val oldRequest = state.startNextPage()
        assertTrue(state.isLoading)
        state.skipTo(1)
        assertFalse(state.isLoading)
        val newRequest = state.startNextPage()
        assertFalse(state.complete(oldRequest))
        assertFalse(state.fail(oldRequest))
        assertTrue(state.isActive(newRequest))
        assertTrue(state.complete(newRequest))
        assertEquals(2, state.nextPage)
    }

    @Test
    fun `preference is global default off and old backups reset missing key`() {
        val config = source("help/config/AppConfig.kt")
        assertTrue(config.contains("getPrefBoolean(PreferKey.showExploreCategories, false)"))
        val restore = source("help/storage/Restore.kt")
        assertTrue(restore.contains("if (PreferKey.showExploreCategories !in map)"))
        assertTrue(restore.contains("edit.putBoolean(PreferKey.showExploreCategories, false)"))
        assertFalse(source("help/storage/BackupConfig.kt").contains("PreferKey.showExploreCategories"))
    }

    @Test
    fun `recreation preserves selected category instead of reinitializing intent`() {
        val model = source("ui/book/explore/ExploreShowViewModel.kt")
        assertTrue(model.contains("if (initialized) return"))
        assertTrue(model.contains("savedState?.getString(\"exploreUrl\")"))
        assertTrue(model.contains("outState.putString(\"exploreUrl\", it.url)"))
        assertTrue(model.contains("outState.putInt(\"explorePage\", pageLiveData.value ?: firstLoadedPage)"))
        assertFalse(model.contains("addBooksData"))
    }

    @Test
    fun `category rows stay compact and top scroll restores first page indicator`() {
        val activity = source("ui/book/explore/ExploreShowActivity.kt")
        val screen = source("ui/book/explore/ExploreShowScreen.kt")
        // 跟名式：旧 TabLayout 的 40dp 最小高度 / 12dp 横向内边距，迁 Compose 后落在 chips 样式上，
        // 数值与触达口径不变。
        assertTrue(screen.contains("height(40.dp)"))
        assertTrue(screen.contains("padding(horizontal = 12.dp, vertical = 6.dp)"))
        // 跟名式：旧 clearCategorySelection() + isSelected/isActivated 复位 + tab.select() 的单选
        // 语义，迁 Compose 后由 `category == selectedCategory` 的等式派生承担：同一时刻只有一项选中。
        assertTrue(screen.contains("selected = category == selectedCategory"))
        assertTrue(activity.contains("selectedCategoryState = viewModel.categoryData.value"))
        assertTrue(activity.contains("category != viewModel.categoryData.value"))
        // 分类 chips 必须书卷列表之上（旧 Y 坐标顺序的 Compose 等价事实：Column 内先 chips 后列表）。
        assertTrue(screen.indexOf("CategoryChips(") < screen.indexOf("LazyColumn("))
        assertTrue(activity.contains("viewModel.showPage(1)"))
        assertTrue(source("ui/book/explore/ExploreShowViewModel.kt").contains("fun showPage(page: Int)"))
    }

    @Test
    fun `categories wait for the initial explore request`() {
        val model = source("ui/book/explore/ExploreShowViewModel.kt")
        assertTrue(model.contains("categoriesPending = true"))
        assertTrue(model.contains("loadCategories { explore() }"))
        assertTrue(model.contains("showExploreCategories"))
        assertTrue(model.indexOf("finishExplore()") < model.indexOf("fun getLoadedBooks()"))
        assertTrue(model.indexOf("if (paginationState.isLoading)") < model.indexOf("categoriesPending = true"))
        assertEquals(2, model.split(".onFinally { finishExplore() }").size - 1)
    }

    @Test
    fun `only the discovery entry enables category controls`() {
        assertTrue(source("ui/main/explore/ExploreFragment.kt")
            .contains("putExtra(\"showExploreCategories\", true)"))
        assertFalse(source("ui/rss/read/RssJsExtensions.kt")
            .contains("putExtra(\"showExploreCategories\", true)"))
    }

    private fun source(path: String): String = sequenceOf(
        File("src/main/java/io/legado/app/$path"),
        File("app/src/main/java/io/legado/app/$path"),
    ).first { it.isFile }.readText().replace("\r\n", "\n")
}

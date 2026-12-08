package io.legado.app.ui.book.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 发现页分页状态机单测（纯 JVM）：翻页请求作废、选定页推进、顶部回填不带动底部页码；
 * 另回证 Activity 源码里跳页 / 顶部停载 / 底部加载 / 清表 / 重刷的接线顺序。
 */
class ExplorePaginationStateTest {

    @Test
    fun `skip invalidates old request and selected page advances`() {
        val state = ExplorePaginationState()
        val firstPage = state.startNextPage()

        assertEquals(true, state.skipTo(10))
        val selectedPage = state.startNextPage()

        assertFalse(state.complete(firstPage))
        assertEquals(10, state.nextPage)
        assertEquals(true, state.complete(selectedPage))
        assertEquals(11, state.nextPage)
    }

    @Test
    fun `top page result does not advance bottom pagination`() {
        val state = ExplorePaginationState()
        state.skipTo(10)
        assertEquals(true, state.complete(state.startNextPage()))

        assertEquals(true, state.complete(state.startPage(9)!!))

        assertEquals(11, state.nextPage)
    }

    @Test
    fun `page picker starts selected page explicitly`() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/explore/ExploreShowActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val skip = source.indexOf("viewModel.skipPage(it)")
        val stopTop = source.indexOf("loadMoreViewTop.stopLoad()", skip)
        val startBottom = source.indexOf("loadMoreView.hasMore()", stopTop)
        val clear = source.indexOf("adapter.clearItems()", startBottom)
        val explore = source.indexOf("viewModel.explore()", clear)

        assertTrue(skip >= 0)
        assertTrue(stopTop > skip)
        assertTrue(startBottom > stopTop)
        assertTrue(clear > startBottom)
        assertTrue(explore > clear)
        assertFalse(source.contains("if (!loadMoreView.hasMore)"))
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?: error("Missing project file: $pathInApp")
}

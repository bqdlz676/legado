package io.legado.app.ui.book.read.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-261 [ShareCardStore] 纯 JVM 单测：无文本禁用、导出进度、失败原因与重试、
 * 复制副作用登记。
 */
class ShareCardHostTest {

    @Test
    fun `初始为无数据态 入口禁用 无导出路径`() {
        val store = ShareCardStore()

        assertTrue(store.state.isNoData)
        assertFalse(store.state.entryEnabled)
        assertNull(store.state.exportPath)
    }

    @Test
    fun `挂载选中文本后进入可分享态`() {
        val store = ShareCardStore()

        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.BOOKMARK)

        assertTrue(store.state.entryEnabled)
        assertEquals("青山遮不住", store.state.quote)
        assertEquals("稼轩词", store.state.bookTitle)
        assertEquals("菩萨蛮", store.state.chapter)
        assertEquals(ShareCardLayout.BOOKMARK, store.state.layout)
    }

    @Test
    fun `空白摘录仍判无数据态 入口禁用`() {
        val store = ShareCardStore()

        store.attach("   ", "书名", "章节", ShareCardLayout.INLINE)

        assertTrue(store.state.isNoData)
        assertFalse(store.state.entryEnabled)
    }

    @Test
    fun `导出请求进入导出中态 进度归零并登记副作用`() {
        val exports = mutableListOf<Unit>()
        val store = ShareCardStore(onExportRequested = { exports += Unit })
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)

        store.export()

        assertTrue(store.state.busy)
        assertEquals(0f, store.state.progress, 0.0001f)
        assertEquals(1, exports.size)
    }

    @Test
    fun `无文本时导出不发副作用`() {
        val exports = mutableListOf<Unit>()
        val store = ShareCardStore(onExportRequested = { exports += Unit })

        store.export()

        assertEquals(emptyList<Unit>(), exports)
        assertFalse(store.state.busy)
    }

    @Test
    fun `导出中重复导出被拒绝 不重入`() {
        val exports = mutableListOf<Unit>()
        val store = ShareCardStore(onExportRequested = { exports += Unit })
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)

        store.export()
        store.export()

        assertEquals(1, exports.size)
        assertTrue(store.state.busy)
    }

    @Test
    fun `导出成功落地路径 退出加载态 进度满格`() {
        val store = ShareCardStore()
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)
        store.export()

        store.onExportSucceeded("/out/quote.png")

        assertFalse(store.state.busy)
        assertEquals(1f, store.state.progress, 0.0001f)
        assertEquals("/out/quote.png", store.state.exportPath)
        assertNull(store.state.error)
    }

    @Test
    fun `导出失败携带明确原因 摘录与版式保留`() {
        val store = ShareCardStore()
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.BOOKMARK)
        store.export()

        store.onExportFailed("无存储权限")

        assertTrue(store.state.isFailure)
        assertEquals("无存储权限", store.state.error)
        assertEquals("青山遮不住", store.state.quote)
        assertEquals(ShareCardLayout.BOOKMARK, store.state.layout)
    }

    @Test
    fun `失败原因空白兜底为固定文案`() {
        val store = ShareCardStore()
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)

        store.onExportFailed("")

        assertEquals("导出失败", store.state.error)
    }

    @Test
    fun `失败后重试重新登记导出副作用`() {
        val exports = mutableListOf<Unit>()
        val store = ShareCardStore(onExportRequested = { exports += Unit })
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)
        store.export()
        store.onExportFailed("无存储权限")

        store.retry()

        assertEquals(2, exports.size)
        assertTrue(store.state.busy)
        assertNull(store.state.error)
    }

    @Test
    fun `非失败态重试不重复发起导出`() {
        val exports = mutableListOf<Unit>()
        val store = ShareCardStore(onExportRequested = { exports += Unit })
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)

        store.retry()

        assertEquals(emptyList<Unit>(), exports)
    }

    @Test
    fun `复制请求登记复制副作用`() {
        val copies = mutableListOf<Unit>()
        val store = ShareCardStore(onCopyRequested = { copies += Unit })
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.INLINE)

        store.copy()

        assertEquals(1, copies.size)
    }

    @Test
    fun `无文本时复制不发副作用`() {
        val copies = mutableListOf<Unit>()
        val store = ShareCardStore(onCopyRequested = { copies += Unit })

        store.copy()

        assertEquals(emptyList<Unit>(), copies)
    }

    @Test
    fun `导出进度推进被夹在0到1之间`() {
        val store = ShareCardStore()
        store.attach("青山遮不住", "稼轩词", "菩萨蛮", ShareCardLayout.QUOTE_CARD)

        store.onExportProgress(1.5f)
        assertEquals(1f, store.state.progress, 0.0001f)

        store.onExportProgress(-0.2f)
        assertEquals(0f, store.state.progress, 0.0001f)
    }

    @Test
    fun `State 不可变 copy 不改写原对象`() {
        val original = ShareCardState("摘句", "书名", "章节", ShareCardLayout.QUOTE_CARD, null)
        val copied = original.copy(busy = true, error = "e")

        assertFalse(original.busy)
        assertNull(original.error)
        assertTrue(copied.busy)
        assertEquals("e", copied.error)
    }
}

package io.legado.app.ui.book.read.ink

import io.legado.app.ui.card.ShareBg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分享卡预览半屏状态机纯逻辑单测（patch218）：不触 Android / Compose 图层，只验状态迁移。
 */
class D20SharePreviewStateTest {

    private fun params(
        text: String = "文段",
        bookName: String = "书名",
        date: String = "2026-12-10",
    ) = ShareCardParams(
        text = text,
        source = "作者 · $bookName",
        vertical = false,
        bg = ShareBg.Paper,
        sheetName = bookName,
        date = date,
    )

    @Test
    fun `无选中段打开保持关闭不产出空卡`() {
        val state = D20SharePreviewState()
        state.open(null)
        assertFalse(state.visible)
        assertNull(state.params)
        assertNull(state.exportRequest())
        assertEquals(D20SharePreviewStatus.CLOSED, state.status)
    }

    @Test
    fun `入参就绪进入可预览可导出态`() {
        val state = D20SharePreviewState()
        state.open(params(bookName = "落文集"))
        assertTrue(state.visible)
        assertTrue(state.canExport)
        assertEquals(D20SharePreviewStatus.READY, state.status)

        val request = state.exportRequest()
        assertEquals("落文集", request?.bookName)
        assertEquals("2026-12-10", request?.date)
        assertEquals("落文集_2026-12-10.png", request?.fileName)
    }

    @Test
    fun `导出中防重入重复发起返回空`() {
        val state = D20SharePreviewState()
        state.open(params())
        val first = state.beginExport()
        assertTrue(first != null)
        assertEquals(D20SharePreviewStatus.EXPORTING, state.status)
        assertFalse(state.canExport)
        assertNull(state.beginExport())
    }

    @Test
    fun `成功回执挂已导出失败回执清空可重试`() {
        val state = D20SharePreviewState()
        state.open(params())
        state.beginExport()
        state.onExportResult("content://downloads/落文卡片/书名_2026-12-10.png")
        assertEquals(D20SharePreviewStatus.EXPORTED, state.status)
        assertEquals("content://downloads/落文卡片/书名_2026-12-10.png", state.exportedUri)
        assertFalse(state.canExport)

        val retry = D20SharePreviewState()
        retry.open(params())
        retry.beginExport()
        retry.onExportResult(null)
        assertEquals(D20SharePreviewStatus.FAILED, retry.status)
        assertNull(retry.exportedUri)
        assertTrue(retry.canExport)

        val blank = D20SharePreviewState()
        blank.open(params())
        blank.beginExport()
        blank.onExportResult("   ")
        assertEquals(D20SharePreviewStatus.FAILED, blank.status)
    }

    @Test
    fun `关闭清空快照与回执`() {
        val state = D20SharePreviewState()
        state.open(params())
        state.beginExport()
        state.onExportResult("content://x")
        state.dismiss()
        assertFalse(state.visible)
        assertNull(state.params)
        assertNull(state.exportedUri)
        assertEquals(D20SharePreviewStatus.CLOSED, state.status)
    }
}

package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.ShareCardLayout
import io.legado.app.ui.book.read.host.ShareCardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-261 [ShareCardVisualPlan] 纯 JVM 单测：三态落点、进度钳制与重试 / 复制约束。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class ShareCardVisualPlanTest {

    private fun state(
        quote: String = "山有木兮",
        bookTitle: String = "落文",
        chapter: String = "第三章",
        layout: ShareCardLayout = ShareCardLayout.QUOTE_CARD,
        exportPath: String? = null,
        busy: Boolean = false,
        progress: Float = 0f,
        error: String? = null
    ) = ShareCardState(
        quote = quote,
        bookTitle = bookTitle,
        chapter = chapter,
        layout = layout,
        exportPath = exportPath,
        busy = busy,
        progress = progress,
        error = error
    )

    @Test
    fun `未选中落点为 DISABLED 入口禁用`() {
        val plan = ShareCardVisualPlan.plan(state(quote = ""))

        assertEquals(ShareCardRender.DISABLED, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `已载态落点为 READY 导出复制可用`() {
        val plan = ShareCardVisualPlan.plan(state())

        assertEquals(ShareCardRender.READY, plan.render)
        assertTrue(plan.enabled)
        assertTrue(plan.copyEnabled)
    }

    @Test
    fun `导出中落点为 PROGRESS`() {
        val plan = ShareCardVisualPlan.plan(state(busy = true, progress = 0.4f))

        assertEquals(ShareCardRender.PROGRESS, plan.render)
        assertEquals(0.4f, plan.progress, 0.0001f)
    }

    @Test
    fun `进度超过 1 钳制为 1`() {
        val plan = ShareCardVisualPlan.plan(state(busy = true, progress = 1.5f))

        assertEquals(1f, plan.progress, 0.0001f)
    }

    @Test
    fun `进度为负钳制为 0`() {
        val plan = ShareCardVisualPlan.plan(state(busy = true, progress = -0.2f))

        assertEquals(0f, plan.progress, 0.0001f)
    }

    @Test
    fun `失败态落点为 FAILURE 允许重试`() {
        val plan = ShareCardVisualPlan.plan(state(error = "存储权限不足"))

        assertEquals(ShareCardRender.FAILURE, plan.render)
        assertTrue(plan.canRetry)
        assertEquals("存储权限不足", plan.errorText)
    }

    @Test
    fun `失败态保留引文与落款`() {
        val plan = ShareCardVisualPlan.plan(state(error = "导出失败"))

        assertEquals("山有木兮", plan.quote)
        assertEquals("落文", plan.bookTitle)
        assertEquals("第三章", plan.chapter)
    }

    @Test
    fun `失败原因空白兜底为导出失败`() {
        val plan = ShareCardVisualPlan.plan(state(error = "  "))

        assertEquals(ShareCardRender.FAILURE, plan.render)
        assertEquals(ShareCardVisualPlan.FALLBACK_ERROR, plan.errorText)
        assertEquals("导出失败", plan.errorText)
    }

    @Test
    fun `导出成功落点为 DONE 展示路径`() {
        val plan = ShareCardVisualPlan.plan(state(exportPath = "/sdcard/quote.png"))

        assertEquals(ShareCardRender.DONE, plan.render)
        assertEquals("/sdcard/quote.png", plan.exportPath)
    }

    @Test
    fun `版式标签三向映射固定`() {
        assertEquals("引文卡", ShareCardVisualPlan.layoutLabel(ShareCardLayout.QUOTE_CARD))
        assertEquals("书签条", ShareCardVisualPlan.layoutLabel(ShareCardLayout.BOOKMARK))
        assertEquals("行内嵌入", ShareCardVisualPlan.layoutLabel(ShareCardLayout.INLINE))
    }

    @Test
    fun `未选中时复制入口禁用`() {
        val plan = ShareCardVisualPlan.plan(state(quote = "   "))

        assertFalse(plan.copyEnabled)
        assertFalse(plan.enabled)
    }

    @Test
    fun `导出中不开放重试入口`() {
        val plan = ShareCardVisualPlan.plan(state(busy = true, progress = 0.6f))

        assertFalse(plan.canRetry)
    }

    @Test
    fun `书名与章节原样透传`() {
        val plan = ShareCardVisualPlan.plan(
            state(bookTitle = "择木而栖", chapter = "第十二回")
        )

        assertEquals("择木而栖", plan.bookTitle)
        assertEquals("第十二回", plan.chapter)
    }

    @Test
    fun `失败但无选中文本时不可重试`() {
        val plan = ShareCardVisualPlan.plan(state(quote = "", error = "导出失败"))

        assertEquals(ShareCardRender.FAILURE, plan.render)
        assertFalse(plan.canRetry)
    }

    @Test
    fun `DONE 态无失败原因`() {
        val plan = ShareCardVisualPlan.plan(state(exportPath = "/sdcard/quote.png"))

        assertNull(plan.errorText)
        assertTrue(plan.copyEnabled)
    }
}

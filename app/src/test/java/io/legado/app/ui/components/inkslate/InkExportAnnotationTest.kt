package io.legado.app.ui.components.inkslate

import io.legado.app.ui.components.inkslate.contract.InkExportPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画板导出「附注」纯 JVM 单测（§8.4 批注元信息）。
 *
 * 断言回源生产件口径：批注附注由 [AnnotationMeta.footnote] 收口，纯 JVM 导出包
 * [InkSlateExport.footnote] 与元信息附注同串；导出载荷 [InkExportPayload] 只持位图占位引用、
 * 章节名与正文纯文本三件，三件齐全判真。PNG 位图内不写 EXIF / PNG 文本块等 metadata
 * 注记字段（基线源码无该字段，见回执留项）。
 */
class InkExportAnnotationTest {

    @Test
    fun `批注附注随纯 JVM 导出包带出 与元信息附注同串`() {
        val meta = AnnotationMeta(
            chapterTitle = "左传·隐公元年",
            pageLabel = "第 3 页",
            plainText = "初，郑武公娶于申……",
        )
        val state = InkSlateState.Empty.setCanvasSize(300f, 400f).bindAnnotation(meta)

        val export = InkSlateSvg.build(state)
        assertEquals(meta.footnote(), export.footnote)
        assertEquals("《左传·隐公元年》第 3 页批注", export.footnote)
    }

    @Test
    fun `导出载荷携带章节名与正文 位图只持占位引用 三件齐全判真`() {
        val meta = AnnotationMeta(
            chapterTitle = "左传·隐公元年",
            pageLabel = "第 3 页",
            plainText = "初，郑武公娶于申……",
        )
        val payload = InkExportPayload(
            bitmapRef = "ink-001.png",
            chapterTitle = meta.chapterTitle,
            plainText = meta.plainText,
        )

        assertTrue(InkExportPayload.hasAllThreeParts(payload))
        assertEquals("ink-001.png", payload.bitmapRef)
        assertEquals(meta.chapterTitle, payload.chapterTitle)
        assertEquals(meta.plainText, payload.plainText)
    }

    @Test
    fun `自由画板无批注时导出附注为空`() {
        val state = InkSlateState.Empty.setCanvasSize(300f, 400f)
        val export = InkSlateSvg.build(state)
        assertEquals(null, export.footnote)
    }
}

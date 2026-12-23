package io.legado.app.ui.book.read.page.provider

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewIconSvgSourceTest {

    @Test
    fun `svg icon settings are persisted and exported`() {
        val source = projectFile(
            "src/main/java/io/legado/app/help/config/ReadBookConfig.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        assertTrue(source.contains("var reviewIconSvg: String = \"\""))
        assertTrue(
            source.contains(
                "var reviewIconSvgTemplates: List<ReviewIconSvgTemplate> = emptyList()"
            )
        )
        assertTrue(source.contains("var reviewIconScale: Int = 100"))
        assertTrue(source.contains("config.reviewIconScale = value.coerceIn(50, 200)"))
        assertTrue(source.contains("exportConfig.reviewIconSvg = shareConfig.reviewIconSvg"))
        assertTrue(source.contains("exportConfig.reviewIconScale = shareConfig.reviewIconScale"))
        assertFalse(
            source.contains(
                "exportConfig.reviewIconSvgTemplates = shareConfig.reviewIconSvgTemplates"
            )
        )
        assertTrue(source.contains("\"reviewIconSvg\" to reviewIconSvg"))
        assertTrue(source.contains("\"reviewIconSvgTemplates\" to reviewIconSvgTemplates"))
        assertTrue(source.contains("\"reviewIconScale\" to reviewIconScale"))
    }

    @Test
    fun `provider caches rendered svg and keeps the built in fallback`() {
        val provider = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val column = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/entities/column/ReviewColumn.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(provider.contains("private const val reviewIconPlaceholder = \"{{count}}\""))
        assertTrue(provider.contains("reviewIconCacheMaxBytes = 1024 * 1024"))
        assertTrue(provider.contains("reviewIconMaxAspectRatio = 4f"))
        assertTrue(provider.contains("reviewIconMaxPageWidthRatio = 0.5f"))
        assertTrue(provider.contains("isReviewIconAspectRatioSupported(aspectRatio)"))
        assertTrue(provider.contains("minOf(width, maxWidth)"))
        assertTrue(provider.contains("SvgUtils.createBitmapFromSvgText"))
        assertTrue(provider.contains("fun clearReviewIconCache()"))
        assertTrue(column.contains("ChapterProvider.getReviewIconBitmap("))
        assertTrue(column.contains("canvas.drawBitmap(bitmap, null, iconRect, null)"))
        assertTrue(column.contains("val drawHeight = minOf(iconHeight"))
        assertTrue(column.contains("ReviewColumnGeometry.centeredTop(it, drawHeight)"))
        assertTrue(column.contains("?: baseLine - drawHeight"))
        assertTrue(
            column.contains(
                "containerHeight = if (textLine.isImage) null else textLine.height"
            )
        )
        assertTrue(
            column.contains(
                "minOf(ChapterProvider.getReviewHeight(false), textLine.height) * 0.9f"
            )
        )
        assertTrue(column.contains("path.reset()"))
    }

    @Test
    fun `legacy image reviews reuse the native renderer and keep image fallback`() {
        val column = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/entities/column/ImageColumn.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(column.contains("parseImageReviewOption(src, click)"))
        assertTrue(column.contains("takeUnless { textLine.isImage }"))
        assertTrue(column.contains("ChapterProvider.getReviewWidth(textLine.isTitle)"))
        assertTrue(column.contains("it.drawToCanvas("))
        assertTrue(column.contains("containerHeight = textLine.height"))
        assertTrue(column.contains("ImageProvider.getImage("))
    }

    @Test
    fun `settings validate svg and refresh current review columns`() {
        // 旧 `ReviewIconSvgTemplateAdapter.kt`（模板网格 RecyclerView 适配器）已随阅读配置 Compose 化删除。
        // 模板预览的 SVG 占位符回填 / 解码校验迁入宿主 `BgTextConfigDialog.isValidReviewIconSvg`；
        // 模板入口与标签落到纯展示面板 `BgTextConfigPanel`。旧网格的行绑定 / 网格布局 / 点击长线接线
        // 在新 Compose 屏暂无承接件，登记 R26 挂账（见回执 §3.6），不在此伪造承接断言。
        val dialog = projectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigDialog.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val panel = projectFile(
            "src/main/java/io/legado/app/ui/book/read/config/BgTextConfigPanel.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val layout = projectFile(
            "src/main/res/layout/dialog_read_bg_text.xml"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(dialog.contains("isValidReviewIconSvg(newSvg)"))
        assertTrue(dialog.contains("dur.reviewIconSvgTemplates"))
        assertTrue(panel.contains("reviewSvgLabel"))
        assertTrue(panel.contains("onPickReviewSvg"))
        // 模板预览 SVG：占位符 {{count}} 回填 88 后解码位图（旧适配器 item.svg 回填 + 解码链）。
        assertTrue(dialog.contains("svg.replace(\"{{count}}\", \"88\")"))
        assertTrue(dialog.contains("SvgUtils.createBitmapFromSvgText(resolvedSvg, 48, 48)"))
        assertTrue(dialog.contains("ReadBookConfig.reviewIconSvg = newSvg"))
        assertTrue(dialog.contains("scale !in 50..200"))
        assertTrue(dialog.contains("ChapterProvider.clearReviewIconCache()"))
        assertTrue(dialog.contains("ChapterProvider.refreshReviewColumnsForStyleChange()"))
        assertTrue(layout.contains("@+id/tv_review_icon_svg"))
        assertTrue(layout.contains("@+id/tv_review_icon_size"))
    }

    @Test
    fun `svg text parsing keeps the existing bitmap limits`() {
        val source = projectFile(
            "src/main/java/io/legado/app/utils/SvgUtils.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("MAX_SVG_TEXT_LENGTH = 512 * 1024"))
        assertTrue(source.contains("fun createBitmapFromSvgText("))
        assertTrue(source.contains("fun getAspectRatioFromSvgText("))
        assertTrue(source.contains("calculateSvgBitmapSize("))
    }

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

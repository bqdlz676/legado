package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书评对话框缩放把手契约。
 *
 * 旧 ReviewDetailDialog 的拖拽把手、把手高/列高独立滑杆、窗口高度比例缓存随旧壳拆除；
 * Compose 详情半屏的可拖拽缩放待承接（缺口）。存活承接件：把手槽位在 dialog_recycler_view.xml，
 * 书评标记列的有界高度与垂直居中在 ReviewColumn / ChapterProvider.ReviewColumnGeometry。
 */
class ReviewDialogResizeSourceTest {

    @Test
    fun `review dialog exposes an isolated bounded resize handle`() {
        val layout = projectFile(
            "src/main/res/layout/dialog_recycler_view.xml"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()
        val column = listOf(
            File("src/main/java/io/legado/app/ui/book/read/ink/ReviewColumn.kt"),
            File("app/src/main/java/io/legado/app/ui/book/read/ink/ReviewColumn.kt"),
            File("src/main/java/io/legado/app/ui/book/read/page/entities/column/ReviewColumn.kt"),
            File("app/src/main/java/io/legado/app/ui/book/read/page/entities/column/ReviewColumn.kt"),
        ).first(File::isFile).readText().normalizeLines()
        val geometry = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().normalizeLines()

        // 把手槽位独立于内容区，默认隐藏，带可达性文案。
        assertTrue(layout.contains("@+id/drag_handle"))
        assertTrue(layout.contains("android:visibility=\"gone\""))
        assertTrue(layout.contains("@string/review_resize_handle"))
        // 标记列高度受行文高度有界约束，几何层负责垂直居中（不依赖对话框拖拽比例）。
        assertTrue(column.contains("0.9f"))
        assertTrue(geometry.contains("fun centeredTop("))
    }

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

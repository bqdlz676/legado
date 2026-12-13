package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 段评半屏高度边界断言：旧弹窗拖拽手柄（drag_handle / ACTION_MOVE / 手动 clampHeight）
 * 随 DialogFragment 形态废弃；替代保证是 InkBottomSheet 三段定高 detent，
 * 高度在 min/max 边界内 coerceIn 钳制，不允许拖出越界高度。
 */
class ReviewDialogResizeSourceTest {

    @Test
    fun `review sheet keeps height within bounded detent range`() {
        val sheet = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ReviewDetailSheet.kt"
        ).readText().normalizeLines()
        val bottomSheet = projectFile(
            "src/main/java/io/legado/app/ui/components/InkBottomSheet.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .normalizeLines()

        // 新承接件挂载既有定高半屏
        assertTrue(sheet.contains("InkBottomSheet("))
        // 高度钳制：sheetHeightPx 在低段/全高边界内 coerceIn
        assertTrue(bottomSheet.contains("coerceIn("))
        // detent 选择被钳在 fractions 首/尾段之间
        assertTrue(bottomSheet.contains("fractions.first()"))
        assertTrue(bottomSheet.contains("fractions.last()"))
        assertTrue(bottomSheet.contains("SheetDetent.normalize(initialDetent)"))
    }

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

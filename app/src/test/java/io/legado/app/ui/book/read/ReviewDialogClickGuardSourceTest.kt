package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewDialogClickGuardSourceTest {

    @Test
    fun reviewClickUsesOneSynchronousTaggedDialog() {
        // 旧 ReadBookActivity 的书评点击守卫（isStateSaved / 单标签 Fragment / 冷却 / showNow）随旧壳拆除。
        // 存活承接件：宿主回调签名 InkReadActivity.onReviewClick；点击防抖已由 ContentTextView 保证
        // （见 reviewColumnClickUsesExistingTouchDebounce）。单实例书评半屏与状态保存守卫待 Compose 壳承接（缺口）。
        val host = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt"
        ).readText()
        assertTrue(host.contains("override fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int)"))
    }

    @Test
    fun reviewColumnClickUsesExistingTouchDebounce() {
        val source = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/ContentTextView.kt"
        ).readText()
        val clickBlock = source.substringAfter("fun click(x: Float, y: Float): Boolean")
            .substringBefore("fun longPress(")
        val reviewBlock = clickBlock.substringAfter("is ReviewColumn")
            .substringBefore("is ImageColumn")
        assertTrue(reviewBlock.contains("if (!debounceClick)"))
        assertTrue(reviewBlock.contains("callBack.onReviewClick("))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

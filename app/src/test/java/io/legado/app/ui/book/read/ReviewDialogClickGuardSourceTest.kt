package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 段评点击守卫源码断言：旧 DialogFragment 的 isStateSaved / findFragmentByTag / showNow
 * 守卫搬迁为 Compose 可见态（reviewDetailController != null）+ 节流冷却，断言同步改指
 * 新承接件与活动新实现。
 */
class ReviewDialogClickGuardSourceTest {

    @Test
    fun reviewClickUsesVisibleStateGuardAndThrottle() {
        val activity = readerSource()
        val clickBlock = activity.substringAfter("fun onReviewClick(")
            .substringBefore("companion object")

        // 可见态守卫替代旧 fragmentManager.isStateSaved / findFragmentByTag / isRemoving
        assertTrue(clickBlock.contains("reviewDetailController != null"))
        // 节流冷却保留
        assertTrue(clickBlock.contains("REVIEW_DIALOG_REQUEST_COOLDOWN_MS"))
        assertTrue(clickBlock.contains("openReviewDetail("))
        // 旧 DialogFragment 弹出路径已彻底移除
        assertFalse(clickBlock.contains("fragmentManager.isStateSaved"))
        assertFalse(clickBlock.contains("showNow("))
        assertFalse(clickBlock.contains("ReviewDetailDialog"))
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

    // 拆7 段评点击守卫业务体纯搬移到 SourceCallbackController；断言源合并三件，仍是读生产源字面量、不做自比。
    // 控制器前置以保持 onReviewClick → loadReviewSummaryIfNeeded 文本相邻。
    private fun readerSource(): String = listOf(
        "src/main/java/io/legado/app/ui/book/read/SourceCallbackController.kt",
        "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt",
        "src/main/java/io/legado/app/ui/book/read/ReviewSummaryCoordinator.kt",
    ).joinToString("\n") { projectFile(it).readText() }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

package io.legado.app.ui.book.read

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class JsSourceReviewDispatchSourceTest {

    @Test
    fun `JavaScript review dispatch runs before declarative rule gates`() {
        val activity = readerSource()
        val clickBlock = activity.substringAfter("fun onReviewClick(")
            .substringBefore("companion object")
        val summaryBlock = activity.substringAfter("fun loadReviewSummaryIfNeeded(")
            .substringBefore("private fun loadJsReviewSummaryIfNeeded(")
        val jsSummaryBlock = activity.substringAfter("private fun loadJsReviewSummaryIfNeeded(")
            .substringBefore("private fun clearReviewSummaryProviders(")

        assertTrue(clickBlock.indexOf("if (source.isJsSource())") < clickBlock.indexOf("source.ruleReview"))
        assertTrue(!clickBlock.contains("ReadBook.durChapterIndex"))
        assertEquals(
            2,
            Regex("""chapterIndex\s*=\s*chapterIndex""").findAll(clickBlock).count()
        )
        assertEquals(
            2,
            Regex(
                """paragraphData\s*=\s*ChapterProvider\.getReviewKeyById\(""" +
                    """paragraphNum,\s*chapterIndex\)"""
            ).findAll(clickBlock).count()
        )
        assertTrue(summaryBlock.indexOf("if (source.isJsSource())") < summaryBlock.indexOf("source.ruleReview"))
        assertTrue(clickBlock.contains("ruleHash = source.mainJs.hashCode()"))
        assertTrue(jsSummaryBlock.contains("val sourceHash = source.mainJs.hashCode()"))
        assertTrue(jsSummaryBlock.contains("buildReviewSummaryKey(book, source, sourceHash, chapterIndex)"))
        assertTrue(jsSummaryBlock.contains("reviewSummaryAppliedKey = key"))
    }

    @Test
    fun `JavaScript detail uses captured source chapter and pagination state`() {
        val sheet = reviewSource()
        val loadBlock = sheet.substringAfter("private fun loadDetailPage(")
            .substringBefore("private fun buildDetailItemKey(")

        assertTrue(loadBlock.contains("if (source.mainJs.hashCode() != ruleHash)"))
        assertTrue(loadBlock.contains("if (book.bookUrl != bookUrl)"))
        assertTrue(loadBlock.contains("getChapter(book.bookUrl, chapterIndex)"))
        assertTrue(loadBlock.contains("paragraphData = paragraphData"))
        assertTrue(loadBlock.contains("hasNextPageRule = true"))
        assertTrue(loadBlock.contains("hasReplyUrl = JsSourceReview.hasReviewRepliesCapability(source)"))
        val jsBlock = loadBlock.substringAfter("if (source.isJsSource())")
            .substringBefore("val rule = source.ruleReview")
        assertTrue(!jsBlock.contains("ReadBook.durChapterIndex"))
        assertTrue(
            loadBlock.contains(
                "if (nextUrlFromRule.isNullOrBlank()) {\n                    hasMore = false"
            )
        )
    }

    @Test
    fun `JavaScript replies use captured context and incremented page`() {
        val sheet = reviewSource()
        val replyBlock = sheet.substringAfter("private fun loadReplies(parentKey: String)")
            .substringBefore("private fun buildDetailItemKey(")
        val jsBlock = replyBlock.substringAfter("if (source.isJsSource())")
            .substringBefore("val rule = source.ruleReview")

        assertTrue(jsBlock.contains("if (source.mainJs.hashCode() != ruleHash)"))
        assertTrue(jsBlock.contains("JsSourceReview.getReviewRepliesAwait("))
        assertTrue(jsBlock.contains("paragraphIndex = paragraphNum"))
        assertTrue(jsBlock.contains("paragraphData = paragraphData"))
        assertTrue(jsBlock.contains("reviewId = reviewId"))
        assertTrue(jsBlock.contains("page = page"))
        assertTrue(replyBlock.contains("replies.size == current.replies.size"))
    }

    @Test
    fun `review summary refresh preserves read aloud position on the main thread`() {
        val activity = readerSource()
        val applyBlock = activity.substringAfter("private fun applyReviewSummary(")
            .substringBefore("private fun prefetchAdjacentReviewSummary(")
        val contentLoadFinishBlock = activity.substringAfter("override fun contentLoadFinish()")
            .substringBefore("override fun upContent(")

        assertTrue(
            applyBlock.contains(
                "readView.upContent(relativePosition = 0, resetPageOffset = false)"
            )
        )
        assertTrue(
            applyBlock.indexOf("ChapterProvider.setReviewProviders(") <
                    applyBlock.indexOf("readView.upContent(")
        )
        assertTrue(!applyBlock.contains("ReadBook.loadContent("))
        assertTrue(applyBlock.contains("chapterIndex = chapterIndex"))
        assertTrue(contentLoadFinishBlock.contains("lifecycleScope.launch(Main.immediate)"))
    }

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    /** 段评详情控制器已拆到 ReviewDetailController.kt：拼读同包两件，断言不放松。 */
    private fun reviewSource(): String = listOf(
        "src/main/java/io/legado/app/ui/book/read/ReviewDetailSheet.kt",
        "src/main/java/io/legado/app/ui/book/read/ReviewDetailController.kt",
    ).joinToString("\n") { projectFile(it).readText() }.normalizeLines()

    /** 评论摘要子系统已拆到 ReviewSummaryCoordinator.kt；段评点击分发已拆到 SourceCallbackController.kt：
     * 拼读同包三件，断言不放松。控制器前置以保持 onReviewClick → onClickReadAloud 文本相邻。 */
    private fun readerSource(): String = listOf(
        "src/main/java/io/legado/app/ui/book/read/SourceCallbackController.kt",
        "src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt",
        "src/main/java/io/legado/app/ui/book/read/ReviewSummaryCoordinator.kt",
    ).joinToString("\n") { projectFile(it).readText() }.normalizeLines()

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

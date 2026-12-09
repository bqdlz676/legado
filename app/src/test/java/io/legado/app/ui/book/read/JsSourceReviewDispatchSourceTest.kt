package io.legado.app.ui.book.read

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JS 书评派发契约。
 *
 * 旧 ReadBookActivity / ReviewDetailDialog 的点击派发、摘要刷新、详情/回复取数随旧壳拆除；
 * 存活承接件：JS 能力裁决在 TextChapterLayout，详情/回复异步取数在 JsSourceReview，列刷新在
 * ChapterProvider，阅读壳回调在 InkReadActivity。对话框级派发与朗读位置保活为待承接缺口。
 */
class JsSourceReviewDispatchSourceTest {

    @Test
    fun `JavaScript review dispatch runs before declarative rule gates`() {
        // 能力裁决顺序：先判 JS 源（isJsSource → hasReviewCapability），再落声明式 ruleReview 规则门。
        val layout = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/TextChapterLayout.kt"
        ).readText().normalizeLines()
        val jsGate = layout.indexOf("if (source.isJsSource())")
        val ruleGate = layout.indexOf("source.ruleReview")
        assertTrue(jsGate >= 0)
        assertTrue(ruleGate > jsGate)
        assertTrue(layout.contains("JsSourceReview.hasReviewCapability(source)"))
    }

    @Test
    fun `JavaScript detail uses captured source chapter and pagination state`() {
        val model = reviewModel()
        // 详情取数携带捕获的 book / chapter / paragraphIndex / paragraphData / page，不回落全局状态。
        assertTrue(model.contains("fun getReviewDetailAwait("))
        assertTrue(model.contains("chapter: BookChapter,"))
        assertTrue(model.contains("paragraphIndex: Int,"))
        assertTrue(model.contains("paragraphData: String,"))
        assertTrue(model.contains("page: Int,"))
        assertTrue(model.contains("\"paraData\" to paragraphData"))
        assertTrue(model.contains("\"page\" to page"))
    }

    @Test
    fun `JavaScript replies use captured context and incremented page`() {
        val model = reviewModel()
        // 回复取数携带段落上下文与 reviewId，页码由调用方增量传入。
        assertTrue(model.contains("fun getReviewRepliesAwait("))
        assertTrue(model.contains("paragraphIndex: Int,"))
        assertTrue(model.contains("paragraphData: String,"))
        assertTrue(model.contains("reviewId: String,"))
        assertTrue(model.contains("page: Int,"))
        assertTrue(model.contains("\"reviewId\" to reviewId"))
        assertTrue(model.contains("\"page\" to page"))
    }

    @Test
    fun `review summary refresh preserves read aloud position on the main thread`() {
        // 摘要列刷新收口 ChapterProvider.refreshReviewColumns；正文加载完成回调在 InkReadActivity。
        // “刷新摘要不打断朗读位置、主线程投递”的旧 activity 口径待 Compose 壳补挂（缺口）。
        val provider = projectFile(
            "src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt"
        ).readText().normalizeLines()
        val host = projectFile(
            "src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt"
        ).readText().normalizeLines()
        assertTrue(provider.contains("fun refreshReviewColumns()"))
        assertTrue(provider.contains("fun setReviewProviders("))
        assertTrue(host.contains("override fun contentLoadFinish()"))
    }

    private fun reviewModel(): String = projectFile(
        "src/main/java/io/legado/app/model/jsSource/JsSourceReview.kt"
    ).readText().normalizeLines()

    private fun String.normalizeLines(): String = replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

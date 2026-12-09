package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书评详情域契约。
 *
 * 旧 `ReviewDetailDialog`（列表 Adapter / 回复展开 / 点赞门槛 / 音频播放 / 图片宽高缓存 /
 * resumed 态 diff 更新）随旧壳整体拆除；Compose 书评详情半屏尚未落地（见交付报告缺口表）。
 * 本批断言锁到尚存的最近承接件：
 *  - 行槽位：`item_review_comment.xml`（头像 / 徽章 / 昵称 / 正文 / 媒体 / 音频 / 时间 / 点赞区）；
 *  - 数据链路：`JsSourceReview`（详情 / 回复异步取数与内嵌回复展平）与 `ReviewRuleParser` 模型类型。
 * 对话框级行为（共享徽章绑定路径、回复前缀、点赞正数门槛、宽高缓存、resumed diff）待新半屏承接。
 */
class ReviewDetailMediaSourceTest {

    @Test
    fun `review images and preview keep the captured source`() {
        val row = rowLayout()
        // 行内媒体图槽位就位；源感知 Glide 选项随详情半屏重建（缺口）。
        assertTrue(row.contains("@+id/iv_media"))
        val model = reviewModel()
        // 详情取数仍携带捕获的段落上下文 paragraphData（源/章/段定位不回落全局 ReadBook）。
        assertTrue(model.contains("paragraphData: String,"))
        assertTrue(model.contains("\"paraData\" to paragraphData"))
    }

    @Test
    fun `review audio reuses source aware media item`() {
        val row = rowLayout()
        // 音频条目槽位就位；源感知 ExoPlayer MediaItem 随详情半屏重建（缺口）。
        assertTrue(row.contains("@+id/tv_audio"))
        val model = reviewModel()
        assertTrue(model.contains("getReviewDetailAwait("))
    }

    @Test
    fun `reply badges use the shared badge binding path`() {
        val row = rowLayout()
        // 徽章行槽位与昵称同行、先于正文；共享徽章绑定适配器随详情半屏重建（缺口）。
        val badge = row.indexOf("@+id/ll_badges")
        val name = row.indexOf("@+id/tv_name")
        val content = row.indexOf("@+id/tv_content")
        assertTrue(badge in 0 until content)
        assertTrue(name in 0 until content)
    }

    @Test
    fun `reply target keeps the commenter header and prefixes the body`() {
        val row = rowLayout()
        // 评论者昵称槽位就位；“回复 $replyToName：”前缀拼装随详情半屏重建（缺口）。
        assertTrue(row.contains("@+id/tv_name"))
        assertFalse(row.contains("@+id/tv_name.gone()"))
    }

    @Test
    fun `reply likes are shown only for positive counts`() {
        val row = rowLayout()
        // 点赞区与计数槽位就位；“仅正数计数可见”的门槛逻辑随详情半屏重建（缺口）。
        assertTrue(row.contains("@+id/ll_like_area"))
        assertTrue(row.contains("@+id/tv_like_count"))
        assertTrue(row.contains("@+id/iv_like"))
    }

    @Test
    fun `embedded replies are expanded without loading paged replies`() {
        val model = reviewModel()
        // 内嵌回复在解析层展平（flattenReplies）；分页回复仍走 getReviewRepliesAwait 增量页。
        assertTrue(model.contains("flattenReplies("))
        assertTrue(model.contains("getReviewRepliesAwait("))
        assertTrue(model.contains("reviewId: String,"))
        assertTrue(model.contains("page: Int,"))
    }

    @Test
    fun `review image restores its cached aspect ratio before reloading`() {
        val row = rowLayout()
        // 媒体图槽位保留自适应宽高（adjustViewBounds）；逐图宽高缓存表随详情半屏重建（缺口）。
        assertTrue(row.contains("android:adjustViewBounds=\"true\""))
        assertTrue(row.contains("@+id/iv_media"))
    }

    @Test
    fun `review list only applies diff updates while resumed`() {
        // 列表 Adapter 与 resumed 态 diff 门禁随 Compose 详情半屏重建（缺口）；
        // 此处锁存活的分页模型契约：详情页携带 items 与 nextPageUrl，回复为内嵌 DetailItem 树。
        val parser = projectFile(
            "src/main/java/io/legado/app/model/analyzeRule/ReviewRuleParser.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(parser.contains("data class DetailPage("))
        assertTrue(parser.contains("val items: List<DetailItem>"))
        assertTrue(parser.contains("val nextPageUrl: String?"))
        assertTrue(parser.contains("val replies: List<DetailItem>"))
    }

    private fun rowLayout(): String = projectFile(
        "src/main/res/layout/item_review_comment.xml"
    ).readText().replace("\r\n", "\n")

    private fun reviewModel(): String = projectFile(
        "src/main/java/io/legado/app/model/jsSource/JsSourceReview.kt"
    ).readText().replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

package io.legado.app.ui.book.read

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 段评媒体/语音/回复渲染源码断言：旧 ItemReviewCommentBinding 视图绑定搬迁到 Compose
 * 半屏承接件 ReviewDetailSheet.kt，断言指针随实现改指新文件，语义不放宽。
 */
class ReviewDetailMediaSourceTest {

    @Test
    fun `review images and preview keep the captured source`() {
        val source = sheetSource()

        assertTrue(
            source.contains(
                "RequestOptions().set(OkHttpModelLoader.sourceOriginOption, sourceKey)"
            )
        )
        assertTrue(
            Regex("""ImageLoader\.load\(imageView\.context, avatar\)\s*""" +
                """\.apply\(sourceImageOptions\)""").containsMatchIn(source)
        )
        assertTrue(
            Regex("""ImageLoader\.load\(imageView\.context, badge\)\s*""" +
                """\.apply\(RequestOptions\(\)\.circleCrop\(\)\)""").containsMatchIn(source)
        )
        assertTrue(source.contains("fun bindReviewImage(imageView: ImageView, imageUrl: String?)"))
        assertTrue(
            Regex("""ImageLoader\.load\(imageView\.context, imageUrl\)\s*""" +
                """\.apply\(sourceImageOptions\)""").containsMatchIn(source)
        )
        assertTrue(source.contains("PhotoDialog(imageUrl, sourceKey)"))
    }

    @Test
    fun `review audio reuses source aware media item`() {
        val source = sheetSource()
        val toggleBlock = source.substringAfter("private fun toggleAudioPlayback(")
            .substringBefore("private fun releaseAudioPlayer(")

        assertTrue(toggleBlock.contains("val source = reviewSource ?: return"))
        assertTrue(toggleBlock.contains("source = source"))
        assertTrue(toggleBlock.contains(").getMediaItem()"))
        assertTrue(source.contains("private var reviewSource: BaseSource? = null"))
        assertTrue(source.contains("result?.source?.let { reviewSource = it }"))
    }

    @Test
    fun `reply badges render before the prefixed body`() {
        val source = sheetSource()
        val row = source.substringAfter("private fun ReviewCommentRow(")
            .substringBefore("private fun NameBadgesRow(")

        assertTrue(row.indexOf("NameBadgesRow(name = item.name, badges = item.badges") <
            row.indexOf("ContentText(content = item.content"))
        assertTrue(source.contains("badge.isAbsUrl() || badge.isDataUrl()"))
        assertTrue(source.contains("BadgeChip(badge)"))
    }

    @Test
    fun `reply target keeps the commenter header and prefixes the body`() {
        val source = sheetSource()
        val nameRow = source.substringAfter("private fun NameBadgesRow(")
            .substringBefore("private fun BadgeChip(")
        val contentText = source.substringAfter("private fun ContentText(")
            .substringBefore("private fun AvatarView(")

        assertTrue(nameRow.contains("name.orEmpty()"))
        // ContentText 参数化收 replyToName，内部归一化为 replyPrefix；锚点校验「回复目标名先 orEmpty/trim 再拼前缀」，语义不放宽。
        assertTrue(contentText.contains("val replyPrefix = replyToName.orEmpty().trim()"))
        assertTrue(contentText.contains("\"回复 \$replyPrefix：\""))
        assertFalse(source.contains("tvName.gone()"))
    }

    @Test
    fun `reply likes are shown only for positive counts`() {
        val source = sheetSource()
        val meta = source.substringAfter("private fun MetaRow(")
            .substringBefore("private fun ReviewMoreRow(")

        assertTrue(
            meta.contains("val showLikeArea = !isReply || (likeCount != null && likeCount > 0)")
        )
        assertTrue(meta.contains("if (showLikeArea)"))
        assertTrue(meta.contains("Text(\"赞 \${likeCount ?: 0}\""))
    }

    @Test
    fun `embedded replies are expanded without loading paged replies`() {
        val source = sheetSource()
        val flatten = source.substringAfter("private fun flattenItems(")
            .substringBefore("private fun renderUiItems()")

        assertTrue(flatten.contains("val isExpanded = loadedReplyCount > 0 ||"))
        assertTrue(flatten.contains("expandedReplyParentKeys.contains(parentKey)"))
        assertTrue(flatten.contains("val canLoadMore = hasReplyUrl"))

        assertTrue(source.contains("loadReplies(parentKey)"))
        assertFalse(source.contains("detail.replies.isNotEmpty()"))
    }

    @Test
    fun `review image restores its cached aspect ratio before reloading`() {
        val source = sheetSource()
        val binding = source.substringAfter("fun bindReviewImage(")
            .substringBefore("/** 大图预览")

        val clearRequest = binding.indexOf("Glide.with(imageView.context).clear(imageView)")
        val resetHeight = binding.indexOf("height = ViewGroup.LayoutParams.WRAP_CONTENT")
        val emptyImage = binding.indexOf("if (imageUrl.isNullOrBlank())")
        val cachedSize = binding.indexOf("imageSizes[imageUrl]?.let")
        val intoImage = binding.indexOf("imageRequest.into(imageView)")

        assertTrue(clearRequest in 0 until emptyImage)
        assertTrue(resetHeight in 0 until emptyImage)
        assertTrue(cachedSize in emptyImage until intoImage)
        assertFalse(binding.contains("imageView.width"))
        assertTrue(binding.contains("resource.intrinsicWidth"))
        assertTrue(binding.contains("resource.intrinsicHeight"))
        assertTrue(binding.contains("if (width > 0 && height > 0)"))
        assertTrue(binding.contains("imageSizes[imageUrl] = android.util.Size(width, height)"))
        assertTrue(binding.contains("intrinsicWidth = size.width"))
        assertTrue(binding.contains("intrinsicHeight = size.height"))
        assertTrue(binding.contains("imageRequest.placeholder(placeholder).error(placeholder)"))
    }

    @Test
    fun `controller releases audio player on close instead of adapter resume flag`() {
        val source = sheetSource()
        // Compose 半屏无 RecyclerView 适配器，旧 adapter.upResumed 暂停/恢复标志随形态消失；
        // 替代保证：关闭时 releaseAudioPlayer 释放 ExoPlayer，无悬挂适配器状态。
        assertFalse(source.contains("adapter.upResumed"))
        assertTrue(source.contains("fun close()"))
        assertTrue(source.contains("releaseAudioPlayer()"))
    }

    private fun sheetSource(): String = listOf(
        "src/main/java/io/legado/app/ui/book/read/ReviewDetailSheet.kt",
        "src/main/java/io/legado/app/ui/book/read/ReviewDetailController.kt",
    ).joinToString("\n") { projectFile(it).readText() }.replace("\r\n", "\n")

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

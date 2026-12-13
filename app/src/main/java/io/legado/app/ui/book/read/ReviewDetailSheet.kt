package io.legado.app.ui.book.read

import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import android.graphics.drawable.ShapeDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.Target
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.exoplayer.ExoPlayerHelper
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.model.ReadBook
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.getMediaItem
import io.legado.app.model.analyzeRule.ReviewRuleParser
import io.legado.app.model.analyzeRule.ReviewRuleParser.DetailItem as ReviewDetailItem
import io.legado.app.model.jsSource.JsSourceReview
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isDataUrl
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlin.math.max

/**
 * 段评详情承接件（旧 ReviewDetailDialog 的 Compose 半屏落点）。
 *
 * 旧 DialogFragment 的评论列表、图片/表情富文本、语音、点赞/回复、段评原文对照、
 * JsSource 与规则解析链全部搬迁到本件；形态改为底部半屏（InkBottomSheet 三段定高
 * detent + 磨砂毛玻璃 + 暖金描边 + spring 升起），不再走旧 DialogFragment 滑入。
 */

private const val TYPE_NORMAL = 0
private const val TYPE_MORE = 1

/** 段评详情条目，字段语义与旧弹窗 ReviewUiItem 保持一致。 */
data class ReviewUiItem(
    val id: String?,
    val avatar: String?,
    val name: String?,
    val replyToName: String?,
    val badges: List<String>,
    val content: String?,
    val imageUrl: String?,
    val audioUrl: String?,
    val time: String?,
    val likeCount: Int?,
    val isReply: Boolean,
    val itemType: Int = TYPE_NORMAL,
    val parentKey: String? = null,
    val moreCount: Int = 0,
    val isLoading: Boolean = false,
)

/**
 * 段评详情状态持有者：数据拉取、去重合并、回复折叠展开、语音播放与图片尺寸缓存
 * 全部在本类内完成；Compose 侧只读其暴露的快照状态。
 */
class ReviewDetailController(
    private val activity: FragmentActivity,
    val paragraphNum: Int,
    val totalCount: Int,
    val chapterIndex: Int,
    val paragraphData: String?,
    val bookUrl: String,
    val sourceKey: String,
    val ruleHash: Int,
) {
    // —— Compose 快照状态：列表 / 加载 / 分页 / 错误 / 语音 ——
    var uiItems by mutableStateOf<List<ReviewUiItem>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(true)
        private set
    var firstLoadFailed by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var currentAudioUrl by mutableStateOf<String?>(null)
        private set
    var isAudioPreparing by mutableStateOf(false)
        private set
    var isAudioPlaying by mutableStateOf(false)
        private set

    private var reviewSource: BaseSource? = null
    private val sourceImageOptions: RequestOptions by lazy {
        RequestOptions().set(OkHttpModelLoader.sourceOriginOption, sourceKey)
    }

    private val detailItems = ArrayList<ReviewDetailItem>()
    private val mainItemIndexByKey = HashMap<String, Int>()
    private val expandedReplyParentKeys = HashSet<String>()
    private val replyLoadingParentKeys = HashSet<String>()
    private val replyExhaustedParentKeys = HashSet<String>()
    private val replyPageByParentKey = HashMap<String, Int>()
    private var hasReplyUrl = false
    private var currentPage = 1
    private var nextPageUrl: String? = null

    private var reviewAudioPlayer: ExoPlayer? = null
    private val imageSizes = HashMap<String, android.util.Size>()

    private val audioPlayerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    isAudioPreparing = false
                    isAudioPlaying = reviewAudioPlayer?.isPlaying == true
                }
                Player.STATE_ENDED -> {
                    isAudioPlaying = false
                    currentAudioUrl = null
                }
                Player.STATE_IDLE -> isAudioPreparing = false
                else -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            isAudioPlaying = isPlaying
        }
    }

    // —— 生命周期 ——

    /** 首次进入拉取第一页；幂等，重复调用回到第一页。 */
    fun start() {
        loadDetailPage(paragraphNum, 1, append = false)
    }

    /** 半屏错误态 / 空态重试入口。 */
    fun reload() {
        loadDetailPage(paragraphNum, 1, append = false)
    }

    /** 半屏关闭：释放语音播放器。 */
    fun close() {
        releaseAudioPlayer()
    }

    // —— 数据拉取 ——

    private fun loadDetailPage(paragraphNum: Int, page: Int, append: Boolean) {
        if (isLoading) return
        if (!append) {
            firstLoadFailed = false
            errorMessage = null
            currentPage = 1
            hasMore = true
            nextPageUrl = null
            mainItemIndexByKey.clear()
            detailItems.clear()
            expandedReplyParentKeys.clear()
            replyLoadingParentKeys.clear()
            replyExhaustedParentKeys.clear()
            replyPageByParentKey.clear()
            hasReplyUrl = false
        }
        if (!hasMore) return
        isLoading = true
        Coroutine.async(activity.lifecycleScope, IO, start = CoroutineStart.LAZY) {
            val source = ReadBook.bookSource ?: return@async null
            if (source.getKey() != sourceKey) return@async null
            val book = ReadBook.book ?: return@async null
            if (book.bookUrl != bookUrl) return@async null
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, chapterIndex) ?: return@async null
            if (source.isJsSource()) {
                if (source.mainJs.hashCode() != ruleHash) return@async null
                val result = JsSourceReview.getReviewDetailAwait(
                    source = source,
                    book = book,
                    chapter = chapter,
                    paragraphIndex = paragraphNum,
                    paragraphData = paragraphData.orEmpty(),
                    page = page,
                ) ?: return@async null
                return@async ReviewResult(
                    items = result.items,
                    nextPageUrl = result.nextPageUrl,
                    hasNextPageRule = true,
                    hasReplyUrl = JsSourceReview.hasReviewRepliesCapability(source),
                    source = source,
                )
            }
            val rule = source.ruleReview ?: return@async null
            if (!rule.enabled || rule.hashCode() != ruleHash) return@async null
            val firstPageUrlRule = rule.reviewDetailUrl?.takeIf { it.isNotBlank() } ?: return@async null
            val nextPageUrlRule = rule.reviewDetailNextPageUrl?.takeIf { it.isNotBlank() }
            val effectiveNextUrl = nextPageUrl?.takeIf { it.isNotBlank() }
            if (page > 1 && effectiveNextUrl == null && nextPageUrlRule == null) return@async null
            val detailUrlRule = when {
                page > 1 && !effectiveNextUrl.isNullOrBlank() -> effectiveNextUrl
                page > 1 -> nextPageUrlRule ?: firstPageUrlRule
                else -> firstPageUrlRule
            }
            if (rule.detailListRule.isNullOrBlank() || rule.detailContentRule.isNullOrBlank()) {
                return@async null
            }
            val paraIndex = paragraphNum.toString()
            val paraData = paragraphData
            val analyzeUrl = AnalyzeUrl(
                detailUrlRule,
                page = page,
                extraParams = mapOf(
                    "paraIndex" to paraIndex,
                    "paraData" to paraData.orEmpty(),
                    "page" to page.toString(),
                ),
                baseUrl = chapter.url,
                source = source,
                ruleData = book,
                chapter = chapter,
                coroutineContext = activity.lifecycleScope.coroutineContext,
            )
            val body = analyzeUrl.getStrResponseAwait(useWebView = false).body ?: ""
            val result = ReviewRuleParser.parseDetailPage(
                body = body,
                rule = rule,
                nextPageRule = nextPageUrlRule,
                baseUrl = analyzeUrl.url,
                source = source,
                book = book,
                chapter = chapter,
                context = activity.lifecycleScope.coroutineContext,
                paraIndex = paraIndex,
                paraData = paraData.orEmpty(),
                page = page.toString(),
            )
            ReviewResult(
                items = result.items,
                nextPageUrl = result.nextPageUrl,
                hasNextPageRule = nextPageUrlRule != null,
                hasReplyUrl = !rule.reviewQuoteUrl.isNullOrBlank() &&
                    !rule.replyListRule.isNullOrBlank() &&
                    !rule.replyContentRule.isNullOrBlank(),
                source = source,
            )
        }.onSuccess(Main) { result ->
            result?.source?.let { reviewSource = it }
            result?.let { hasReplyUrl = it.hasReplyUrl }
            val items = result?.items.orEmpty()
            val nextUrlFromRule = result?.nextPageUrl
            val hasNextPageRule = result?.hasNextPageRule == true
            if (hasNextPageRule) {
                nextPageUrl = nextUrlFromRule
                if (nextUrlFromRule.isNullOrBlank()) {
                    hasMore = false
                }
            }
            if (items.isEmpty() && !append) {
                hasMore = false
                firstLoadFailed = true
                errorMessage = activity.getString(R.string.content_empty)
                isLoading = false
                return@onSuccess
            }
            if (items.isEmpty()) {
                hasMore = false
                isLoading = false
                return@onSuccess
            }
            val mergedCount = mergeDetailItems(items)
            if (mergedCount == 0 && append) {
                hasMore = false
                isLoading = false
                return@onSuccess
            }
            currentPage = page
            renderUiItems()
            isLoading = false
        }.onError {
            isLoading = false
            if (!append) {
                firstLoadFailed = true
                errorMessage = it.localizedMessage ?: activity.getString(R.string.content_empty)
            }
        }.start()
    }

    private fun loadReplies(parentKey: String) {
        if (!hasReplyUrl || !replyLoadingParentKeys.add(parentKey)) return
        val itemIndex = mainItemIndexByKey[parentKey]
        val reviewId = itemIndex?.let { detailItems.getOrNull(it)?.id }
            ?.takeIf { it.isNotBlank() }
        if (reviewId == null) {
            replyLoadingParentKeys.remove(parentKey)
            return
        }
        val page = (replyPageByParentKey[parentKey] ?: 0) + 1
        renderUiItems()
        Coroutine.async(activity.lifecycleScope, IO, start = CoroutineStart.LAZY) {
            val source = ReadBook.bookSource ?: return@async null
            if (source.getKey() != sourceKey) return@async null
            val book = ReadBook.book ?: return@async null
            if (book.bookUrl != bookUrl) return@async null
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, chapterIndex)
                ?: return@async null
            if (source.isJsSource()) {
                if (source.mainJs.hashCode() != ruleHash) return@async null
                val replies = JsSourceReview.getReviewRepliesAwait(
                    source = source,
                    book = book,
                    chapter = chapter,
                    paragraphIndex = paragraphNum,
                    paragraphData = paragraphData.orEmpty(),
                    reviewId = reviewId,
                    page = page,
                ) ?: return@async null
                return@async ReplyResult(
                    replies = replies,
                    page = page,
                    source = source,
                )
            }
            val rule = source.ruleReview ?: return@async null
            if (!rule.enabled || rule.hashCode() != ruleHash) return@async null
            val replyUrlRule = rule.reviewQuoteUrl?.takeIf { it.isNotBlank() }
                ?: return@async null
            if (rule.replyListRule.isNullOrBlank() || rule.replyContentRule.isNullOrBlank()) {
                return@async null
            }
            val paraIndex = paragraphNum.toString()
            val analyzeUrl = AnalyzeUrl(
                replyUrlRule,
                page = page,
                extraParams = mapOf(
                    "paraIndex" to paraIndex,
                    "paraData" to paragraphData.orEmpty(),
                    "reviewId" to reviewId,
                    "page" to page.toString(),
                ),
                baseUrl = chapter.url,
                source = source,
                ruleData = book,
                chapter = chapter,
                coroutineContext = activity.lifecycleScope.coroutineContext,
            )
            val body = analyzeUrl.getStrResponseAwait(useWebView = false).body
                ?.takeIf { it.isNotBlank() }
                ?: error(activity.getString(R.string.content_empty))
            ReplyResult(
                replies = ReviewRuleParser.parseReplyPage(
                    body = body,
                    rule = rule,
                    baseUrl = analyzeUrl.url,
                    source = source,
                    book = book,
                    chapter = chapter,
                    context = activity.lifecycleScope.coroutineContext,
                    paraIndex = paraIndex,
                    paraData = paragraphData.orEmpty(),
                    page = page.toString(),
                ),
                page = page,
                source = source,
            )
        }.onSuccess(Main) { result ->
            replyLoadingParentKeys.remove(parentKey)
            if (result == null) {
                activity.toastOnUi(R.string.review_rule_missing)
                renderUiItems()
                return@onSuccess
            }
            reviewSource = result.source
            val currentIndex = mainItemIndexByKey[parentKey]
            val current = currentIndex?.let { detailItems.getOrNull(it) }
            if (current == null) {
                renderUiItems()
                return@onSuccess
            }
            replyPageByParentKey[parentKey] = result.page
            expandedReplyParentKeys.add(parentKey)
            if (result.replies.isEmpty()) {
                replyExhaustedParentKeys.add(parentKey)
            } else {
                val replies = mergeReplies(current.replies, result.replies)
                detailItems[currentIndex] = current.copy(replies = replies)
                if (replies.size == current.replies.size ||
                    (current.replyCount != null && replies.size >= current.replyCount)
                ) {
                    replyExhaustedParentKeys.add(parentKey)
                }
            }
            renderUiItems()
        }.onError {
            replyLoadingParentKeys.remove(parentKey)
            activity.toastOnUi(it.localizedMessage ?: activity.getString(R.string.load_over_time))
            renderUiItems()
        }.start()
    }

    /** 供 Compose 侧"查看更多回复"行点击：请求指定父键的下一页回复。 */
    fun requestReplies(parentKey: String?) {
        parentKey ?: return
        loadReplies(parentKey)
    }

    // —— 去重 / 合并 ——

    private fun buildDetailItemKey(item: ReviewDetailItem, isReply: Boolean): String {
        val id = item.id?.trim().orEmpty()
        if (id.isNotEmpty()) {
            return (if (isReply) "r|" else "m|") + id
        }
        return buildString {
            append(if (isReply) "r" else "m")
            append('|')
            append(item.name.orEmpty())
            append('|')
            append(item.replyToName.orEmpty())
            append('|')
            append(item.content.orEmpty())
            append('|')
            append(item.time.orEmpty())
            append('|')
            append(item.avatar.orEmpty())
            append('|')
            append(item.imageUrl.orEmpty())
            append('|')
            append(item.audioUrl.orEmpty())
        }
    }

    private fun mergeDetailItems(newItems: List<ReviewDetailItem>): Int {
        var changed = 0
        newItems.forEach { incoming ->
            val mainKey = buildDetailItemKey(incoming, isReply = false)
            val normalizedReplies = dedupeReplies(incoming.replies)
            val normalized = incoming.copy(replies = normalizedReplies)
            val index = mainItemIndexByKey[mainKey]
            if (index == null) {
                detailItems.add(normalized)
                mainItemIndexByKey[mainKey] = detailItems.lastIndex
                changed++
            } else {
                val old = detailItems[index]
                val mergedReplies = mergeReplies(old.replies, normalized.replies)
                val mergedReplyCount = max(old.replyCount ?: 0, normalized.replyCount ?: 0)
                    .takeIf { it > 0 }
                if (mergedReplies.size != old.replies.size || mergedReplyCount != old.replyCount) {
                    detailItems[index] = old.copy(
                        replies = mergedReplies,
                        replyCount = mergedReplyCount,
                    )
                    changed++
                }
            }
        }
        return changed
    }

    private fun dedupeReplies(replies: List<ReviewDetailItem>): List<ReviewDetailItem> {
        if (replies.isEmpty()) return replies
        val seen = HashSet<String>(replies.size)
        val result = ArrayList<ReviewDetailItem>(replies.size)
        replies.forEach { reply ->
            val key = buildDetailItemKey(reply, isReply = true)
            if (seen.add(key)) result.add(reply)
        }
        return result
    }

    private fun mergeReplies(
        oldReplies: List<ReviewDetailItem>,
        newReplies: List<ReviewDetailItem>,
    ): List<ReviewDetailItem> {
        if (oldReplies.isEmpty()) return newReplies
        if (newReplies.isEmpty()) return oldReplies
        val result = ArrayList<ReviewDetailItem>(oldReplies.size + newReplies.size)
        result.addAll(oldReplies)
        val seen = HashSet<String>(oldReplies.size + newReplies.size)
        oldReplies.forEach { seen.add(buildDetailItemKey(it, isReply = true)) }
        newReplies.forEach { reply ->
            val key = buildDetailItemKey(reply, isReply = true)
            if (seen.add(key)) result.add(reply)
        }
        return result
    }

    private fun flattenItems(items: List<ReviewDetailItem>): List<ReviewUiItem> {
        val list = ArrayList<ReviewUiItem>()
        items.forEach { item ->
            val parentKey = buildDetailItemKey(item, isReply = false)
            list.add(item.toUiItem(isReply = false, parentKey = parentKey))

            val loadedReplyCount = item.replies.size
            val totalReplyCount = max(item.replyCount ?: 0, loadedReplyCount)
            val isExpanded = loadedReplyCount > 0 ||
                expandedReplyParentKeys.contains(parentKey)
            val canLoadMore = hasReplyUrl &&
                !item.id.isNullOrBlank() &&
                !replyExhaustedParentKeys.contains(parentKey) &&
                (item.replyCount ?: 0) > loadedReplyCount

            if (isExpanded) {
                item.replies.forEach { reply ->
                    list.add(reply.toUiItem(isReply = true, parentKey = parentKey))
                }
            }

            if ((!isExpanded && loadedReplyCount <= 0 && !canLoadMore) ||
                (isExpanded && !canLoadMore)
            ) return@forEach
            val moreCount = if (isExpanded) {
                totalReplyCount - loadedReplyCount
            } else {
                totalReplyCount
            }
            list.add(
                ReviewUiItem(
                    id = null,
                    avatar = null,
                    name = null,
                    replyToName = null,
                    badges = emptyList(),
                    content = null,
                    imageUrl = null,
                    audioUrl = null,
                    time = null,
                    likeCount = null,
                    isReply = false,
                    itemType = TYPE_MORE,
                    parentKey = parentKey,
                    moreCount = moreCount,
                    isLoading = replyLoadingParentKeys.contains(parentKey),
                ),
            )
        }
        return list
    }

    private fun renderUiItems() {
        uiItems = flattenItems(detailItems)
    }

    private fun ReviewDetailItem.toUiItem(isReply: Boolean, parentKey: String? = null) = ReviewUiItem(
        id = id,
        avatar = avatar,
        name = name,
        replyToName = replyToName,
        badges = badges,
        content = content,
        imageUrl = imageUrl,
        audioUrl = audioUrl,
        time = time,
        likeCount = likeCount,
        isReply = isReply,
        parentKey = parentKey,
    )

    // —— 语音 ——

    private fun ensureAudioPlayer(): ExoPlayer {
        reviewAudioPlayer?.let { return it }
        return ExoPlayerHelper.createHttpExoPlayer(activity).also { player ->
            player.addListener(audioPlayerListener)
            reviewAudioPlayer = player
        }
    }

    private fun toggleAudioPlayback(audioUrl: String) {
        val source = reviewSource ?: return
        val previousAudioUrl = currentAudioUrl
        val player = ensureAudioPlayer()
        if (currentAudioUrl == audioUrl) {
            if (isAudioPreparing) return
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
            refreshAudioPlaybackUi(previousAudioUrl, currentAudioUrl)
            return
        }
        currentAudioUrl = audioUrl
        isAudioPreparing = true
        runCatching {
            val mediaItem = AnalyzeUrl(
                audioUrl,
                source = source,
            ).getMediaItem()
            player.setMediaItem(mediaItem, true)
            player.prepare()
            player.playWhenReady = true
        }.onFailure {
            isAudioPreparing = false
            currentAudioUrl = null
            activity.toastOnUi(it.localizedMessage ?: activity.getString(R.string.load_over_time))
        }
        refreshAudioPlaybackUi(previousAudioUrl, currentAudioUrl)
    }

    /** 供 Compose 侧语音行点击。 */
    fun onAudioClick(audioUrl: String?) {
        audioUrl ?: return
        if (audioUrl.isBlank()) return
        toggleAudioPlayback(audioUrl)
    }

    private fun refreshAudioPlaybackUi(oldUrl: String?, newUrl: String?) {
        // 状态由 isAudioPlaying / currentAudioUrl 快照驱动，无需逐条目刷新回调。
    }

    private fun releaseAudioPlayer() {
        isAudioPreparing = false
        currentAudioUrl = null
        isAudioPlaying = false
        reviewAudioPlayer?.runCatching {
            removeListener(audioPlayerListener)
            stop()
            clearMediaItems()
            release()
        }
        reviewAudioPlayer = null
    }

    // —— 图片 ——

    /** 头像加载：源图带 sourceOrigin 选项，圆形裁剪。 */
    fun bindAvatar(imageView: ImageView, avatar: String?) {
        Glide.with(imageView.context).clear(imageView)
        if (avatar.isNullOrBlank()) {
            imageView.setImageResource(R.drawable.ic_read_aloud)
            return
        }
        ImageLoader.load(imageView.context, avatar)
            .apply(sourceImageOptions)
            .circleCrop()
            .into(imageView)
    }

    /** 正文配图：宽高比缓存，避免每次重新测量；点击走 PhotoDialog 预览。 */
    fun bindReviewImage(imageView: ImageView, imageUrl: String?) {
        Glide.with(imageView.context).clear(imageView)
        imageView.setImageDrawable(null)
        imageView.layoutParams = imageView.layoutParams.also { lp ->
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        if (imageUrl.isNullOrBlank()) {
            imageView.visibility = View.GONE
            return
        }
        val imageRequest = ImageLoader.load(imageView.context, imageUrl)
            .apply(sourceImageOptions)
            .addListener(object : RequestListener<Drawable> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: Target<Drawable>,
                    isFirstResource: Boolean,
                ): Boolean = false

                override fun onResourceReady(
                    resource: Drawable,
                    model: Any,
                    target: Target<Drawable>?,
                    dataSource: DataSource,
                    isFirstResource: Boolean,
                ): Boolean {
                    val width = resource.intrinsicWidth
                    val height = resource.intrinsicHeight
                    if (width > 0 && height > 0) {
                        imageSizes[imageUrl] = android.util.Size(width, height)
                    }
                    return false
                }
            })
        imageSizes[imageUrl]?.let { size ->
            val placeholder = ShapeDrawable().apply {
                intrinsicWidth = size.width
                intrinsicHeight = size.height
                paint.color = AndroidColor.TRANSPARENT
            }
            imageRequest.placeholder(placeholder).error(placeholder)
        }
        imageView.visibility = View.VISIBLE
        imageRequest.into(imageView)
    }

    /** 大图预览：旧 PhotoDialog 预览路径保留。 */
    fun openPhoto(imageUrl: String) {
        PhotoDialog(imageUrl, sourceKey).show(activity.supportFragmentManager, "reviewPhoto")
    }

    private data class ReviewResult(
        val items: List<ReviewDetailItem>,
        val nextPageUrl: String?,
        val hasNextPageRule: Boolean,
        val hasReplyUrl: Boolean,
        val source: BaseSource,
    )

    private data class ReplyResult(
        val replies: List<ReviewDetailItem>,
        val page: Int,
        val source: BaseSource,
    )
}

@Composable
fun ReviewDetailSheet(
    controller: ReviewDetailController,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val title = remember(controller.totalCount) {
        context.getString(R.string.review_total_count, controller.totalCount)
    }
    InkBottomSheet(
        visible = true,
        onDismiss = onDismiss,
        title = title,
        state = ComponentVisualState.DEFAULT,
        onRetry = controller::reload,
    ) {
        ReviewDetailBody(controller = controller, onDismiss = onDismiss)
    }
}

@Composable
private fun ReviewDetailBody(controller: ReviewDetailController, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .combinedClickable(onClick = onDismiss)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_baseline_close),
                    contentDescription = context.getString(R.string.close),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        when {
            controller.isLoading && controller.uiItems.isEmpty() -> Row(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.Center,
            ) { InkLoadingDots() }
            controller.firstLoadFailed && controller.uiItems.isEmpty() -> InkEmptyState(
                message = controller.errorMessage ?: context.getString(R.string.content_empty),
                compact = true,
                onAction = controller::reload,
            )
            controller.uiItems.isEmpty() -> InkEmptyState(
                message = context.getString(R.string.content_empty),
                compact = true,
            )
            else -> LazyColumn(Modifier.fillMaxWidth()) {
                items(controller.uiItems) { item ->
                    when (item.itemType) {
                        TYPE_MORE -> ReviewMoreRow(controller, item)
                        else -> ReviewCommentRow(controller, item)
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (controller.hasMore || controller.isLoading) InkLoadingDots()
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCommentRow(controller: ReviewDetailController, item: ReviewUiItem) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            AvatarView(controller = controller, avatar = item.avatar)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.fillMaxWidth()) {
                NameBadgesRow(name = item.name, badges = item.badges, isReply = item.isReply)
                ContentText(content = item.content, replyToName = item.replyToName)
                ReviewImageView(controller = controller, imageUrl = item.imageUrl)
                AudioRow(controller = controller, item = item)
                MetaRow(time = item.time, likeCount = item.likeCount, isReply = item.isReply)
            }
        }
    }
}

@Composable
private fun NameBadgesRow(name: String?, badges: List<String>, isReply: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = name.orEmpty(),
            style = TextStyle(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
            ),
        )
        if (badges.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                badges.forEach { badge -> BadgeChip(badge) }
            }
        }
    }
}

@Composable
private fun BadgeChip(badge: String) {
    val context = LocalContext.current
    if (badge.isAbsUrl() || badge.isDataUrl()) {
        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(24.dpToPx(), 24.dpToPx())
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
            },
            update = { imageView ->
                ImageLoader.load(imageView.context, badge)
                    .apply(RequestOptions().circleCrop())
                    .into(imageView)
            },
        )
    } else {
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(context.getCompatColor(R.color.secondaryText)).copy(alpha = 0.12f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            BasicText(badge, style = TextStyle(fontSize = 11.sp))
        }
    }
}

@Composable
private fun ContentText(content: String?, replyToName: String?) {
    val context = LocalContext.current
    val secondary = context.getCompatColor(R.color.secondaryText)
    val replyPrefix = replyToName.orEmpty().trim()
    val annotated = buildAnnotatedString {
        if (replyPrefix.isNotBlank()) {
            withStyle(SpanStyle(color = Color(secondary))) { append("回复 $replyPrefix：") }
        }
        append(content.orEmpty())
    }
    BasicText(text = annotated, style = TextStyle(fontSize = 14.sp))
}

@Composable
private fun AvatarView(controller: ReviewDetailController, avatar: String?) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(36.dpToPx(), 36.dpToPx())
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
        },
        update = { imageView -> controller.bindAvatar(imageView, avatar) },
    )
}

@Composable
private fun ReviewImageView(controller: ReviewDetailController, imageUrl: String?) {
    if (imageUrl.isNullOrBlank()) return
    Spacer(Modifier.height(6.dp))
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setOnClickListener { controller.openPhoto(imageUrl) }
            }
        },
        update = { imageView -> controller.bindReviewImage(imageView, imageUrl) },
        modifier = Modifier.fillMaxWidth().clickable { controller.openPhoto(imageUrl) },
    )
}

@Composable
private fun AudioRow(controller: ReviewDetailController, item: ReviewUiItem) {
    val audioUrl = item.audioUrl ?: return
    if (audioUrl.isBlank()) return
    val context = LocalContext.current
    val playing = controller.currentAudioUrl == audioUrl && controller.isAudioPlaying
    val preparing = controller.currentAudioUrl == audioUrl && controller.isAudioPreparing
    val label = when {
        playing -> context.getString(R.string.review_pause_audio)
        preparing -> context.getString(R.string.loading)
        else -> context.getString(R.string.review_play_audio)
    }
    Spacer(Modifier.height(6.dp))
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { controller.onAudioClick(audioUrl) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(if (playing) R.drawable.ic_pause_24dp else R.drawable.ic_play_24dp),
            contentDescription = label,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        BasicText(label, style = TextStyle(fontSize = 13.sp))
    }
}

@Composable
private fun MetaRow(time: String?, likeCount: Int?, isReply: Boolean) {
    val context = LocalContext.current
    val accent = context.getCompatColor(R.color.accent)
    val showLikeArea = !isReply || (likeCount != null && likeCount > 0)
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!time.isNullOrBlank()) {
            BasicText(time, style = TextStyle(fontSize = 11.sp, color = Color(accent)))
        }
        Spacer(Modifier.weight(1f))
        if (showLikeArea) {
            BasicText("赞 ${likeCount ?: 0}", style = TextStyle(fontSize = 11.sp, color = Color(accent)))
        }
    }
}

@Composable
private fun ReviewMoreRow(controller: ReviewDetailController, item: ReviewUiItem) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !item.isLoading) { controller.requestReplies(item.parentKey) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.isLoading) {
            InkLoadingDots()
        } else {
            BasicText(
                context.getString(R.string.review_more_replies, item.moreCount),
                style = TextStyle(fontSize = 13.sp),
            )
        }
    }
}

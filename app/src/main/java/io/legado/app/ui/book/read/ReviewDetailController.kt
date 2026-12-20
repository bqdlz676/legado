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
 * 段评详情状态持有者：数据拉取、去重合并、回复折叠展开、语音播放与图片尺寸缓存
 * 全部在本类内完成；Compose 侧只读其暴露的快照状态。与 [ReviewDetailSheet] 同包，
 * 纯搬自旧 ReviewDetailSheet 内联控制器，零逻辑改动。
 */
private const val TYPE_NORMAL = 0
internal const val TYPE_MORE = 1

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

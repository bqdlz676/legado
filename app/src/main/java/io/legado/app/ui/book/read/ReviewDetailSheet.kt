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


/**
 * 段评详情承接件（旧 ReviewDetailDialog 的 Compose 半屏落点）。
 *
 * 旧 DialogFragment 的评论列表、图片/表情富文本、语音、点赞/回复、段评原文对照、
 * JsSource 与规则解析链全部搬迁到本件；形态改为底部半屏（InkBottomSheet 三段定高
 * detent + 磨砂毛玻璃 + 暖金描边 + spring 升起），不再走旧 DialogFragment 滑入。
 */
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

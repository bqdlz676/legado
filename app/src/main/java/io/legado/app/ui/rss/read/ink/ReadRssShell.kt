package io.legado.app.ui.rss.read.ink

import android.widget.ImageView
import androidx.appcompat.widget.AppCompatImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import io.legado.app.R
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.glide.OkHttpModelLoader
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssCaptionSize
import io.legado.app.ui.rss.ink.rssCardRadius
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssPaperBackground
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary
import io.legado.app.ui.rss.ink.rssTitleSize
import io.legado.app.utils.isAbsUrl
import kotlin.math.roundToInt

/**
 * 落文 · RSS 文章阅读页 Compose 新壳（`ReadRssActivity` 宿主）。
 *
 * 旧实现：Activity 内直接挂 pooled WebView 的双 `AndroidView` 槽，标题只进顶栏，正文标题 /
 * 来源 / 时间全靠源 HTML 自带排版；本壳只换外壳与样式注入：绢帛纸底、宋体标题区 + 云灰
 * 细分隔线、首图圆角同尺寸占位、既有动作条原样承接；正文渲染内核（WebView 池化 / JS 注入 /
 * 黑白名单 / Cookie / 外链分流 / 长按存图）一条不动，由宿主把 `webContent` 槽透传进来。
 *
 * 视觉口径（与 RSS 列表壳同一套落文语言，色值 / 字号 / 圆角只读 rss ink kit token）：
 *  - 纸底：[rssPaper] 整页铺底；正文 WebView 内的纸色 / 墨色 / 图片圆角由 VM 样式注入收口；
 *  - 标题区：宋体加大一档 [rssSerifFamily] + [rssTitleSize]，来源 / 时间云灰小字，
 *    收尾 [InkDividerVariant.CLOUD_LINE] 细分隔线；
 *  - 首图：有图才渲染，全宽 16:10 圆角 [rssCardRadius]，加载中 / 失败落既有占位图
 *    [R.drawable.image_rss_article]，槽位尺寸不变不跳；无图不占位、不留空洞；
 *  - 三态：加载 [InkLoadingDots] 居中；失败 [RssErrorState] 可点重试；空正文 [InkEmptyState]；
 *  - 手感：进场淡入 + 轻微上移，弹簧走既有 [InkMotion.revealSpring]，不新造动效体系。
 */
@Composable
fun ReadRssShell(
    title: String,
    sourceName: String?,
    pubDate: String?,
    heroImage: String?,
    origin: String,
    loading: Boolean,
    errorMessage: String?,
    emptyBody: Boolean,
    actions: List<RssTopAction>,
    progress: Int,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    webContent: @Composable () -> Unit,
) {
    // 进场淡入 + 上移：弹簧规格复用 reveal 档；首帧 0 透明度，落定后全不透明。
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, InkMotion.revealSpring())
    }
    val revealOffsetPx = with(LocalDensity.current) { 12.dp.roundToPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .rssPaperBackground(),
    ) {
        RssTopBar(title = title, onBack = onBack, actions = actions)
        ReadRssProgressStrip(progress = progress)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(reveal.value)
                .offset { IntOffset(0, ((1f - reveal.value) * revealOffsetPx).roundToInt()) },
        ) {
            if (!loading && errorMessage == null) {
                ArticleHeader(
                    heroImage = heroImage,
                    origin = origin,
                    title = title,
                    sourceName = sourceName,
                    pubDate = pubDate,
                )
            }
            Box(Modifier.fillMaxSize()) {
                webContent()
                when {
                    loading -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(rssPaper),
                        contentAlignment = Alignment.Center,
                    ) {
                        InkLoadingDots(Modifier.height(20.dp))
                    }

                    errorMessage != null -> RssErrorState(
                        message = errorMessage,
                        onRetry = onRetry,
                        modifier = Modifier.fillMaxSize(),
                    )

                    emptyBody -> InkEmptyState(
                        message = "正文为空",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** 标题区：首图 + 宋体标题 + 来源 / 时间小字 + 云灰细分隔线。 */
@Composable
private fun ArticleHeader(
    heroImage: String?,
    origin: String,
    title: String,
    sourceName: String?,
    pubDate: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap),
    ) {
        if (!heroImage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            ReadRssHeroImage(
                url = heroImage,
                origin = origin,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssTitleSize,
                color = rssInk,
                lineHeight = 26.sp,
            ),
        )
        if (!sourceName.isNullOrBlank() || !pubDate.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!sourceName.isNullOrBlank()) {
                    BasicText(
                        text = sourceName,
                        style = TextStyle(
                            fontFamily = rssBodyFamily,
                            fontSize = rssCaptionSize,
                            color = rssSecondary,
                        ),
                    )
                }
                if (!sourceName.isNullOrBlank() && !pubDate.isNullOrBlank()) {
                    BasicText(
                        text = " · ",
                        style = TextStyle(
                            fontFamily = rssBodyFamily,
                            fontSize = rssCaptionSize,
                            color = rssTertiary,
                        ),
                    )
                }
                if (!pubDate.isNullOrBlank()) {
                    BasicText(
                        text = pubDate,
                        style = TextStyle(
                            fontFamily = rssBodyFamily,
                            fontSize = rssCaptionSize,
                            color = rssTertiary,
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        InkDivider(InkDividerVariant.CLOUD_LINE)
    }
}

/**
 * 首图 · Glide 互操作薄桥，口径回源列表缩略图 / 漫画页图既有管线：
 * 不另起解码器或缓存策略；占位 / 失败同图，槽位由 16:10 比例占住，阅读页不跳不出黑块。
 */
@Composable
private fun ReadRssHeroImage(
    url: String,
    origin: String,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx ->
            AppCompatImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
        },
        update = { iv ->
            val options = RequestOptions()
                .centerCrop()
                .placeholder(R.drawable.image_rss_article)
                .error(R.drawable.image_rss_article)
            // 回源旧适配器口径：网络图挂 sourceOrigin，供 OkHttp 取图解析相对地址 / 请求头。
            if (origin.isNotBlank() && url.isAbsUrl()) {
                options.set(OkHttpModelLoader.sourceOriginOption, origin)
            }
            ImageLoader.load(iv.context, url).apply(options).into(iv)
        },
        onRelease = { iv ->
            Glide.with(iv.context).clear(iv)
        },
        modifier = modifier
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface),
    )
}

/** 顶部加载进度条：既有 3dp 双层条口径，底槽绢帛面、暖金已载段。 */
@Composable
private fun ReadRssProgressStrip(progress: Int) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(rssSurface),
        )
        Box(
            Modifier
                .fillMaxWidth(progress / 100f)
                .height(3.dp)
                .background(rssGold),
        )
    }
}

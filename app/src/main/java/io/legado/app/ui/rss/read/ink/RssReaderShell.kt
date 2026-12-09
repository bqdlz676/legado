package io.legado.app.ui.rss.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.VerticalPageView
import io.legado.app.ui.book.read.vertical.VerticalLayoutEngine
import io.legado.app.ui.book.read.vertical.VerticalLayoutEngineFactory
import io.legado.app.ui.rss.ink.RssEmptyState
import io.legado.app.ui.rss.ink.RssErrorState
import io.legado.app.ui.rss.ink.RssOfflineState
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.ink.RssTopBar
import io.legado.app.ui.rss.ink.rssBodyFamily
import io.legado.app.ui.rss.ink.rssGap
import io.legado.app.ui.rss.ink.rssGold
import io.legado.app.ui.rss.ink.rssInk
import io.legado.app.ui.rss.ink.rssPaper
import io.legado.app.ui.rss.ink.rssSecondary
import io.legado.app.ui.rss.ink.rssSerifFamily
import io.legado.app.ui.rss.ink.rssSurface
import io.legado.app.ui.rss.ink.rssTertiary

/**
 * 落文 · RSS 阅读壳（复用竖排分页引擎，RSS 本地宿主）。
 *
 * 复用口径：正文渲染走与书籍阅读页同一套竖排引擎——[VerticalLayoutEngineFactory] 造引擎、
 * [VerticalLayoutEngine.layout] 竖排分页、[VerticalPageView] 逐页绘制；RSS 文章是纯文本，
 * 由宿主把正文 HTML 剥成纯文本后直接喂引擎，不另写第二套排版引擎。
 *
 * 为什么不直接套 [io.legado.app.ui.book.read.ink.InkReadActivity] / InkReaderShell：
 * 那套壳与控制器把书 / 章 / 页真值绑在全局 ReadBook 单例上（气泡解析、出场扫描写库、
 * 高亮、邻章预载都读 ReadBook）。RSS 文章没有对应 Book / BookChapter，往单例里塞临时书
 * 会污染下一次真实阅读会话；故本壳只复用引擎与自绘 View，状态在 RSS 宿主本地闭环。
 *
 * 边界：纯文本壳不呈现图片 / 视频 / JS 注入页；这些类型仍由旧 ReadRss 助手路由到
 * 图片弹窗 / 视频页（见交付报告“遗留未接线点”）。
 */
@Composable
fun RssReaderShell(
    title: String,
    bodyText: String,
    loading: Boolean,
    errorMessage: String?,
    offline: Boolean,
    starred: Boolean,
    onFavorite: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val engine = remember {
        VerticalLayoutEngineFactory.create(
            viewWidthPx = 0,
            viewHeightPx = 0,
            typeface = InkFonts.viewTypeface,
        )
    }
    val pageView = remember { VerticalPageView(context).apply { typeface = InkFonts.viewTypeface } }
    var progress by remember { mutableStateOf(0f) }
    var viewSize by remember { mutableStateOf(0 to 0) }

    // 正文 / 尺寸就绪后排版：空正文兜底空页，不出空白态；正文变更后重排当前页。
    LaunchedEffect(bodyText, viewSize) {
        val (w, h) = viewSize
        if (w <= 0 || h <= 0) return@LaunchedEffect
        val page = engine.layout(bodyText, w, h, title.ifBlank { null })
        pageView.render(page)
        progress = page?.progress ?: 0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(rssPaper),
    ) {
        RssTopBar(
            title = title.ifBlank { "RSS 阅读" },
            onBack = onBack,
            actions = listOf(
                RssTopAction(label = if (starred) "已藏" else "收藏", onClick = onFavorite),
            ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(engine) {
                    detectTapGestures(onTap = { offset ->
                        val w = viewSize.first.toFloat()
                        if (w <= 0f) return@detectTapGestures
                        when {
                            offset.x < w / 5f -> engine.prev()?.let { pageView.render(it); progress = it.progress }
                            offset.x > w * 4f / 5f -> engine.next()?.let { pageView.render(it); progress = it.progress }
                            // 中区：RSS 壳不挂点字气泡，单击不消费。
                        }
                    })
                },
        ) {
            when {
                loading -> ReaderLoading()
                offline -> RssOfflineState(onRetry = onRetry, modifier = Modifier.fillMaxSize())
                errorMessage != null -> RssErrorState(
                    message = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.fillMaxSize(),
                )
                bodyText.isBlank() -> RssEmptyState(
                    title = "正文为空",
                    subtitle = "该条目未解析出可读正文",
                    actionLabel = onOpenBrowser?.let { "浏览器打开" },
                    onAction = onOpenBrowser,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> AndroidViewHost(pageView, onSize = { w, h -> viewSize = w to h })
            }
        }

        // 底部进度条：暖金已读段 + 云灰未读段，无 Material 底栏实心块。
        ReaderBottomBar(progress = progress, starred = starred, onFavorite = onFavorite)
    }
}

/** 引擎自绘 View 宿主：承接尺寸回调，回传壳层触发重排。 */
@Composable
private fun AndroidViewHost(
    pageView: VerticalPageView,
    onSize: (Int, Int) -> Unit,
) {
    LaunchedEffect(pageView) {
        pageView.onSizeChanged = { w, h -> onSize(w, h) }
        pageView.onTurnAnimEnd = { /* 翻页动画结束复位由 View 内部处理，壳侧无需动作 */ }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { pageView },
        modifier = Modifier.fillMaxSize(),
    )
}

/** 载入中：居中宋体提示 + 暖金细横线，不用 Material 骨架屏。 */
@Composable
private fun ReaderLoading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = "正文载入中",
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = 16.sp, color = rssSecondary),
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.width(40.dp).height(1.dp).background(rssGold))
    }
}

/** 底部条：进度 + 收藏；收藏文案随 starred 切换。 */
@Composable
private fun ReaderBottomBar(
    progress: Float,
    starred: Boolean,
    onFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rssSurface)
            .padding(horizontal = rssGap, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 进度轨道：云灰底，暖金已读段按比例填充。
        Box(
            Modifier
                .weight(1f)
                .height(3.dp)
                .background(rssTertiary.copy(alpha = 0.3f))
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(rssGold),
            )
        }
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = "${(progress * 100).toInt()}%",
            style = TextStyle(fontFamily = rssBodyFamily, fontSize = 12.sp, color = rssSecondary),
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                .background(rssPaper)
                .pointerInput(Unit) { detectTapGestures { onFavorite() } }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            BasicText(
                text = if (starred) "已收藏" else "收藏",
                style = TextStyle(fontFamily = rssSerifFamily, fontSize = 13.sp, color = rssGold),
            )
        }
    }
}

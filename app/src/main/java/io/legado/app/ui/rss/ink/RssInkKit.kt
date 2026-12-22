package io.legado.app.ui.rss.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkHalfSheet
import org.jsoup.Jsoup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 落文 · RSS 域 Compose 新壳共享基座（只服务 rss/ 与 main/rss/ 分区）。
 *
 * 为什么单独立 kit：订阅 / 时间轴 / 阅读 / 收藏 / 调试各壳共用同一套绢帛底、墨色层次、
 * 暖金细线、磨砂面、宋体标题与等宽规则字；色值 / 字号 / 圆角只在此收口一次，各壳不再
 * 内联裸色值。语义色转发阅读页冻结 token [InkTokens]，不在 RSS 域保留第二份色值副本。
 *
 * 适用条件：仅 RSS 域 Compose 壳；旧 View 控制器 / 适配器不读本 kit，避免两套视觉态并存。
 */

// ── 语义色（转发 InkTokens，RSS 侧不另造色值） ──────────────────────────────

/** 绢帛纸底。 */
val rssPaper: Color get() = InkTokens.BG_PAGE

/** 磨砂绢帛面（顶栏 / 卡片 / 按钮背板）。 */
val rssSurface: Color get() = InkTokens.BG_SURFACE

/** 主墨色（源名 / 标题 / 正文）。 */
val rssInk: Color get() = InkTokens.TEXT_PRIMARY

/** 茶褐次级字（分组 / 出处）。 */
val rssSecondary: Color get() = InkTokens.TEXT_SECONDARY

/** 云灰辅助字（时间 / 占位 / 未读数之外的弱标注）。 */
val rssTertiary: Color get() = InkTokens.TEXT_TERTIARY

/** 暖金（书脊细线 / 未读小点 / 强调描边）。 */
val rssGold: Color get() = InkTokens.BRAND_GOLD

/** 朱砂（删除 / 危险动作，仅小面积出现）。 */
val rssCinnabar: Color get() = InkTokens.TEXT_ACCENT

/** 细分隔线（墨色 8% 透）。 */
val rssDivider: Color get() = InkTokens.COLOR_DIVIDER

// ── 字号 / 圆角阶梯（对齐 CardTokens 阶梯，RSS 壳只读引用） ──────────────────

val rssTitleSize = 18.sp
val rssItemTitleSize = 16.sp
val rssBodySize = 14.sp
val rssCaptionSize = 12.sp
val rssMonoSize = 12.sp

/** 条目卡片圆角 16dp；微标签 4dp；动作键 20dp。 */
val rssCardRadius = 16.dp
val rssTagRadius = 4.dp
val rssButtonRadius = 20.dp

/** 卡片纵向间距 12dp。 */
val rssGap = 12.dp

// ── 字体族 ────────────────────────────────────────────────────────────────

/** 宋体标题族；未注入内置子集时回落系统 serif。 */
val rssSerifFamily: FontFamily get() = InkFonts.composeTitleFamily

/** 正文宋体族。 */
val rssBodyFamily: FontFamily get() = InkFonts.composeFamily

/** 等宽族（规则 / 日志 / 响应正文）。 */
val rssMonoFamily: FontFamily get() = InkFonts.composeMonoFamily

// ── 基座修饰符与基础组件 ───────────────────────────────────────────────────

/** 绢帛纸底：整页背景，叠一层极淡暖金顶线，不用 Material elevation 投影。 */
fun Modifier.rssPaperBackground(): Modifier = this
    .background(rssPaper)

/** 绢帛内容面：磨砂感浅色块，圆角 16dp；不靠边线拉开层次。 */
@Composable
fun RssSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface),
    ) {
        content()
    }
}

/**
 * 暖金未读小点：3dp 实心金圆，替代旧版红色角标；只表达“未读 / 待办”，不承载数字。
 * 适用：订阅源条目右侧、收藏条目未读标记。
 */
@Composable
fun RssGoldDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(7.dp)
            .clip(RoundedCornerShape(50))
            .background(rssGold),
    )
}

/** RSS 域顶栏：左侧返回、中间宋体标题、右侧动作槽；磨砂绢帛面，无 Material 水波纹。
 *  外露动作最多取前 3 个（刷新 / 收藏 / 分享等主动作），其余收进「更多」半屏，避免窄屏动作拥挤。 */
@Composable
fun RssTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: List<RssTopAction> = emptyList(),
) {
    var moreOpen by remember { mutableStateOf(false) }
    val primary = actions.take(3)
    val overflow = actions.drop(3)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rssSurface)
            .padding(horizontal = rssGap, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RssTopIconButton(label = stringResource(R.string.back), onClick = onBack)
            Spacer(Modifier.width(8.dp))
        }
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssTitleSize,
                color = rssInk,
            ),
            modifier = Modifier.weight(1f),
        )
        primary.forEach { action ->
            RssTopIconButton(label = action.label, onClick = action.onClick, danger = action.danger)
            Spacer(Modifier.width(4.dp))
        }
        if (overflow.isNotEmpty()) {
            RssTopIconButton(
                label = stringResource(R.string.rss_read_more),
                onClick = { moreOpen = true },
            )
        }
    }
    if (moreOpen) {
        InkHalfSheet(
            visible = true,
            onDismiss = { moreOpen = false },
            title = stringResource(R.string.rss_read_more),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    overflow.forEach { action ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(rssCardRadius))
                                .background(rssPaper)
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                ) {
                                    action.onClick()
                                    moreOpen = false
                                }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = action.label
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            BasicText(
                                text = action.label,
                                style = TextStyle(
                                    fontFamily = rssBodyFamily,
                                    fontSize = rssBodySize,
                                    color = if (action.danger) rssCinnabar else rssInk,
                                ),
                            )
                        }
                    }
                }
            },
        )
    }
}

/** 顶栏动作槽位声明：label 为可见文案，danger 为朱砂着色（删除类）。 */
data class RssTopAction(
    val label: String,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

/** 顶栏小按钮：描边圆角 20dp， indication 置空禁用默认水波纹。 */
@Composable
private fun RssTopIconButton(
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val tint = if (danger) rssCinnabar else rssSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(rssButtonRadius))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onClick() }
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = rssBodyFamily,
                fontSize = rssCaptionSize,
                color = tint,
            ),
        )
    }
}

/**
 * 动作键：绢帛描边圆角 20dp，暖金文字；危险动作传 [danger] 着朱砂。
 * 适用：空态 / 失败态的重试、收藏、打开浏览器等主动作。
 */
@Composable
fun RssActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val tint = if (danger) rssCinnabar else rssGold
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(rssButtonRadius))
            .background(rssSurface)
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssBodySize,
                color = tint,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** 空态 / 占位画面：绢帛居中，宋体主文案 + 云灰引导语 + 可选主动作。 */
@Composable
fun RssEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // BasicText 无 textAlign 形参，对齐口径放入 TextStyle 内
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = rssSerifFamily,
                fontSize = rssTitleSize,
                color = rssInk,
                textAlign = TextAlign.Center,
            ),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = subtitle,
            style = TextStyle(
                fontFamily = rssBodyFamily,
                fontSize = rssCaptionSize,
                color = rssTertiary,
                textAlign = TextAlign.Center,
            ),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            RssActionButton(label = actionLabel, onClick = onAction)
        }
    }
}

/**
 * 拉取 / 解析失败整页兜底：列表为空且无法载入时呈现；本地仍有旧条目时改用 [RssErrorBanner]
 * 顶部轻提示，不整屏打断浏览。
 */
@Composable
fun RssErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = stringResource(R.string.rss_error_load_failed),
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = rssTitleSize, color = rssCinnabar),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = message.ifBlank { stringResource(R.string.rss_error_unknown) },
            style = TextStyle(
                fontFamily = rssMonoFamily,
                fontSize = rssMonoSize,
                color = rssSecondary,
                textAlign = TextAlign.Center,
            ),
        )
        Spacer(Modifier.height(16.dp))
        RssActionButton(label = stringResource(R.string.rss_retry), onClick = onRetry)
    }
}

/**
 * 离线整页空态：仅在本地无缓存条目时呈现；有缓存时改用 [RssOfflineBanner] 叠在列表顶部。
 * 不区分弱网 / 断网，统一兜底文案。
 */
@Composable
fun RssOfflineState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RssEmptyState(
        title = stringResource(R.string.rss_offline_title),
        subtitle = stringResource(R.string.rss_offline_subtitle),
        actionLabel = stringResource(R.string.rss_retry),
        onAction = onRetry,
        modifier = modifier,
    )
}

/**
 * 离线轻提示条：本地已有缓存条目时叠在列表顶部，不遮挡书卷列表；附重试入口。
 * 为什么不整屏：缓存可看优先，断网只打断“刷新”，不打断“浏览”。
 */
@Composable
fun RssOfflineBanner(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    StatusBanner(
        tone = rssSecondary,
        message = stringResource(R.string.rss_offline_banner),
        onRetry = onRetry,
        modifier = modifier,
    )
}

/**
 * 错误轻提示条：拉取 / 解析出错但本地仍有旧条目时叠在列表顶部，不整屏打断浏览。
 * 适用：列表非空的文章 / 收藏 / 订阅源列表；列表为空时仍用 [RssErrorState] 整页兜底。
 */
@Composable
fun RssErrorBanner(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    StatusBanner(
        tone = rssCinnabar,
        message = message.ifBlank { stringResource(R.string.rss_error_load_failed) },
        onRetry = onRetry,
        modifier = modifier,
    )
}

/** 提示条内芯：状态色小圆点 + 说明文案 + 右侧重试热区；无 Material ripple。 */
@Composable
private fun StatusBanner(
    tone: Color,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = rssGap, vertical = 6.dp)
            .clip(RoundedCornerShape(rssCardRadius))
            .background(rssSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(tone))
        Spacer(Modifier.width(10.dp))
        BasicText(
            text = message,
            style = TextStyle(fontFamily = rssBodyFamily, fontSize = rssCaptionSize, color = rssSecondary),
            modifier = Modifier.weight(1f),
        )
        BasicText(
            text = stringResource(R.string.rss_retry),
            style = TextStyle(fontFamily = rssBodyFamily, fontSize = rssCaptionSize, color = rssGold),
            modifier = Modifier
                .clip(RoundedCornerShape(rssTagRadius))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                ) { onRetry() }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** 分组 / 日期小节标题：茶褐小字，前置暖金短竖线。 */
@Composable
fun RssSectionHeader(
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = rssGap, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(14.dp)
                .background(rssGold),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = label,
            style = TextStyle(fontFamily = rssSerifFamily, fontSize = rssCaptionSize, color = rssSecondary),
        )
    }
}

// ── 纯文本 / 时间工具 ──────────────────────────────────────────────────────

/**
 * 把 RSS 正文 HTML 压成竖排可读纯文本：段落按块换行，去脚本 / 样式 / 多余空白。
 * 为什么用 Jsoup 而非正则：HTML 标签嵌套不规则，正则剥标签易残留实体与断行；Jsoup 按
 * DOM 取 wholeText 最稳。图片 / 视频在纯文本壳内不呈现，回退旧 WebView 路径（见交付报告）。
 */
fun stripHtmlToText(html: String?): String {
    if (html.isNullOrBlank()) return ""
    return runCatching {
        val doc = Jsoup.parse(html)
        doc.select("script,style,noscript").remove()
        // body() 返回非空 Element，去掉恒左非空的 Elvis 兜底。
        val body = doc.body()
        body.wholeText()
            .replace(Regex("\\r\\n?"), "\n")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }.getOrDefault(html.trim())
}

private val rssTimeFormat by lazy {
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
}

/** 最近更新时间：0 时间戳回退“从未更新”；超长历史只显示日期。 */
fun formatUpdateTime(timeMs: Long): String {
    if (timeMs <= 0L) return "从未更新"
    return rssTimeFormat.format(Date(timeMs))
}

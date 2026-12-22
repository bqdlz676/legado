package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.annot.AnnotationCornerIcon
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 阅读页 Compose 壳 · 顶栏 / 底工具条 / 三态覆盖层（本单壳层件）。
 *
 * 〔边界〕排版引擎 ReadView / ParagraphReadView / InkView / InkMoodView 一行未动，
 * 仍由宿主 Activity 经 AndroidView 包裹上屏；本件只画壳：返回 / 书名 / 章节名 / 进度 /
 * 更多的顶栏，目录 / 进度 / 夜间 / 字号 / 听书 / 菜单的底工具条，以及加载 / 失败 / 空章
 * 三档屏内兜底。颜色只从 [LocalSkin.current.palette] 与 [ComponentTokens] 取，
 * 不写裸 hex；触点统一走 [InkIconButton] 墨触，不启用 Material ripple。
 *
 * 〔状态源〕章 / 页 / 进度 / 日夜真值唯一在 ReadBook / ReadBookConfig / AppConfig，
 * 本件不持有第二份镜像；入参由宿主 Activity 透传，回调直接回宿主既有方法，不新增 VM 依赖。
 */

/** 阅读壳三态：加载中 / 失败 / 空章 / 就绪。READY 不遮正文，其余三档必须屏内出画面，不许空白。 */
enum class ReaderChromeLoadState {
    LOADING,
    FAILED,
    EMPTY,
    READY,
}

/**
 * 阅读顶栏：返回（左）→ 书名 / 章节名（中，可点回书籍信息）→ 进度文字 → 更多（右）。
 *
 * @param visible 菜单在场态；false 时整栏不进入组合树（等价旧壳 GONE）。
 * @param bookTitle 书名，取自 ReadBook.book?.name。
 * @param chapterTitle 当前章节名，取自 ReadBook.curTextChapter?.title。
 * @param progressText 进度文案（章 / 页口径由宿主格式化）。
 */
@Composable
fun ReaderTopBar(
    visible: Boolean,
    bookTitle: String,
    chapterTitle: String,
    progressText: String,
    onBack: () -> Unit,
    onBookInfo: () -> Unit,
    onMore: () -> Unit,
    annotationEnabled: Boolean = false,
    annotationHasNote: Boolean = false,
    onAnnotationToggle: (() -> Unit)? = null,
    onAnnotationLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val palette = LocalSkin.current.palette
    val shape = RoundedCornerShape(ComponentTokens.sheetRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .frostGlass(shape = shape)
            .background(ComponentTokens.bgSurface.copy(alpha = ComponentTokens.surfaceTintAlpha), shape)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), shape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // BarLabel 本身就是墨触基类 [InkIconButton] 的包装，外面再套一层等于双重点击域；
        // 这里直接把 onClick 交给 BarLabel（原写法漏传 onClick，编译不过）。
        BarLabel(
            text = LocalContext.current.getString(R.string.back),
            onClick = onBack,
            color = Color(palette.textSecondary),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        ) {
            InkIconButton(onClick = onBookInfo) {
                BasicText(
                    text = bookTitle.ifBlank { " " },
                    // 标题角色：族 / 字重 / 字距取自 TITLE token；15sp 为顶栏既有字号覆盖。
                    style = TypographyTokens.toTextStyle(
                        TypographyTokens.TITLE,
                        Color(palette.textPrimary),
                        sizeSp = 15f,
                    ),
                )
            }
            if (chapterTitle.isNotBlank()) {
                BasicText(
                    text = chapterTitle,
                    // 正文角色：族 / 字距取自 BODY token；13sp 为副行既有字号覆盖。
                    style = TypographyTokens.toTextStyle(
                        TypographyTokens.BODY,
                        Color(palette.textSecondary),
                        sizeSp = 13f,
                    ),
                )
            }
        }
        if (progressText.isNotBlank()) {
            BasicText(
                text = progressText,
                // 数字 / 年份角色：tnum 等宽数字特性取自 NUMBER token；12sp 为既有字号覆盖。
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.NUMBER,
                    Color(palette.textTertiary),
                    sizeSp = 12f,
                ),
            )
        }
        // 章句注释入口（规格 §8）：无注置灰 / 有注石青；长按弹注本选择面板。
        if (onAnnotationToggle != null) {
            AnnotationCornerIcon(
                enabled = annotationEnabled,
                hasNote = annotationHasNote,
                onClick = onAnnotationToggle,
                onLongClick = onAnnotationLongClick ?: onAnnotationToggle,
            )
        }
        BarLabel(
            text = LocalContext.current.getString(R.string.reader_menu_more),
            onClick = onMore,
            color = Color(palette.textSecondary),
        )
    }
}

/**
 * 阅读底工具条：目录 / 进度轨道 / 夜间 / 字号 / 听书 / 菜单。
 *
 * @param visible 菜单在场态；false 时整条不进入组合树。
 * @param progress 0..1 进度，轨道金线 + 朱砂点由本件自绘。
 * @param nightActive 当前是否夜间档，决定夜间条目文案。
 * @param ttsLabel 听书入口文案（朗读 / 暂停 / 续播由宿主按朗读状态给定）。
 * @param onTtsLongClick 听书长按直达朗读面板；null 不挂长按。
 */
@Composable
fun ReaderBottomToolbar(
    visible: Boolean,
    progress: Float,
    nightActive: Boolean,
    ttsLabel: String,
    onCatalog: () -> Unit,
    onSeek: (Float) -> Unit,
    onNight: () -> Unit,
    onFont: () -> Unit,
    onTts: () -> Unit,
    onTtsLongClick: (() -> Unit)?,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val palette = LocalSkin.current.palette
    val context = LocalContext.current
    val shape = RoundedCornerShape(
        topStart = ComponentTokens.sheetRadius,
        topEnd = ComponentTokens.sheetRadius,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(InkTokens.BOTTOM_BAR_HEIGHT)
            .frostGlass(shape = shape)
            .background(ComponentTokens.bgSurface.copy(alpha = ComponentTokens.surfaceTintAlpha), shape)
            .border(ComponentTokens.borderWidth, Color(palette.gold1), shape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BarLabel(
            context.getString(R.string.chapter_list),
            onClick = onCatalog,
            testTag = "ll_catalog",
        )
        ProgressTrack(
            progress = progress,
            onSeek = onSeek,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
        )
        BarLabel(
            if (nightActive) context.getString(R.string.day) else context.getString(R.string.night),
            onClick = onNight,
        )
        BarLabel(
            context.getString(R.string.text_font),
            onClick = onFont,
            testTag = "ll_font",
        )
        BarLabel(
            ttsLabel,
            onClick = onTts,
            onLongClick = onTtsLongClick,
            testTag = "ll_read_aloud",
        )
        BarLabel(
            context.getString(R.string.reader_menu_more),
            onClick = onMenu,
        )
    }
}

/** 进度轨道：蚕丝金线 + 朱砂圆点，点按轨道直跳；笔法与既有 [InkBottomBar] 轨道同口径。 */
@Composable
private fun ProgressTrack(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var trackWidth by remember { mutableStateOf(1f) }
    val clamped = progress.coerceIn(0f, 1f)
    val dotRadius = 5.dp
    val palette = LocalSkin.current.palette

    Box(
        modifier = modifier
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = if (trackWidth > 0f) {
                        (offset.x / trackWidth).coerceIn(0f, 1f)
                    } else 0f
                    onSeek(fraction)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(
            modifier = Modifier.fillMaxWidth().height(10.dp),
            onDraw = {
                trackWidth = size.width
                val cy = size.height / 2f
                val lineH = 2.dp.toPx()
                drawLine(
                    color = Color(palette.gold1).copy(alpha = 0.5f),
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = lineH,
                )
                drawLine(
                    color = Color(palette.gold1),
                    start = Offset(0f, cy),
                    end = Offset(size.width * clamped, cy),
                    strokeWidth = lineH,
                )
                val cx = (trackWidth * clamped)
                    .coerceIn(dotRadius.toPx(), trackWidth - dotRadius.toPx())
                drawCircle(
                    color = ComponentTokens.textAccent,
                    radius = dotRadius.toPx(),
                    center = Offset(cx, cy),
                )
            },
        )
    }
}

/**
 * 三态兜底覆盖层：加载中 / 失败（可重试）/ 空章；READY 直接摘子树，不遮正文。
 * 失败文案取宿主回传的错误信息，为空回落通用失败语，不允许空气泡 / 空白态。
 */
@Composable
fun ReaderStateOverlay(
    state: ReaderChromeLoadState,
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == ReaderChromeLoadState.READY) return
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            // A-12：加载态给章节骨架灰条（占位行高，不猜内容、不出假文字）；灰条取组件库 skeletonShade 档。
            ReaderChromeLoadState.LOADING -> Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                listOf(0.9f, 0.85f, 0.88f, 0.6f).forEach { fraction ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(14.dp)
                            .background(
                                ComponentTokens.skeletonShade,
                                RoundedCornerShape(ComponentTokens.buttonRadius),
                            ),
                    )
                }
            }

            ReaderChromeLoadState.FAILED -> InkEmptyState(
                message = message?.takeIf { it.isNotBlank() } ?: "内容加载失败，请重试",
                actionLabel = LocalContext.current.getString(R.string.retry),
                onAction = onRetry,
            )

            ReaderChromeLoadState.EMPTY -> InkEmptyState(message = "本章暂无内容")

            ReaderChromeLoadState.READY -> Unit
        }
    }
}

/** 工具条条目：墨触基类 [InkIconButton] 全宽适配，文案口径同底栏既有条目。 */
@Composable
private fun BarLabel(
    text: String,
    onClick: () -> Unit,
    color: Color = ComponentTokens.textSecondary,
    onLongClick: (() -> Unit)? = null,
    testTag: String? = null,
) {
    InkIconButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 10.dp),
    ) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
            BasicText(
                text = text,
                style = TextStyle(
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    fontSize = ComponentTokens.fontSize13,
                    color = color,
                ),
            )
        }
    }
}

/**
 * 阅读壳 · 顶栏次级动作行承接件（章节链接 / 书源动作 / 自定义按钮）。
 *
 * 〔边界〕业务链原样透传：条目点击 / 长按收口到宿主既有方法，本件只画行。章节链接照旧壳
 * showReadTitleChapterNameOnly 门控——开启时收起 URL 动作；本地书不挂链接（宿主侧判空回传）。
 * 颜色只取 [ComponentTokens] 与 [LocalSkin.current.palette]，不写裸 hex；命中区外扩到最小触控档。
 *
 * @param chapterUrl 当前章节绝对链接，本地书 / 未就绪为 null，null 不挂链接条目。
 * @param sourceLabel 书源名，缺省回落通用书源文案（宿主兜底）。
 * @param sourceVisible 书源动作在场态；本地书宿主回传 false。
 * @param customVisible 自定义按钮在场态；书源未配 customButton 时宿主回传 false。
 * @param chapterNameOnly 旧壳 showReadTitleChapterNameOnly 镜像；true 时收起章节 URL 动作。
 */
@Composable
fun ReaderTopActionRow(
    visible: Boolean,
    chapterUrl: String?,
    sourceLabel: String,
    sourceVisible: Boolean,
    customVisible: Boolean,
    chapterNameOnly: Boolean,
    onUrlClick: () -> Unit,
    onUrlLongClick: () -> Unit,
    onSourceClick: () -> Unit,
    onCustomClick: () -> Unit,
    onCustomLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        if (!chapterNameOnly && chapterUrl != null) {
            InkIconButton(
                onClick = onUrlClick,
                onLongClick = onUrlLongClick,
            ) {
                TopActionLabel(
                    text = chapterUrl,
                    color = ComponentTokens.textTertiary,
                    fontSize = ComponentTokens.fontSize11,
                )
            }
        }
        if (sourceVisible) {
            InkIconButton(onClick = onSourceClick) {
                TopActionLabel(
                    text = sourceLabel,
                    color = ComponentTokens.brandGold,
                    fontSize = ComponentTokens.fontSize12,
                )
            }
        }
        if (customVisible) {
            InkIconButton(
                onClick = onCustomClick,
                onLongClick = onCustomLongClick,
            ) {
                TopActionLabel(
                    text = LocalContext.current.getString(R.string.book_source),
                    color = ComponentTokens.textAccent,
                    fontSize = ComponentTokens.fontSize12,
                )
            }
        }
    }
}

/** 顶栏次级动作文案：命中区外扩到 [ComponentSystemParams.MIN_TOUCH_TARGET_DP] 触控下限。 */
@Composable
private fun TopActionLabel(text: String, color: Color, fontSize: TextUnit) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            fontSize = fontSize,
            color = color,
        ),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

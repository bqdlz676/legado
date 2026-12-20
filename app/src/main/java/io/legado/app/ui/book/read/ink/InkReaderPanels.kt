package io.legado.app.ui.book.read.ink

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.contract.ComponentSystemParams
import kotlin.math.roundToInt

/**
 * 阅读壳 · 翻页方式选择半屏（本单壳层件）。
 *
 * 枚举与五档口径复用既有 [InkPageAnim]（覆盖 / 滑动 / 仿真 / 滚动 / 无动画），不新增
 * 旧实现不存在的第六种动画；选中码回传宿主，由宿主走既有 `Book.setPageAnim` +
 * `readView.upPageAnim()` 装配保留件 PageDelegate。本件不碰引擎内部，不持 Activity 引用。
 *
 * @param visible 面板在场态；false 时不组合遮罩与条目。
 * @param currentCode 当前翻页动画码（对齐 [InkPageAnim.code]）。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onSelect 选中某一档，回传动画码；宿主落盘并重装配翻页委托。
 */
@Composable
fun InkPageTurnSheet(
    visible: Boolean,
    currentCode: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    if (!visible) return

    // 返回键层级裁决：面板在场先关面板，不落到 Activity 退出阅读（与既有半屏同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    val context = LocalContext.current
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = context.getString(R.string.page_anim),
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InkPageAnim.entries.forEach { anim ->
                    val selected = anim.code == currentCode
                    PageTurnRow(
                        label = pageAnimLabel(anim.code, context),
                        selected = selected,
                        onClick = { onSelect(anim.code) },
                    )
                }
            }
        },
    )
}

/** 单档行：条目文案 + 选中朱砂勾；墨触基类 [InkIconButton] 全宽铺满。 */
@Composable
private fun PageTurnRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    InkIconButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        BasicText(
            text = if (selected) "✓ $label" else label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize15,
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.textPrimary,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        )
    }
}

/** 动画码 → 中文文案；未收录码回落「无动画」，与 [InkPageAnim.fromCode] 兜底口径一致。 */
private fun pageAnimLabel(code: Int, context: Context): String = when (InkPageAnim.fromCode(code)) {
    InkPageAnim.Cover -> context.getString(R.string.page_anim_cover)
    InkPageAnim.Slide -> context.getString(R.string.page_anim_slide)
    InkPageAnim.Simulation -> context.getString(R.string.page_anim_simulation)
    InkPageAnim.Scroll -> context.getString(R.string.page_anim_scroll)
    InkPageAnim.None -> context.getString(R.string.page_anim_none)
}

/**
 * 阅读壳 · 旧菜单动作行承接件（上一章 / 下一章 / 搜索 / 自动翻页 / 替换规则 / 备忘）。
 *
 * 〔边界〕业务链原样透传：章导航走 ReadBook 模型，搜索 / 自动翻页 / 替换规则 / 备忘收口到宿主
 * 既有方法；本件只画行，不持 Activity 引用，不新增 VM 依赖。备忘条目照旧壳偏好 showBookMemo
 * 门控：关闭时该节点不进入组合树（等价旧 GONE）。触点统一外扩到 [ComponentSystemParams.MIN_TOUCH_TARGET_DP]。
 */
@Composable
fun ReaderActionRow(
    visible: Boolean,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    autoPageActive: Boolean,
    memoVisible: Boolean,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSearch: () -> Unit,
    onAutoPage: () -> Unit,
    onReplaceRule: () -> Unit,
    onShowMemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val context = LocalContext.current
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        InkIconButton(onClick = onPrevChapter, enabled = prevEnabled) {
            ActionRowLabel(
                context.getString(R.string.previous_chapter),
                chapterNavColor(prevEnabled),
            )
        }
        InkIconButton(onClick = onNextChapter, enabled = nextEnabled) {
            ActionRowLabel(
                context.getString(R.string.next_chapter),
                chapterNavColor(nextEnabled),
            )
        }
        InkIconButton(onClick = onSearch) {
            ActionRowLabel(context.getString(R.string.search))
        }
        InkIconButton(onClick = onAutoPage) {
            ActionRowLabel(
                if (autoPageActive) context.getString(R.string.auto_next_page_stop)
                else context.getString(R.string.auto_next_page),
            )
        }
        InkIconButton(onClick = onReplaceRule) {
            ActionRowLabel(context.getString(R.string.menu_replace_rule))
        }
        if (memoVisible) {
            InkIconButton(
                onClick = onShowMemo,
                modifier = Modifier.testTag("ll_memo"),
            ) {
                ActionRowLabel(context.getString(R.string.book_memo))
            }
        }
    }
}

/** 亮度滑杆取值上限：旧 seek_brightness max 255，取值口径照旧版不动。 */
private const val BRIGHTNESS_MAX = 255

/**
 * 阅读壳 · 旧 ll_brightness 竖向亮度条承接件：顶部自动亮度开关、中部竖向滑杆、底部贴边方位切换。
 *
 * 〔边界〕取值 0..255 照旧版；拖动即改屏亮，松手写回偏好。自动亮度开启时滑杆禁用（旧
 * upBrightnessState 口径）。底色取 ComponentTokens.bgOverlay 磨砂面，金饰走 brandGold 令牌，
 * 不写裸 hex。业务链（setScreenBrightness / 偏好回写）仍在宿主，本件只画条与回调。
 */
@Composable
fun ReaderBrightnessPanel(
    visible: Boolean,
    progress: Int,
    auto: Boolean,
    vwPosRight: Boolean,
    onAutoToggle: () -> Unit,
    onPosToggle: () -> Unit,
    onProgress: (Int) -> Unit,
    onStop: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val sliderEnabled = !auto
    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .background(ComponentTokens.bgOverlay, RoundedCornerShape(8.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        InkIconButton(onClick = onAutoToggle) {
            Image(
                painter = painterResource(R.drawable.ic_brightness_auto),
                contentDescription = LocalContext.current.getString(R.string.brightness_auto),
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(
                    if (auto) ComponentTokens.brandGold else ComponentTokens.textTertiary,
                ),
            )
        }
        BrightnessSlider(
            progress = progress,
            enabled = sliderEnabled,
            onProgress = onProgress,
            onStop = onStop,
        )
        InkIconButton(onClick = onPosToggle) {
            Image(
                painter = painterResource(R.drawable.ic_swap_horiz),
                contentDescription = LocalContext.current.getString(R.string.adjust_pos),
                modifier = Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(ComponentTokens.textSecondary),
            )
        }
    }
}

/**
 * 竖向自绘亮度滑杆（旧 AppCompatSeekBar rotation -90 的 Compose 承接；仓内无 material Slider，
 * 轨道 / 圆点按既有 ProgressTrack 笔法自绘）。顶部为满亮 255、底部为 0，映射同旧旋转方向。
 */
@Composable
private fun BrightnessSlider(
    progress: Int,
    enabled: Boolean,
    onProgress: (Int) -> Unit,
    onStop: (Int) -> Unit,
) {
    var trackHeightPx by remember { mutableStateOf(1f) }
    val fraction = progress.coerceIn(0, BRIGHTNESS_MAX) / BRIGHTNESS_MAX.toFloat()
    val dotRadius = 5.dp

    Box(
        modifier = Modifier
            .width(24.dp)
            .height(120.dp)
            .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1).toFloat() }
            // 点按轨道直跳：单独 pointerInput，避免与拖拽识别在同一作用域互相抢占。
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val target = progressFromY(offset.y, trackHeightPx)
                    onProgress(target)
                    onStop(target)
                }
            }
            // 竖向拖拽：按 change.position 绝对坐标映射，不按增量累加，避免拖程漂移。
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var pending = progress
                detectDragGestures(
                    onDragStart = { start ->
                        pending = progressFromY(start.y, trackHeightPx)
                        onProgress(pending)
                    },
                    onDrag = { change, _ ->
                        pending = progressFromY(change.position.y, trackHeightPx)
                        onProgress(pending)
                    },
                    onDragEnd = { onStop(pending) },
                    onDragCancel = { onStop(pending) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val lineW = 2.dp.toPx()
            // 蚕丝金线轨道（金饰半透），与底栏进度轨道同笔法。
            drawLine(
                color = ComponentTokens.brandGold.copy(alpha = 0.5f),
                start = Offset(cx, 0f),
                end = Offset(cx, size.height),
                strokeWidth = lineW,
            )
            // 已亮段自顶向下（旧旋转 -90：左端映射到顶端，左端为低值 → 顶端为高值）。
            val filledH = size.height * fraction
            drawLine(
                color = ComponentTokens.brandGold,
                start = Offset(cx, 0f),
                end = Offset(cx, filledH),
                strokeWidth = lineW,
            )
            val thumbY = (size.height * (1f - fraction))
                .coerceIn(dotRadius.toPx(), size.height - dotRadius.toPx())
            drawCircle(
                color = ComponentTokens.textAccent,
                radius = dotRadius.toPx(),
                center = Offset(cx, thumbY),
            )
        }
    }
}

/** 纵向坐标 → 0..255 亮度进度：顶端满亮、底端归零（旧 seekbar rotation -90 方向）。 */
private fun progressFromY(y: Float, heightPx: Float): Int {
    val fraction = (1f - y / heightPx).coerceIn(0f, 1f)
    return (fraction * BRIGHTNESS_MAX).roundToInt()
}

/** 章导航标签色：旧 Selector.colorBuild() 可用态取基线令牌色，禁用态降到 0.4f 透明度。 */
@Composable
private fun chapterNavColor(enabled: Boolean): Color =
    if (enabled) ComponentTokens.textSecondary else ComponentTokens.textSecondary.copy(alpha = 0.4f)

/** 动作行标签：墨触基类内文案，命中区外扩到最小触控档。 */
@Composable
private fun ActionRowLabel(text: String, color: Color = ComponentTokens.textSecondary) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = ComponentTokens.fontSize12,
            color = color,
        ),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
    )
}

package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 视图层控件族 · 归并自旧 view / popup 布局：
 *  - [InkSeekRow]：`view_detail_seek_bar`（标题 + 减号 + 滑杆 + 加号 + 数值）、
 *    `view_preference_seekbar`（偏好滑杆行）、`popup_seek_bar`（音频速度滑杆弹窗）；
 *  - [InkLoadMoreFooter]：`view_load_more`（列表加载更多脚）；
 *  - [InkTabRow]：`view_tab_layout`（章节页签）；
 *  - [InkIntroParagraph]：`view_book_intro`（可选中简介段落）；
 *  - [InkActionGrid]：`popup_action`（横向换行动作弹窗底座）；
 *  - [InkKeyboardToolRow]：`popup_keyboard_tool`（编辑器工具条）。
 *
 * 形参口径：只收状态值与回调 lambda，不接 Context / ViewModel / SharedPreferences / Room / Bitmap；
 * 颜色只取 [ComponentTokens] / [LocalSkin] 当前皮肤色板，不内联 hex，不引 Material ripple。
 */

/** 滑杆行状态：[value] 已夹取在 [min, max] 内；[step] 为减 / 加号步进。 */
@Composable
fun InkSeekRow(
    title: String,
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    step: Int = 1,
    valueLabel: String? = null,
) {
    val clamped = value.coerceIn(min, max)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp),
        )
        Spacer(Modifier.width(8.dp))
        StepButton(label = "−", enabled = clamped > min) {
            onValueChange((clamped - step).coerceIn(min, max))
        }
        SeekTrack(
            value = clamped,
            min = min,
            max = max,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
        )
        StepButton(label = "+", enabled = clamped < max) {
            onValueChange((clamped + step).coerceIn(min, max))
        }
        BasicText(
            text = valueLabel ?: clamped.toString(),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            modifier = Modifier.width(36.dp).padding(start = 8.dp),
        )
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val gesture = rememberInkGesture(enabled = enabled, onClick = onClick)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                fontSize = 18.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun SeekTrack(
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：轨道 / 拖动圆点底色与金边随皮肤走
    val palette = LocalSkin.current.palette
    val span = (max - min).coerceAtLeast(1)
    val fraction = ((value - min).toFloat() / span).coerceIn(0f, 1f)
    var trackWidth by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .heightIn(min = 25.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(min, max) {
                detectHorizontalDragGestures { change, _ ->
                    if (trackWidth <= 0) return@detectHorizontalDragGestures
                    val next = (min + (change.position.x / trackWidth.toFloat() * span)).toInt()
                        .coerceIn(min, max)
                    onValueChange(next)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                // 未播轨道：皮肤细金边槽 strokeHairline（承旧暖金描边口径，不再另算 alpha）
                .background(Color(palette.strokeHairline)),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.brandCopper),
        )
        val thumbStart = with(LocalDensity.current) {
            (fraction * trackWidth).coerceAtLeast(0f).toDp()
        }
        Box(
            Modifier
                .padding(start = thumbStart)
                .size(16.dp)
                .clip(RoundedCornerShape(50))
                // 拖动圆点取皮肤主字色；描边取皮肤细金边槽
                .background(Color(palette.textPrimary))
                .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(50)),
        )
    }
}

/** 加载更多脚状态：[LOADING] 画旋转点位，[TEXT] 画一行提示，[GONE] 不占位。 */
enum class LoadMoreState { LOADING, TEXT, GONE }

@Composable
fun InkLoadMoreFooter(
    state: LoadMoreState,
    modifier: Modifier = Modifier,
    text: String = "",
) {
    // 取当前皮肤色板：加载底盘辉光随皮肤暖金槽走
    val palette = LocalSkin.current.palette
    if (state == LoadMoreState.GONE) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            LoadMoreState.LOADING -> Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(50))
                    // 加载底盘：暖金辉光槽 glowWarm（承旧金 16% 微光；槽位自带半透，不再件内复乘 alpha）
                    .background(Color(palette.glowWarm)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "···",
                    style = TextStyle(
                        color = ComponentTokens.brandGold,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
            LoadMoreState.TEXT -> BasicText(
                text = text.ifBlank { "加载状态" },
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            LoadMoreState.GONE -> Unit
        }
    }
}

/** 章节页签：等宽横排，选中档暖金下划线。 */
@Composable
fun InkTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val gesture = rememberInkGesture(enabled = true, onClick = { onSelect(index) })
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(gesture.gestureModifier)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = if (selected) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .size(width = if (selected) 18.dp else 0.dp, height = 2.dp)
                        .background(ComponentTokens.textAccent),
                )
            }
        }
    }
}

/** 简介段落：可长按选中，最小触达高度 48dp，次级墨色 14sp 衬线。 */
@Composable
fun InkIntroParagraph(
    text: String,
    modifier: Modifier = Modifier,
) {
    SelectionContainer {
        BasicText(
            text = text,
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                .heightIn(min = 48.dp),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 动作弹窗条目：[danger] 朱砂警示色；[enabled] 禁用压透明度。 */
data class ActionGridItem(
    val label: String,
    val enabled: Boolean = true,
    val danger: Boolean = false,
)

/** 横向换行动作底座（旧 flexbox 动作弹窗）。 */
@Composable
fun InkActionGrid(
    items: List<ActionGridItem>,
    onItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val gesture = rememberInkGesture(enabled = item.enabled, onClick = { onItem(index) })
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(gesture.gestureModifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = item.label,
                    style = TextStyle(
                        color = when {
                            !item.enabled -> ComponentTokens.textTertiary
                            item.danger -> ComponentTokens.textAccent
                            else -> ComponentTokens.textPrimary
                        },
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

/** 编辑器工具条动作条目。 */
data class KeyboardAction(
    val label: String,
    val enabled: Boolean = true,
)

/** 键盘上方工具条：横排动作键。 */
@Composable
fun InkKeyboardToolRow(
    actions: List<KeyboardAction>,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 取当前皮肤色板：工具条底随皮肤页面底走
    val palette = LocalSkin.current.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 条底：绢帛页面底 paperBase（承旧绢帛铺底口径）
            .background(Color(palette.paperBase))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { action ->
            val gesture = rememberInkGesture(enabled = action.enabled, onClick = { onAction(action.label) })
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(gesture.gestureModifier)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = action.label,
                    style = TextStyle(
                        color = if (action.enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

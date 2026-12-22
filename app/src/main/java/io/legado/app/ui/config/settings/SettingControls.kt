package io.legado.app.ui.config.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 设置页自绘控件：顶栏 / 分组标题 / 行容器 / 墨触开关 / 分隔线。
 *
 * 全部 foundation 原语自绘：不用 Material Switch / ListItem / Card / TopAppBar，
 * 不挂 ripple / elevation；按压反馈是朱砂 8%→16% 浸染，120ms 回落（切片-04 InkButton 同口径）。
 * 颜色只取当前皮肤 [LocalSkin] 色板与 [ComponentTokens]，屏内不内联 hex、不造色值；
 * 圆角 / 禁用透明度 / 缓动走组件 token，不另立档位。
 */

/**
 * 设置页当前搜索词：骨架把宿主侧输入框的词向下发给 [SettingList]；
 * 缺省空串 = 未搜索，列表零过滤。非设置页（皮肤分配等）不传即不启用。
 */
val LocalSettingSearchQuery = compositionLocalOf { "" }

/** 页面骨架：绢帛纸底 + 自绘顶栏（返回 + 宋体标题）+ 可选自绘搜索条 + 内容槽。 */
@Composable
fun SettingScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    content: @Composable () -> Unit,
) {
    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 / R83 同口径），不另造补间体系。
    val enter = rememberSpringEnter(visible = true)
    // 绢帛纸底：取当前皮肤色板 paperBase；缺省回落绢帛墨金默认档，未提供 skin 时不抛异常。
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack = onBack)
            Spacer(Modifier.width(4.dp))
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = 18.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
            )
        }
        if (showSearch) {
            InkSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        CompositionLocalProvider(LocalSettingSearchQuery provides searchQuery) {
            Box(modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}

/**
 * 设置页搜索入口：foundation 原语自绘，不用 Material TextField / SearchBar。
 * 颜色只取当前皮肤色板；放大镜与清除叉为 Canvas 矢量绘制，无硬编码色值、无渐变。
 * 容器高 44dp（≥48dp 点击目标的条目行另算），纸面圆角槽，左右 20dp 页边距。
 */
@Composable
fun InkSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String = "搜索设置",
) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(Color(palette.paperBase))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(18.dp, 18.dp)) {
            val stroke = Color(palette.textSecondary)
            val ringRadius = size.minDimension * 0.30f
            drawCircle(
                color = stroke,
                radius = ringRadius,
                center = Offset(size.width * 0.38f, size.height * 0.38f),
                style = Stroke(width = 1.6.dp.toPx()),
            )
            drawLine(
                color = stroke,
                start = Offset(size.width * 0.60f, size.height * 0.60f),
                end = Offset(size.width * 0.80f, size.height * 0.80f),
                strokeWidth = 1.6.dp.toPx(),
            )
        }
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 15.sp,
                // 正文回字体系统宋体族槽；注音 / 占位小字维持无衬线，不随正文字体切换。
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        hint,
                        TextStyle(
                            color = Color(palette.textTertiary),
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
                inner()
            },
        )
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                    .pointerInput(Unit) { detectTapGestures { onQueryChange("") } },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(14.dp, 14.dp)) {
                    val stroke = Color(palette.textTertiary)
                    drawLine(
                        color = stroke,
                        start = Offset(size.width * 0.25f, size.height * 0.25f),
                        end = Offset(size.width * 0.75f, size.height * 0.75f),
                        strokeWidth = 1.4.dp.toPx(),
                    )
                    drawLine(
                        color = stroke,
                        start = Offset(size.width * 0.75f, size.height * 0.25f),
                        end = Offset(size.width * 0.25f, size.height * 0.75f),
                        strokeWidth = 1.4.dp.toPx(),
                    )
                }
            }
        }
    }
}

/** 顶栏返回钮：向左箭头，最小点击区 48dp；按压浸染走 [rememberInkPress]。 */
@Composable
private fun BackButton(onBack: () -> Unit) {
    val gesture = rememberInkPress(onClick = onBack)
    val palette = LocalSkin.current.palette
    // 读屏文案先在组合层求值，语义 lambda 非 @Composable 不能内联 stringResource。
    val backDesc = stringResource(R.string.back)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            // H-10：返回钮挂按钮角色与读屏名称，避免读屏只念「按钮」而不知动作是返回。
            .semantics {
                role = Role.Button
                contentDescription = backDesc
            }
            .then(gesture.modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp, 20.dp)) {
            val stroke = Color(palette.textSecondary)
            drawLine(
                color = stroke,
                start = Offset(size.width * 0.62f, size.height * 0.18f),
                end = Offset(size.width * 0.28f, size.height * 0.5f),
                strokeWidth = 2.dp.toPx(),
            )
            drawLine(
                color = stroke,
                start = Offset(size.width * 0.28f, size.height * 0.5f),
                end = Offset(size.width * 0.62f, size.height * 0.82f),
                strokeWidth = 2.dp.toPx(),
            )
        }
        if (gesture.overlayAlpha > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color(palette.accent).copy(alpha = gesture.overlayAlpha)),
            )
        }
    }
}

/**
 * 公开返回钮：供三族子面板（诊断 / 备份工具 / 阅读核心）顶栏复用，与主壳返回箭头同一形 / 同一读屏名。
 * H-1：子面板不再只靠系统返回键，左上角有可见可点回退锚点。
 */
@Composable
fun SettingBackButton(onBack: () -> Unit) = BackButton(onBack = onBack)

/**
 * 子面板顶栏：返回钮 + 宋体标题 + 可选副标题；字号 / 间距走组件 token，不写裸 sp/dp。
 * H-1 / H-16：三族面板标题层级与主壳同一组件槽，标题 18sp、副标题 13sp 取 token 档。
 */
@Composable
fun SettingPanelTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingBackButton(onBack = onBack)
        Spacer(Modifier.width(4.dp))
        Column {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = ComponentTokens.fontSize18,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = ComponentTokens.fontSize13,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

/** 分组标题：14sp 信息青，字距拉开，上下留呼吸。 */
@Composable
fun GroupHeader(text: String, modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    BasicText(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
        style = TextStyle(
            color = Color(palette.info),
            fontSize = 14.sp,
            // 分组标题正文回字体系统宋体族槽；不内联字族字面量。
            fontFamily = InkFonts.composeFamily,
            letterSpacing = 1.5.sp,
        ),
    )
}

/** 行容器：最小高 56dp（≥48dp 点击目标），强调色浸染按压反馈，底部暖灰细线。
 *  content 带 [RowScope] 接收者，槽内才能用 [RowScope.weight] 等分标题列与右侧控件。 */
@Composable
fun SettingRowShell(
    onClick: (() -> Unit)?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val gesture = rememberInkPress(enabled = enabled, onClick = onClick ?: {})
    val palette = LocalSkin.current.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(gesture.modifier)
            // B-11：可点行补按钮角色；读屏名称由标题 / 副标题文字承担，不在此重复念副本。
            .semantics { if (onClick != null) role = Role.Button }
            .padding(horizontal = 20.dp, vertical = ComponentTokens.spaceLg)
            .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        content()
        if (gesture.overlayAlpha > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(palette.accent).copy(alpha = gesture.overlayAlpha)),
            )
        }
    }
}

/** 行内标题 + 说明列（左侧主文）。weight 由调用方在 RowScope 内经 [modifier] 传入。 */
@Composable
fun RowTitleBlock(
    title: String,
    summary: String?,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSkin.current.palette
    Column(modifier = modifier.padding(end = ComponentTokens.spaceLg)) {
        BasicText(
            text = title,
            style = TextStyle(
                color = if (danger) Color(palette.accent) else Color(palette.textPrimary),
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        if (!summary.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            BasicText(
                text = summary,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

/** 右侧色块（ColorSwatchRow 尾部）：24dp 圆形取色样片，描边暖灰细线便于浅色辨识。 */
@Composable
fun ColorSwatchBlock(color: Int) {
    Box(
        Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(Color(color)),
    )
}

/** 右侧取值文字（ValueRow 尾部）。 */
@Composable
fun RowValueText(text: String?, arrow: Boolean = true) {
    val palette = LocalSkin.current.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!text.isNullOrBlank()) {
            BasicText(
                text = text,
                style = TextStyle(
                    color = Color(palette.textTertiary),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            Spacer(Modifier.width(8.dp))
        }
        if (arrow) {
            Canvas(Modifier.size(16.dp, 16.dp)) {
                drawLine(
                    color = Color(palette.textTertiary),
                    start = Offset(size.width * 0.35f, size.height * 0.3f),
                    end = Offset(size.width * 0.65f, size.height * 0.5f),
                    strokeWidth = 1.6.dp.toPx(),
                )
                drawLine(
                    color = Color(palette.textTertiary),
                    start = Offset(size.width * 0.65f, size.height * 0.5f),
                    end = Offset(size.width * 0.35f, size.height * 0.7f),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
        }
    }
}

/** 自绘墨触开关：描金轨道 + 纸面滑块，spring 回弹；不用 Material Switch。 */
@Composable
fun InkSwitch(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val palette = LocalSkin.current.palette
    val thumbOffset = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        thumbOffset.animateTo(
            targetValue = if (checked) 1f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val trackColor = when {
        !enabled -> Color(palette.textTertiary).copy(alpha = 0.35f)
        checked -> Color(palette.gold1)
        else -> Color(palette.textTertiary).copy(alpha = 0.35f)
    }
    Box(
        modifier = modifier
            .size(46.dp, 28.dp)
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(trackColor)
            .semantics {
                role = Role.Switch
                label?.let { contentDescription = it }
            }
            .pointerInput(enabled) {
                detectTapGestures { if (enabled) onCheckedChange(!checked) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbX = 4.dp + (38.dp - 20.dp) * thumbOffset.value
        Box(
            modifier = Modifier
                .padding(start = thumbX)
                .size(20.dp)
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                .background(Color(palette.paperBase)),
        )
    }
}

/** 分组间发丝细线。 */
@Composable
fun SettingDivider(modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(1.dp)
            .background(Color(palette.strokeHairline)),
    )
}

/** 轻量墨触手势：悬浮 8% / 按下 16% 强调色覆盖，120ms 回落；禁用态不响应。 */
@Composable
private fun rememberInkPress(enabled: Boolean = true, onClick: () -> Unit): InkPressState {
    var hovered by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val overlayAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = when {
            !enabled -> 0f
            pressed -> ComponentPalette.PRESS_DOWN_ACCENT_ALPHA
            hovered -> ComponentPalette.PRESS_HOVER_ACCENT_ALPHA
            else -> 0f
        },
        animationSpec = tween(ComponentPalette.DURATION_MICRO, easing = ComponentTokens.cardEnterEasing),
        label = "settingPress",
    ).value
    val modifier = Modifier.pointerInput(enabled) {
        detectTapGestures(
            onPress = {
                if (enabled) {
                    pressed = true
                    val released = tryAwaitRelease()
                    pressed = false
                    if (released) onClick()
                }
            },
            onTap = { },
        )
    }
    return remember(enabled, overlayAlpha) { InkPressState(modifier, overlayAlpha) }
}

private data class InkPressState(val modifier: Modifier, val overlayAlpha: Float)

/** 兜底基础文本（统一字体语义，避免散落 TextStyle）。 */
@Composable
fun BasicText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.text.BasicText(text = text, style = style, modifier = modifier)
}

/** 纯色兜底盒占位（加载 / 空态外的装饰）。非 Composable，取不到 LocalSkin，回退组件主字色 token。 */
@Composable
fun tokenColor(): Color = ComponentTokens.textPrimary

package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.FrostPanel

/**
 * 落文 · 弹窗共用骨架（D1 界面皮重写批次）。
 *
 * 口径：
 * - 颜色 / 圆角 / 曲线 / 时长一律取 [ComponentTokens]（转发 [io.legado.app.ui.components.ComponentPalette]），
 *   本骨架不内联裸 hex；磨砂毛玻璃复用既有 [FrostPanel]，不另起一套模糊实现。
 * - 形参只收纯展示状态与回调 lambda；不引用 Context / ViewModel / SharedPreferences / Room DAO / 位图。
 * - 触达区 ≥ 48dp；勾选 / 单选 / 滑块 / 输入框全部为可点实现，读屏语义补 Role.Button / selected。
 */

/** 弹窗面板壳：磨砂绢帛底 + 暖金 1dp 描边，内容槽置于模糊层之上。 */
@Composable
fun DialogPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ComponentTokens.cardRadius),
    content: @Composable () -> Unit,
) {
    FrostPanel(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

/** 弹窗标题栏：衬线标题 + 可选副标题 + 关闭入口。 */
@Composable
fun DialogHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    actionSlot: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicDialogText(
                title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                BasicDialogText(
                    subtitle,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
        actionSlot?.invoke()
        if (onClose != null) {
            DialogIconButton(glyph = "✕", label = "close", onClick = onClose)
        }
    }
}

/** 弹窗底部按钮行：主按钮（朱砂/暖金）+ 次按钮（幽灵）+ 可选危险按钮。 */
@Composable
fun DialogFooter(
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    dangerLabel: String? = null,
    onDanger: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dangerLabel != null && onDanger != null) {
            DialogGhostButton(dangerLabel, onClick = onDanger, enabled = enabled, danger = true)
            Spacer(Modifier.width(8.dp))
        }
        if (secondaryLabel != null && onSecondary != null) {
            DialogGhostButton(secondaryLabel, onClick = onSecondary, enabled = enabled)
            Spacer(Modifier.width(8.dp))
        }
        DialogPrimaryButton(primaryLabel, onClick = onPrimary, enabled = enabled)
    }
}

/** 主按钮：暖金底 + 墨字，圆角取组件库按钮档。 */
@Composable
fun DialogPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(if (enabled) ComponentTokens.brandGold else ComponentTokens.textTertiary)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = TextStyle(
                // R78：金底 sanctioned 前景为深墨（R60 第 9 项 8.06 达标）；禁用态保留纸白豁免档。
                color = if (enabled) ComponentTokens.textPrimary else ComponentTokens.bgPage,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/** 幽灵次按钮：绢帛面 + 暖金细描边；danger 态文字走朱砂。 */
@Composable
fun DialogGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = TextStyle(
                color = if (danger) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 图标按钮：自绘 glyph（不接位图），≥48dp 触达区。 */
@Composable
fun DialogIconButton(
    glyph: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            glyph,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 16.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 单选项：暖金描边圆点，选中填暖金；整行可点。 */
@Composable
fun DialogRadioOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) ComponentTokens.brandGold else ComponentTokens.bgSurface)
                .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ComponentTokens.bgPage),
                )
            }
        }
        BasicDialogText(
            label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 勾选行：自绘方框，选中填暖金 + 墨色对勾；整行可点。 */
@Composable
fun DialogCheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .semantics {
                role = Role.Checkbox
                this.selected = checked
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) ComponentTokens.brandGold else ComponentTokens.bgSurface)
                .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                BasicDialogText(
                    "✓",
                    style = TextStyle(
                        // R78：金底对勾取深墨前景（金底 8.06），不再压纸白（金底 2.01 不达标）。
                        color = ComponentTokens.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }
        BasicDialogText(
            label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 滑杆行：标题 + 现值标签 + 纵向占满的 Slider（范围 0..max）。 */
@Composable
fun DialogSliderRow(
    title: String,
    value: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueLabel: String? = null,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicDialogText(
                title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            if (!valueLabel.isNullOrBlank()) {
                BasicDialogText(
                    valueLabel,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
        DialogSeekBar(
            value = value,
            max = max,
            onValueChange = onValueChange,
            enabled = enabled,
        )
    }
}

/**
 * 自绘滑杆：轨道 + 暖金拇指，支持点按定位与横向拖拽。
 * 不接 material / material3 Slider（本工程 Compose 外围全部自绘，未引 material3 依赖）。
 */
@Composable
private fun DialogSeekBar(
    value: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val fraction = if (max <= 0) 0f else value.toFloat() / max.toFloat()
    var trackWidth by remember { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .onSizeChanged { trackWidth = it.width }
            .pointerInput(max, enabled) {
                detectTapGestures { offset ->
                    if (!enabled || trackWidth <= 0) return@detectTapGestures
                    val next = (offset.x / trackWidth.toFloat() * max).toInt().coerceIn(0, max)
                    onValueChange(next)
                }
            }
            .pointerInput(max, enabled) {
                detectHorizontalDragGestures { change, _ ->
                    if (!enabled || trackWidth <= 0) return@detectHorizontalDragGestures
                    val next = (change.position.x / trackWidth.toFloat() * max).toInt().coerceIn(0, max)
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
                .background(EasternTokens.goldStroke),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.brandCopper),
        )
        val thumbStartDp = with(LocalDensity.current) {
            (fraction * trackWidth).toInt().coerceAtLeast(0).toDp()
        }
        Box(
            Modifier
                .padding(start = thumbStartDp)
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ComponentTokens.brandGold)
                .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(10.dp)),
        )
    }
}

/** 文本输入行：绢帛底 + 暖金细边，等宽可选；占位文案走三级墨。可选标签 / 键盘档 / 密文变换 / 尾随槽。 */
@Composable
fun DialogTextField(
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    monospace: Boolean = false,
    enabled: Boolean = true,
    label: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!label.isNullOrBlank()) {
            BasicDialogText(
                label,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .background(ComponentTokens.bgSurface)
                    .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    enabled = enabled,
                    visualTransformation = visualTransformation,
                    textStyle = TextStyle(
                        color = if (enabled) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                        fontSize = 15.sp,
                        fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Serif,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(ComponentTokens.textAccent),
                    keyboardOptions = keyboardOptions,
                    decorationBox = { inner ->
                        if (value.isEmpty()) {
                            BasicDialogText(
                                hint,
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 15.sp,
                                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Serif,
                                ),
                            )
                        }
                        inner()
                    },
                )
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

/** 分区小标题（石青 14sp）。 */
@Composable
fun DialogSectionLabel(text: String, modifier: Modifier = Modifier) {
    BasicDialogText(
        text,
        modifier = modifier.padding(vertical = 4.dp),
        style = TextStyle(
            color = ComponentTokens.stoneBlue,
            fontSize = 14.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
        ),
    )
}

/** 无涟漪点击修饰：弹窗行 / 文案入口统一走墨触，不挂 Material ripple。 */
@Composable
internal fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)

/** 内部统一文本壳：避免每处重复 BasicText 调用样式。 */
@Composable
private fun BasicDialogText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = style,
    )
}

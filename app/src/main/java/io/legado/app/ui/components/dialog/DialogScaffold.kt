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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 落文 · 弹窗共用骨架（D1 界面皮重写批次）。
 *
 * 口径：
 * - 颜色一律取当前皮肤 [LocalSkin] 色板；圆角 / 发丝线宽 / 间距走 [ComponentTokens]，
 *   本骨架不内联裸 hex；磨砂毛玻璃复用既有 [FrostPanel]，不另起一套模糊实现。
 * - 形参只收纯展示状态与回调 lambda；不引用 Context / ViewModel / SharedPreferences / Room DAO / 位图。
 * - 触达区 ≥ 48dp；勾选 / 单选 / 滑块 / 输入框全部为可点实现，读屏语义补 Role.Button / selected。
 */

/**
 * 弹窗面板壳：磨砂绢帛底 + 暖金 1dp 描边，内容槽置于模糊层之上。
 *
 * @param scrollable 默认 true：限高 560dp 并整体纵向滚动，长表单 / 小屏不裁内容；
 *   自带整块高度分配（如 WebView 容器用 fillMaxHeight + weight 撑满）的调用方传 false，
 *   避免滚动容器给子级无限高约束导致 weight 失效。
 */
@Composable
fun DialogPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ComponentTokens.cardRadius),
    scrollable: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 当前皮肤色板：面板底色 / 描边 / 文字全部从 palette 取，屏内不写裸色值。
    val palette = LocalSkin.current.palette
    // 进场 spring：浮层档位走统一 [InkMotion.sheetSpring]，透明度 / 微缩放 / 上浮位移由 rememberSpringEnter 派生。
    val enter = rememberSpringEnter(visible = true, spec = InkMotion.sheetSpring())
    // W8：长表单 / 键盘顶起兜底——默认面板限高并整体可滚，避开导航栏与输入法区域；
    // 特殊高度分配（WebView）由 scrollable=false 退出滚动，避免无限高约束。
    val scrollState = rememberScrollState()
    FrostPanel(
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.heightIn(max = 560.dp) else Modifier)
            .navigationBarsPadding()
            .imePadding()
            .springEnter(enter),
        shape = shape,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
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
    // 取当前皮肤色板：标题墨色 / 副文茶褐随皮肤切换。
    val palette = LocalSkin.current.palette
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicDialogText(
                title,
                // 标题角色：思源宋体 SemiBold，族 / 字重 / 字距取自五角色 token。
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.TITLE,
                    Color(palette.textPrimary),
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                BasicDialogText(
                    subtitle,
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                    ),
                )
            }
        }
        actionSlot?.invoke()
        if (onClose != null) {
            DialogIconButton(glyph = "✕", label = stringResource(R.string.close), onClick = onClose)
        }
    }
}

/** 弹窗底部按钮行：主按钮（暖金）+ 次按钮（幽灵）+ 可选危险按钮。 */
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
    // 取当前皮肤色板：金底取 gold1，禁用底回落三级墨；前景墨色随皮肤。
    val palette = LocalSkin.current.palette
    // J-7 通用触感：主按钮轻击档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(if (enabled) Color(palette.gold1) else Color(palette.textTertiary))
            .clickable(enabled = enabled, onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = TextStyle(
                // R78：金底 sanctioned 前景为深墨（R60 第 9 项 8.06 达标）；禁用态保留纸白豁免档。
                color = if (enabled) Color(palette.textPrimary) else Color(palette.paperBase),
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/** 幽灵次按钮：绢帛面 + 暖金发丝描边；danger 态文字走朱砂强调。 */
@Composable
fun DialogGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    // 取当前皮肤色板：发丝描边走 strokeHairline，危险文字走 accent，次文走 textSecondary。
    val palette = LocalSkin.current.palette
    // J-7 通用触感：幽灵次按钮轻击档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(enabled = enabled, onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            .semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = TextStyle(
                color = if (danger) Color(palette.accent) else Color(palette.textSecondary),
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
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
    // 取当前皮肤色板：glyph 墨色走 textSecondary。
    val palette = LocalSkin.current.palette
    // J-7 通用触感：字形按钮轻击档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled, onClick = {
                hapticCue(HapticCue.TAP)
                onClick()
            })
            // H-10：图标按钮挂按钮角色 + 读屏名称，避免只念「按钮」而不知动作。
            .semantics {
                role = Role.Button
                contentDescription = label
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicDialogText(
            glyph,
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 16.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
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
    // 取当前皮肤色板：选中填 gold1，未选绢帛浮起面，描边 strokeHairline，内芯纸白底。
    val palette = LocalSkin.current.palette
    // J-7 通用触感：单选勾选档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled, onClick = {
                hapticCue(HapticCue.CHECK)
                onClick()
            })
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = label
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) Color(palette.gold1) else Color(palette.paperRaised))
                .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(palette.paperBase)),
                )
            }
        }
        BasicDialogText(
            label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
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
    // 取当前皮肤色板：选中填 gold1，未选绢帛浮起面，描边 strokeHairline，对勾墨色 textPrimary。
    val palette = LocalSkin.current.palette
    // J-7 通用触感：勾选档；禁用态被 clickable 闸拦下不触发。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(enabled = enabled) {
                hapticCue(HapticCue.CHECK)
                onCheckedChange(!checked)
            }
            .semantics {
                role = Role.Checkbox
                this.selected = checked
                contentDescription = label
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) Color(palette.gold1) else Color(palette.paperRaised))
                .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                BasicDialogText(
                    "✓",
                    style = TextStyle(
                        // R78：金底对勾取深墨前景（金底 8.06），不再压纸白（金底 2.01 不达标）。
                        color = Color(palette.textPrimary),
                        fontSize = 13.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                )
            }
        }
        BasicDialogText(
            label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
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
    // 取当前皮肤色板：标题墨色 textPrimary，现值标签 textSecondary。
    val palette = LocalSkin.current.palette
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicDialogText(
                title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = 14.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            if (!valueLabel.isNullOrBlank()) {
                BasicDialogText(
                    valueLabel,
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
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
    // 取当前皮肤色板：空轨 strokeHairline，已读段 gold3 深金，拇指 gold1 + 发丝描边。
    val palette = LocalSkin.current.palette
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
                .background(Color(palette.strokeHairline)),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(palette.gold3)),
        )
        val thumbStartDp = with(LocalDensity.current) {
            (fraction * trackWidth).toInt().coerceAtLeast(0).toDp()
        }
        Box(
            Modifier
                .padding(start = thumbStartDp)
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(palette.gold1))
                .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(10.dp)),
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
    // 取当前皮肤色板：绢帛浮起面底、发丝描边、正文墨色、占位三级墨、光标 accent。
    val palette = LocalSkin.current.palette
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!label.isNullOrBlank()) {
            BasicDialogText(
                label,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .background(Color(palette.paperRaised))
                    .border(ComponentTokens.borderWidth, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    enabled = enabled,
                    visualTransformation = visualTransformation,
                    textStyle = TextStyle(
                        color = if (enabled) Color(palette.textPrimary) else Color(palette.textTertiary),
                        fontSize = 15.sp,
                        fontFamily = if (monospace) TypographyTokens.resolveFamily(TypographyTokens.MONO) else TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(palette.accent)),
                    keyboardOptions = keyboardOptions,
                    decorationBox = { inner ->
                        if (value.isEmpty()) {
                            BasicDialogText(
                                hint,
                                style = TextStyle(
                                    color = Color(palette.textTertiary),
                                    fontSize = 15.sp,
                                    fontFamily = if (monospace) TypographyTokens.resolveFamily(TypographyTokens.MONO) else TypographyTokens.resolveFamily(TypographyTokens.BODY),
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

/** 分区小标题（提示蓝 14sp）。 */
@Composable
fun DialogSectionLabel(text: String, modifier: Modifier = Modifier) {
    // 取当前皮肤色板：分区标题走 info 提示色，与设置页分组标题同口径。
    val palette = LocalSkin.current.palette
    BasicDialogText(
        text,
        modifier = modifier.padding(vertical = 4.dp),
        style = TextStyle(
            color = Color(palette.info),
            fontSize = 14.sp,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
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

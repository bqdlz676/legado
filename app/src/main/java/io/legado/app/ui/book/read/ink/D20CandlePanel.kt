package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.help.candlelight.CandleA11y
import io.legado.app.help.candlelight.CandlelightAmbience
import io.legado.app.help.candlelight.CandlelightAxis
import io.legado.app.help.candlelight.CandlelightTuning
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import kotlin.math.roundToInt

/**
 * 烛光观感面板（D20「阅读主题」簇的下半段：三参数各一行 + 环境光档一行 + 三档预设 + 复原）。
 *
 * 宿主：`D20ReaderOptionsSheet`，紧跟 `D20ThemePanel` 之后挂一行 —— 入口 3 步内可达
 * （阅读页 → 底部菜单 → 阅读设置半屏 → 本面板）。
 *
 * 为什么不用 Material Slider：D20 面板复用铁律只认既有 InkButton / InkHalfSheet；
 * 本面板的「轨迹」是**纯指示器**（不接指针、不注册 pointerInput），真正的点击目标
 * 只有 ± 两个 [InkButton] 与预设行的 [CandleChip]，既守控件单源，也不与壳的九宫手势抢触摸。
 *
 * 为什么预设行不用 [InkButton]：它横向 padding 写死 20dp×2 且无参数（基线 `InkButton.kt:165-166`），
 * 5 格每格 48dp 时可用文字宽只剩 8dp，两字档名（15sp ≈30dp）1.0× 就被裁 —— 详见 [CandleChip] 与 `行为规格.md` R12。
 *
 * 读数口径：显示的是**用户设定值**（`state.candle`），不是套过主题门禁 / 环境光调制后的
 * 有效值 —— 切到暗色再切回纸白，三档数值原样保留，不被门禁悄悄改写；自适应档压低
 * 有效 brightness 也只是渲染层的事，面板读数仍回显用户原值。
 *
 * 门禁展示：暗色 / 纯黑（`showCandlelight == false`）整层关闭，三轴行 + 环境光行都停用
 * 并给一句说明；无暗角主题只停用暗角行。**停用就写明原因，不置灰冒充可用。**
 */
@Composable
fun D20CandlePanel(
    state: D20ThemeState,
    modifier: Modifier = Modifier,
) {
    val theme = state.theme
    val params = state.candle
    val candleOn = theme.showCandlelight
    val switchOn = params.enabled
    D20PanelColumn(modifier) {
        D20SectionTitle("烛光观感")
        // 总开关（第 7 波 D57）不单独占一行：E1 实测首屏只剩 1 根轴（`入口可达与首屏.md`），
        // 再插 48dp 会把预设与复原整个推出首屏。改成预设行里的第 5 个按钮（同行不加高）。
        CandlelightAxisRow(
            label = "亮度",
            value = params.brightness,
            enabled = candleOn && switchOn,
            axis = CandlelightAxis.BRIGHTNESS,
            state = state,
        )
        CandlelightAxisRow(
            label = "暖度",
            value = params.warmth,
            enabled = candleOn && switchOn,
            axis = CandlelightAxis.WARMTH,
            state = state,
        )
        CandlelightAxisRow(
            label = "暗角",
            value = params.vignette,
            enabled = candleOn && switchOn && theme.showVignette,
            axis = CandlelightAxis.VIGNETTE,
            state = state,
        )
        AmbienceRow(enabled = candleOn && switchOn, state = state)
        // 提示只有一条（第 7 波 D54 收口）：四种状态互斥，同一时刻必有一条且只有一条。
        // 为什么要收：E1 实测面板总高 367–393dp，而 6.1" 的半屏视口只有 ≈336dp（屏高 ×0.60，
        // `InkHalfSheet.kt:233`）—— 每多一行小字就少露一根轴。**高度是稀缺资源，文案要合并不要叠加。**
        candleHint(theme, switchOn, state.ambience)?.let { D20CandleHint(it) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 面板级停用原因（三轴之外的元素共用一句）：预设 / 复原 / 环境光在整层关闭时
            // 点下去都不会有画面变化，读屏必须听到原因，不能只靠视觉置灰。
            val offReason = CandleA11y.disabledReason(
                label = theme.label,
                candleOn = candleOn,
                showVignette = theme.showVignette,
                axis = null,
                candleEnabled = switchOn,
            )
            // 总开关排在本行第一格：与"档位"同一行但不加高。
            // **第 13 波修正**：原以为 320dp 上每格有 ≈61dp，实际 5 格 × (288−4×12)/5 = 48dp，
            // 而 `InkButton` 内部横向 padding 写死 20dp×2（基线 `InkButton.kt:165-166`）——
            // 只剩 8dp 可用宽，「烛光开」必然被裁。改 `CandleChip`（横向 8dp）+ 单字标签。
            CandleChip(
                text = if (switchOn) "开" else "关",
                selected = switchOn && candleOn,
                onClick = { state.setCandleEnabled(!switchOn) },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = CandleA11y.CANDLE_SWITCH
                        role = Role.Switch
                        stateDescription = CandleA11y.switchState(
                            switchOn,
                            candleOn,
                            theme.label,
                        )
                        onClick(label = CandleA11y.CANDLE_SWITCH) {
                            state.setCandleEnabled(!switchOn)
                            true
                        }
                        if (!candleOn) disabled()
                    },
                enabled = candleOn,
            )
            CandlelightTuning.PRESETS.forEach { preset ->
                val selected = preset.params == params
                // 文案先算成局部量，再同时给 contentDescription 与 onClick 的动作标签：
                // 不在 semantics 块里读回 contentDescription（读回依赖属性 getter，易踩空）。
                val presetDesc = CandleA11y.preset(preset.name, selected)
                CandleChip(
                    text = preset.name,
                    selected = selected,
                    onClick = { state.setCandle(preset.params) },
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            // 只念档名时，读屏不知道当前生效哪一档 —— 选中态进描述。
                            contentDescription = presetDesc
                            role = Role.Button
                            onClick(label = presetDesc) {
                                state.setCandle(preset.params)
                                true
                            }
                            if (!candleOn) {
                                disabled()
                                offReason?.let { stateDescription = it }
                            }
                        },
                    // 主题整层关烛光时预设点下去也不会有任何画面变化 —— 真禁用，不留"假可用"。
                    enabled = candleOn,
                )
            }
            CandleChip(
                text = "复原",
                selected = false,
                onClick = { state.resetCandle() },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        // 「复原」两个字不说明复原什么：念全"复原三参数为默认值"。
                        contentDescription = CandleA11y.RESET
                        role = Role.Button
                        onClick(label = CandleA11y.RESET) {
                            state.resetCandle()
                            true
                        }
                        if (!candleOn) {
                            disabled()
                            offReason?.let { stateDescription = it }
                        }
                    },
                // 复原改的是三参数，整层关闭时同样不可见 → 与预设同一门禁。
                enabled = candleOn,
            )
        }
    }
}

/**
 * 面板内紧凑按钮（第 13 波）：与 `InkButton` 同色系（只读 `ComponentTokens`，不改组件层），
 * 但**横向内边距 4dp**、可用宽 = 格宽 − 8dp。
 *
 * 为什么不能继续用 `InkButton`：它内部写死 `.padding(horizontal = 20.dp, vertical = 12.dp)`
 * 且**没有开放参数**（基线 `InkButton.kt:165-166`）。预设行 5 格在 320dp 屏上每格只有
 * (288 − 4×12)/5 = **48dp**，被 40dp padding 吃掉后只剩 **8dp** 可用宽 —— 15sp 的两字档名
 * 要 ≈30dp，1.0×（未放大字体）就已经被裁（`面板尺寸真值.md`、`字体缩放与截断.md` §2.4）。
 * 4dp 内边距下每格可用 40dp：1.0× 两字 30dp 余 10dp，1.3× 39dp 余 1dp（贴线），2.0× 起用省略号兜底；
 * 开关再用单字「开 / 关」并由读屏念全名。
 *
 * 语义不在这里做：调用点各自挂 `role` / `onClick` / `stateDescription` / `disabled()`，
 * 与原来挂 `InkButton` 时一一对应（改动只换壳，不动读屏口径）。
 */
@Composable
private fun CandleChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ink = ComponentTokens.textSecondary
    val container = when {
        !enabled -> ink.copy(alpha = 0.05f)
        selected -> ink.copy(alpha = 0.16f)
        else -> ink.copy(alpha = 0.07f)
    }
    val contentColor = when {
        !enabled -> ink.copy(alpha = 0.45f)
        selected -> ComponentTokens.textPrimary
        else -> ink
    }
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            // 横向 4dp 是算出来的：5 格每格 48dp，扣 8dp 后可用 40dp ≥ 1.3× 时两字档名 39dp；
            // 8dp 会让 1.3× 刚好差 3dp（39 > 32）——1.3× 是本线字号口径里的首个破点，不能在这里先破。
            .padding(horizontal = 4.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(color = contentColor, fontSize = ComponentTokens.fontSize15, fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY)),
            // 单行：折行会把这一行顶高，把预设与复原推出半屏首屏（与 R9 同一约束）。
            maxLines = 1,
            // 2.0× 起仍会超出 40dp：宁可用省略号"柔和"→"柔…"，也不要硬裁半个字（硬裁更难认）。
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 单轴一行：标签 → 指示轨迹 → 读数 → − → ＋。 */
@Composable
private fun CandlelightAxisRow(
    label: String,
    value: Float,
    enabled: Boolean,
    axis: CandlelightAxis,
    state: D20ThemeState,
) {
    val theme = state.theme
    val ink = ComponentTokens.textSecondary
    val labelColor = if (enabled) ink else ink.copy(alpha = 0.45f)
    val clamped = value.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 标签宽度是**下限**不是定值（第 10 波 D70）：系统字体放大到 1.3× 时两字轴名要 31.2dp，
        // 定宽 30dp 会截断成"亮…"。改成 widthIn(min=) 让它按字宽长出去，挤的是中间轨迹
        // （weight(1f)），不会让整行溢出；maxLines=1 保证不折成两行把行高顶高。
        // 第 10 波 D73：标签是**纯装饰**。读数节点的 contentDescription 已经是「亮度 60」，
        // 标签若保留默认语义，TalkBack 会先停一次念「亮度」、再停一次念「亮度 60」——
        // 同一个轴名念两遍（`读屏焦点顺序.md` D1）。这里把标签移出语义树，停点少一个、
        // 复读消失，视觉与布局完全不变。
        BasicText(
            text = label,
            style = TextStyle(color = labelColor, fontSize = ComponentTokens.fontSize12, fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY)),
            modifier = Modifier
                .widthIn(min = 30.dp)
                .clearAndSetSemantics { },
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(ink.copy(alpha = if (enabled) 0.20f else 0.10f))
                // A-10：轨迹可拖拽连续调值（与亮度条同手感）；按下即抓轨、拖动实时回写轴值，
                // ± 键保留作精调兜底。停用态不接指针；读屏跳过轨迹，数值仍由右侧读数节点播报。
                .pointerInput(axis, enabled) {
                    if (enabled) {
                        fun applyAt(x: Float) {
                            val fraction = if (size.width > 0f) (x / size.width).coerceIn(0f, 1f) else 0f
                            state.setCandleAxis(axis, fraction)
                        }
                        // 一次手势内先按下即抓轨，再沿拖动连续回写；awaitFirstDown 必须在 AwaitPointerEventScope 内。
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            applyAt(down.position.x)
                            drag(down.id) { change ->
                                applyAt(change.position.x)
                                change.consume()
                            }
                        }
                    }
                }
                .clearAndSetSemantics { },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .background(ink.copy(alpha = if (enabled) 0.85f else 0.30f)),
            )
        }
        // 读数：读屏念「亮度 60」而不是孤零零的 60；描述与显示值同一口径（0..100）。
        val displayValue = (clamped * 100f).roundToInt()
        BasicText(
            text = "$displayValue",
            style = TextStyle(color = labelColor, fontSize = ComponentTokens.fontSize12, fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY)),
            // 读数同理：2.0× 字体下两位数要 26.4dp，定宽 26dp 会把 100 截成 10…。
            modifier = Modifier
                .widthIn(min = 26.dp)
                .semantics {
                    contentDescription = CandleA11y.axisValue(label, clamped)
                    stateDescription = CandleA11y.RANGE
                },
            maxLines = 1,
        )
        // ± 键：按钮文本只有 −/＋，读屏念不出在调哪根轴，故补轴名 + 步进量（STEP=0.1，
        // 读数口径 ×100，一步 = 10）；InkButton 内部最小高 44dp 不足 48dp 无障碍下限，这里补 heightIn。
        val minusEnabled = enabled && clamped > 0f
        val minusDesc = CandleA11y.axisStep(label, -CandlelightTuning.STEP)
        val minusReason = CandleA11y.keyStateReason(
            label = theme.label,
            candleOn = theme.showCandlelight,
            showVignette = theme.showVignette,
            axis = axis,
            value = clamped,
            delta = -CandlelightTuning.STEP,
            candleEnabled = state.candle.enabled,
        )
        InkButton(
            text = "−",
            onClick = { state.stepCandle(axis, -CandlelightTuning.STEP) },
            modifier = Modifier
                // 64dp 不是拍的：`InkButton` 横向 padding 是 20dp×2（基线 `InkButton.kt:165-166`，
                // 已核实），48dp 的键里只剩 8dp 可用文字宽，15sp 的「＋」从 1.0× 起就被裁。
                // 64dp 给 24dp 可用宽（1.0× 够、字更大时靠 min 语义自动长出去）；
                // 代价是每根轴行多 2×16dp，320dp 屏上轨迹从 88dp 收到 56dp（仍可辨）。
                .widthIn(min = 64.dp)
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = minusDesc
                    // InkButton 只注册 pointerInput、没有点击动作语义：读屏双击不会触发，
                    // 这里补 Role + onClick，让它成为真正的按钮（不依赖组件侧改动）。
                    role = Role.Button
                    onClick(label = minusDesc) {
                        state.stepCandle(axis, -CandlelightTuning.STEP)
                        true
                    }
                    if (!minusEnabled) disabled()
                    minusReason?.let { stateDescription = it }
                },
            variant = InkButtonVariant.SECONDARY,
            enabled = minusEnabled,
        )
        val plusEnabled = enabled && clamped < 1f
        val plusDesc = CandleA11y.axisStep(label, CandlelightTuning.STEP)
        val plusReason = CandleA11y.keyStateReason(
            label = theme.label,
            candleOn = theme.showCandlelight,
            showVignette = theme.showVignette,
            axis = axis,
            value = clamped,
            delta = CandlelightTuning.STEP,
            candleEnabled = state.candle.enabled,
        )
        InkButton(
            text = "＋",
            onClick = { state.stepCandle(axis, CandlelightTuning.STEP) },
            modifier = Modifier
                // 64dp 不是拍的：`InkButton` 横向 padding 是 20dp×2（基线 `InkButton.kt:165-166`，
                // 已核实），48dp 的键里只剩 8dp 可用文字宽，15sp 的「＋」从 1.0× 起就被裁。
                // 64dp 给 24dp 可用宽（1.0× 够、字更大时靠 min 语义自动长出去）；
                // 代价是每根轴行多 2×16dp，320dp 屏上轨迹从 88dp 收到 56dp（仍可辨）。
                .widthIn(min = 64.dp)
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = plusDesc
                    role = Role.Button
                    onClick(label = plusDesc) {
                        state.stepCandle(axis, CandlelightTuning.STEP)
                        true
                    }
                    if (!plusEnabled) disabled()
                    plusReason?.let { stateDescription = it }
                },
            variant = InkButtonVariant.SECONDARY,
            enabled = plusEnabled,
        )
    }
}

/**
 * 环境光模式一行：标签 → 固定 / 自适应 两档。
 *
 * 选中态 [InkButtonVariant.PRIMARY]；与三轴同停 —— 主题关烛光时整行停用，原因见面板提示行。
 */
@Composable
private fun AmbienceRow(enabled: Boolean, state: D20ThemeState) {
    val ink = ComponentTokens.textSecondary
    val theme = state.theme
    val ambienceOffReason = CandleA11y.disabledReason(
        label = theme.label,
        candleOn = theme.showCandlelight,
        showVignette = theme.showVignette,
        axis = null,
        candleEnabled = state.candle.enabled,
    )
    val labelColor = if (enabled) ink else ink.copy(alpha = 0.45f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(D20PanelSpacing.ROW_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "环境光",
            style = TextStyle(color = labelColor, fontSize = ComponentTokens.fontSize12, fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY)),
            modifier = Modifier.width(30.dp),
        )
        val fixedSelected = state.ambience == CandlelightAmbience.FIXED
        val adaptiveSelected = state.ambience == CandlelightAmbience.ADAPTIVE
        val fixedDesc = CandleA11y.ambience("固定", false)
        val adaptiveDesc = CandleA11y.ambience("自适应", false)
        InkButton(
            text = "固定",
            onClick = { state.setAmbience(CandlelightAmbience.FIXED) },
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = fixedDesc
                    role = Role.RadioButton
                    onClick(label = fixedDesc) {
                        state.setAmbience(CandlelightAmbience.FIXED)
                        true
                    }
                    // 选中态走 stateDescription：读屏念"已选 / 未选"，名字里不夹状态。
                    stateDescription = if (!enabled) {
                        ambienceOffReason ?: "未选"
                    } else if (fixedSelected) "已选" else "未选"
                    if (!enabled) disabled()
                },
            variant = if (fixedSelected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
            enabled = enabled,
        )
        InkButton(
            text = "自适应",
            onClick = { state.setAmbience(CandlelightAmbience.ADAPTIVE) },
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = adaptiveDesc
                    role = Role.RadioButton
                    onClick(label = adaptiveDesc) {
                        state.setAmbience(CandlelightAmbience.ADAPTIVE)
                        true
                    }
                    stateDescription = if (!enabled) {
                        ambienceOffReason ?: "未选"
                    } else if (adaptiveSelected) "已选" else "未选"
                    if (!enabled) disabled()
                },
            variant = if (adaptiveSelected) InkButtonVariant.PRIMARY else InkButtonVariant.SECONDARY,
            enabled = enabled,
        )
    }
    // 自适应说明小字第 7 波并入面板统一的单条提示（`candleHint`），本行不再各出一条 —— 
    // 同屏两条小字在 6.1" 半屏上直接把预设推出首屏。
}

/**
 * 面板唯一一条提示（第 7 波 D54）：文案与优先级都收在 [CandleA11y.panelHint] 里，
 * 这样"同屏只有一条"与"四态互斥"能被 JVM 单测钉住，面板只负责喂字段。
 */
private fun candleHint(
    theme: ReaderTheme,
    switchOn: Boolean,
    ambience: CandlelightAmbience,
): String? = CandleA11y.panelHint(
    themeLabel = theme.label,
    showCandlelight = theme.showCandlelight,
    switchOn = switchOn,
    showVignette = theme.showVignette,
    adaptive = ambience == CandlelightAmbience.ADAPTIVE,
)

/** 门禁说明行：小字次级色，说清「为什么不生效」，不置灰沉默。 */
@Composable
private fun D20CandleHint(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textSecondary.copy(alpha = 0.75f),
            fontSize = ComponentTokens.fontSize11,
            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
        ),
    )
}

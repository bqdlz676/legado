package io.legado.app.ui2.settingspage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.list.RowGlyph
import io.legado.app.ui2.settingspage.SettingsRowTokens
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 单条设置行（落文语言）：左侧既有 glyph 槽位，中间标题 / 副标题两级文案，右侧按
 * [SettingItem.kind] 四分派控件，无空分支。
 *
 * 状态与点击后果：
 *  - 控件当前值取自 [item]，行内不改草稿；任何交互都经 [onChange] 回传条目 id，
 *    取值、夹取、脏标记由上层草稿层处理。
 *  - 颜色全部取当前皮肤 `LocalSkin.current.palette` 色槽；间距 / 圆角走组件静态档位
 *    [ComponentTokens]，皮肤色槽与版式档位分离，屏内不硬编码色值。
 *  - 按压回弹走 [InkMotion.pressSpring]：近临界阻尼，松手回正，不留可见过冲；不挂 Material ripple。
 */
@Composable
fun SettingRow(
    item: SettingItem,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 皮肤色槽只在组合期读一次：LocalSkin.current 不进普通 getter / Modifier 工厂 / 类方法。
    val spec = LocalSkin.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按压微缩：0.985 ↔ 1，近临界阻尼弹簧，松手即回正（InkMotion.pressSpring 口径）。
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "settingRowPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            // 行高钉 48dp（切片-25:56「每行 48dp」）；垂直节奏由行高收口，内边距只留横向档。
            .height(SettingsRowTokens.ROW_HEIGHT_DP.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // indication = null：行不挂 ripple，按压反馈只走弹簧缩放，符合落文无涟漪口径。
            .clickable(interactionSource = interaction, indication = null, onClick = {})
            .padding(horizontal = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        RowGlyph(
            glyph = leadingGlyph(item.kind),
            tint = Color(spec.palette.textSecondary),
            modifier = Modifier.size(22.dp),
        )

        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            BasicText(
                text = item.title,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = SettingsRowTokens.TITLE_FONT_SP.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotEmpty()) {
                BasicText(
                    text = item.subtitle,
                    style = TextStyle(
                        color = Color(spec.palette.textSecondary),
                        fontSize = SettingsRowTokens.VALUE_FONT_SP.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }

        when (val kind = item.kind) {
            is SettingKind.Toggle -> InkSwitch(checked = kind.on, onToggle = { onChange(item.id) })
            is SettingKind.Slider -> SliderControl(kind = kind, onChange = { onChange(item.id) })
            is SettingKind.Choice -> ChoiceControl(kind = kind, onChange = { onChange(item.id) })
            is SettingKind.Plain -> PlainActionRow(kind.value)
        }
    }
}

/** 只读 / 二级页入口行：值以次级云灰展示，右侧 textTertiary 箭头标示可进下级；行内不自行跳页。 */
@Composable
private fun PlainActionRow(value: String) {
    // 组合期取皮肤色槽：本件是 @Composable，读 LocalSkin.current 合规，不进普通函数。
    val spec = LocalSkin.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        PlainValue(value)
        RowGlyph(
            glyph = RowGlyph.ARROW,
            tint = Color(spec.palette.textTertiary),
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 行首 glyph 按形态兜底分派：开关取勾选、滑杆取展开、选项 / 只读归集取文件夹；宿主后续可按条目覆写。 */
private fun leadingGlyph(kind: SettingKind): RowGlyph = when (kind) {
    is SettingKind.Toggle -> RowGlyph.CHECK
    is SettingKind.Slider -> RowGlyph.EXPAND
    is SettingKind.Choice -> RowGlyph.FOLDER
    is SettingKind.Plain -> RowGlyph.FOLDER
}

/** 自绘滑轨：底轨 + 已走段 + 端点圆点；点按 / 拖动均只回传 id，取值由上层解。 */
@Composable
private fun SliderControl(kind: SettingKind.Slider, onChange: () -> Unit) {
    // 色槽在组合期读取：Canvas 绘制用色由当前皮肤传入，普通函数不持有 LocalSkin。
    val spec = LocalSkin.current
    val span = kind.max - kind.min
    val fraction = if (span > 0f) {
        ((kind.value - kind.min) / span).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        Modifier
            .height(24.dp)
            .fillMaxWidth(0.45f)
            .pointerInput(kind) {
                detectTapGestures(onTap = { onChange() })
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val centerY = size.height / 2f
            // 底轨取凹陷纸面色，已走段 / 端点取描金 gold1；不写裸 hex，随皮肤明暗切换。
            val railColor = Color(spec.palette.paperSunken)
            val accentColor = Color(spec.palette.gold1)
            drawLine(
                color = railColor,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = RAIL_W,
            )
            if (fraction > 0f) {
                drawLine(
                    color = accentColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width * fraction, centerY),
                    strokeWidth = RAIL_W,
                )
            }
            drawCircle(
                color = accentColor,
                radius = KNOB_R,
                center = Offset(size.width * fraction, centerY),
            )
        }
    }
}

/** 选项弹层：点按展开候选列，选中项描金；选中后收起并回传条目 id。 */
@Composable
private fun ChoiceControl(kind: SettingKind.Choice, onChange: () -> Unit) {
    // 组合期取皮肤色槽：底色 / 描金 / 三级字均来自当前皮肤 palette，不引用旧 EasternTokens。
    val spec = LocalSkin.current
    var expanded by remember { mutableStateOf(false) }
    val current = kind.options.getOrElse(kind.selected) { "" }
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        Box(
            Modifier
                .background(Color(spec.palette.paperRaised), RoundedCornerShape(ComponentTokens.chipRadius))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable { expanded = !expanded },
        ) {
            BasicText(
                text = current,
                style = TextStyle(
                    color = Color(spec.palette.textSecondary),
                    fontSize = SettingsRowTokens.VALUE_FONT_SP.sp,
                ),
            )
        }
        if (expanded) {
            kind.options.forEachIndexed { index, option ->
                val selected = index == kind.selected
                Box(
                    Modifier
                        .background(
                            Color(spec.palette.surfaceOverlay),
                            RoundedCornerShape(ComponentTokens.chipRadius),
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clickable {
                            expanded = false
                            onChange()
                        },
                ) {
                    BasicText(
                        text = option,
                        style = TextStyle(
                            color = if (selected) Color(spec.palette.gold1)
                            else Color(spec.palette.textSecondary),
                            fontSize = SettingsRowTokens.VALUE_FONT_SP.sp,
                        ),
                    )
                }
            }
        }
    }
}

/** 只读文本：不响应点击，值以次级云灰展示。 */
@Composable
private fun PlainValue(value: String) {
    // 组合期取皮肤次阶字色；本件为 @Composable，读 LocalSkin.current 合规。
    val spec = LocalSkin.current
    BasicText(
        text = value,
        style = TextStyle(
            color = Color(spec.palette.textSecondary),
            fontSize = SettingsRowTokens.VALUE_FONT_SP.sp,
        ),
    )
}

private const val RAIL_W = 6f
private const val KNOB_R = 8f

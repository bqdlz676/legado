package io.legado.app.ui.config.inspector

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.host.dimmask.DimmaskStage
import io.legado.app.core.host.fontsize.FontsizeStage
import io.legado.app.core.host.skincontrast.ContrastStage
import io.legado.app.core.host.skincontrast.Suggestion
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText
import io.legado.app.ui.config.settings.InkBottomSheetHost
import kotlin.math.roundToInt

/**
 * 皮肤主题 / 视觉自检弹层集合：对比度自检、夜间遮罩合成预览、字号分级与每行字数。
 *
 * 口径：弹层只做参数收集与 core 快照展示；规则（WCAG 对比比、并联合成、档位折算）单一源
 * 在 core Host，本文件不复制第二份规则。桥接实例随弹层生命周期 remember，复位按钮回到空态。
 */

// ────────────────────────────────────────────────────────────────────────────
// 对比度自检（core `skincontrast`）
// ────────────────────────────────────────────────────────────────────────────

/** 高亮对比度自检弹层：调节前景 / 背景灰度与 WCAG 门槛，回读 core 对比比、达标标记与降档建议。 */
@Composable
fun ContrastCheckSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { SkincontrastInspectorBridge() }
    var fgGray by remember { mutableIntStateOf(51) }
    var bgGray by remember { mutableIntStateOf(255) }
    var threshold by remember { mutableFloatStateOf(4.5f) }

    LaunchedEffect(Unit) {
        bridge.evaluate(grayPacked(fgGray), grayPacked(bgGray), threshold)
    }

    InkBottomSheetHost(visible = visible, title = stringResource(R.string.inspector_contrast_title), onDismiss = onDismiss) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InspectorSlider(
                label = stringResource(R.string.inspector_contrast_fg),
                value = fgGray.toFloat(),
                min = 0f,
                max = 255f,
                valueText = fgGray.toString(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 255)
                    fgGray = next
                    bridge.evaluate(grayPacked(next), grayPacked(bgGray), threshold)
                },
            )
            InspectorSlider(
                label = stringResource(R.string.inspector_contrast_bg),
                value = bgGray.toFloat(),
                min = 0f,
                max = 255f,
                valueText = bgGray.toString(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(0, 255)
                    bgGray = next
                    bridge.evaluate(grayPacked(fgGray), grayPacked(next), threshold)
                },
            )
            InspectorSlider(
                label = stringResource(R.string.inspector_contrast_threshold),
                value = threshold,
                min = 1f,
                max = 21f,
                valueText = String.format("%.1f", threshold),
                onValueChange = { raw ->
                    val next = raw.coerceIn(1f, 21f)
                    threshold = next
                    bridge.evaluate(grayPacked(fgGray), grayPacked(bgGray), next)
                },
            )

            val entry = bridge.entries().lastOrNull()
            when (bridge.stage()) {
                ContrastStage.Failed -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_failed),
                    value = bridge.reason().ifBlank { stringResource(R.string.inspector_contrast_failed_blank) },
                )

                ContrastStage.Empty -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_empty),
                    value = stringResource(R.string.inspector_contrast_empty),
                )

                else -> if (entry == null) {
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_stage_empty),
                        value = stringResource(R.string.inspector_contrast_empty),
                    )
                } else {
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_contrast_ratio),
                        value = String.format("%.2f", entry.ratio),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_contrast_pass_label),
                        value = if (entry.passes) {
                            stringResource(R.string.inspector_contrast_pass)
                        } else {
                            stringResource(R.string.inspector_contrast_fail)
                        },
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_contrast_suggestion),
                        value = suggestionText(entry.suggestion),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_stage),
                        value = contrastStageLabel(bridge.stage()),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(
                    stringResource(R.string.inspector_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    fgGray = 51
                    bgGray = 255
                    threshold = 4.5f
                }
                InkButton(stringResource(R.string.inspector_close), modifier = Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun suggestionText(suggestion: Suggestion): String = when (suggestion) {
    Suggestion.NONE -> stringResource(R.string.inspector_contrast_suggestion_none)
    Suggestion.DEEPEN -> stringResource(R.string.inspector_contrast_suggestion_deepen)
    Suggestion.LIGHTEN -> stringResource(R.string.inspector_contrast_suggestion_lighten)
}

@Composable
private fun contrastStageLabel(stage: ContrastStage): String = when (stage) {
    ContrastStage.Ready -> stringResource(R.string.inspector_stage_ready)
    ContrastStage.Degraded -> stringResource(R.string.inspector_stage_degraded)
    ContrastStage.Empty -> stringResource(R.string.inspector_stage_empty)
    ContrastStage.Failed -> stringResource(R.string.inspector_stage_failed)
}

/** 灰度打包色：r = g = b = [gray]。 */
private fun grayPacked(gray: Int): Int = gray.coerceIn(0, 255) * 0x010101

// ────────────────────────────────────────────────────────────────────────────
// 夜间遮罩合成预览（core `dimmask`）
// ────────────────────────────────────────────────────────────────────────────

/** 夜间遮罩合成预览弹层：调节系统亮度与遮罩不透明度，回读 core 并联合成暗度与保护命中标记。 */
@Composable
fun DimmaskPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { DimmaskInspectorBridge() }
    var sys by remember { mutableFloatStateOf(1f) }
    var mask by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        bridge.setSystemBrightness(sys)
        bridge.setMaskAlpha(mask)
    }

    InkBottomSheetHost(visible = visible, title = stringResource(R.string.inspector_dimmask_title), onDismiss = onDismiss) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InspectorSlider(
                label = stringResource(R.string.inspector_dimmask_sys),
                value = sys,
                min = 0f,
                max = 1f,
                valueText = String.format("%.2f", sys),
                onValueChange = { raw ->
                    val next = raw.coerceIn(0f, 1f)
                    sys = next
                    bridge.setSystemBrightness(next)
                },
            )
            InspectorSlider(
                label = stringResource(R.string.inspector_dimmask_mask),
                value = mask,
                min = 0f,
                max = 1f,
                valueText = String.format("%.2f", mask),
                onValueChange = { raw ->
                    val next = raw.coerceIn(0f, 1f)
                    mask = next
                    bridge.setMaskAlpha(next)
                },
            )

            val state = bridge.state()
            when (bridge.stage()) {
                DimmaskStage.Failed -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_failed),
                    value = bridge.reason() ?: stringResource(R.string.inspector_dimmask_failed_blank),
                )

                DimmaskStage.Empty -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_empty),
                    value = stringResource(R.string.inspector_dimmask_empty),
                )

                else -> {
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_dimmask_combined),
                        value = String.format("%.2f", state.combinedAlpha),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_dimmask_floor),
                        value = if (state.floorKept) stringResource(R.string.inspector_hit) else stringResource(R.string.inspector_miss),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_dimmask_capped),
                        value = if (state.capped) stringResource(R.string.inspector_hit) else stringResource(R.string.inspector_miss),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_stage),
                        value = dimmaskStageLabel(bridge.stage()),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(
                    stringResource(R.string.inspector_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    sys = 1f
                    mask = 0f
                }
                InkButton(stringResource(R.string.inspector_close), modifier = Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun dimmaskStageLabel(stage: DimmaskStage): String = when (stage) {
    DimmaskStage.Ready -> stringResource(R.string.inspector_stage_ready)
    DimmaskStage.Degraded -> stringResource(R.string.inspector_stage_degraded)
    DimmaskStage.Empty -> stringResource(R.string.inspector_stage_empty)
    DimmaskStage.Failed -> stringResource(R.string.inspector_stage_failed)
}

// ────────────────────────────────────────────────────────────────────────────
// 字号分级与每行字数（core `fontsize`）
// ────────────────────────────────────────────────────────────────────────────

/** 字号分级预览弹层：调节屏宽与字号，回读 core 每行字数、档位下标与降级 / 回落标记。 */
@Composable
fun FontsizeLadderSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { FontsizeInspectorBridge() }
    var widthPx by remember { mutableIntStateOf(1080) }
    var sizeX10 by remember { mutableIntStateOf(180) }

    LaunchedEffect(Unit) {
        bridge.resize(widthPx)
        bridge.setSize(sizeX10)
    }

    InkBottomSheetHost(visible = visible, title = stringResource(R.string.inspector_fontsize_title), onDismiss = onDismiss) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InspectorSlider(
                label = stringResource(R.string.inspector_fontsize_width),
                value = widthPx.toFloat(),
                min = 240f,
                max = 1080f,
                valueText = widthPx.toString(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(240, 1080)
                    widthPx = next
                    bridge.resize(next)
                    sizeX10 = bridge.state().sizeX10
                },
            )
            InspectorSlider(
                label = stringResource(R.string.inspector_fontsize_size),
                value = sizeX10.toFloat(),
                min = 100f,
                max = 320f,
                valueText = sizeX10.toString(),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(100, 320)
                    sizeX10 = next
                    bridge.setSize(next)
                },
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(
                    stringResource(R.string.inspector_fontsize_step_down),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.stepDown()
                    sizeX10 = bridge.state().sizeX10
                }
                InkButton(
                    stringResource(R.string.inspector_fontsize_step_up),
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.stepUp()
                    sizeX10 = bridge.state().sizeX10
                }
            }

            val state = bridge.state()
            when (bridge.stage()) {
                FontsizeStage.Failed -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_failed),
                    value = bridge.reason() ?: stringResource(R.string.inspector_fontsize_failed_blank),
                )

                FontsizeStage.Empty -> InspectorStateRow(
                    label = stringResource(R.string.inspector_stage_empty),
                    value = stringResource(R.string.inspector_fontsize_empty),
                )

                else -> {
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_fontsize_chars),
                        value = state.charsPerLine.toString(),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_fontsize_ladder),
                        value = ladderText(state.ladderIndex),
                    )
                    InspectorStateRow(
                        label = stringResource(R.string.inspector_fontsize_size),
                        value = state.sizeX10.toString(),
                    )
                    bridge.lastHint()?.let { hint ->
                        InspectorStateRow(
                            label = stringResource(R.string.inspector_stage),
                            value = hint,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(
                    stringResource(R.string.inspector_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    widthPx = 1080
                    sizeX10 = 180
                }
                InkButton(stringResource(R.string.inspector_close), modifier = Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

/** 档位下标文案：-1 表示不在八档内。 */
@Composable
private fun ladderText(ladderIndex: Int): String =
    if (ladderIndex < 0) {
        stringResource(R.string.inspector_fontsize_ladder_off)
    } else {
        stringResource(R.string.inspector_fontsize_ladder_index, ladderIndex + 1)
    }

// ────────────────────────────────────────────────────────────────────────────
// 共享展示件
// ────────────────────────────────────────────────────────────────────────────

/** 自检结果行：左标签右取值，取值走主色，标签走次色。 */
@Composable
private fun InspectorStateRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = label,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
            modifier = Modifier.weight(1f),
        )
        BasicText(
            text = value,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp, fontFamily = InkFonts.composeSansFamily),
        )
    }
}

/**
 * 参数滑杆：纯手势自绘，无 Material SeekBar / ripple；拖动只改本地草稿并回灌桥接。
 * 轨道与拇指取既有 token（绢帛底 / 暖金），不另造色值。
 */
@Composable
private fun InspectorSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    valueText: String,
    onValueChange: (Float) -> Unit,
) {
    val range = (max - min).takeIf { it > 0f } ?: 1f
    val fraction = ((value - min) / range).coerceIn(0f, 1f)
    val thumbHalfPx = with(LocalDensity.current) { 8.dp.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = label,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = valueText,
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp, fontFamily = InkFonts.composeSansFamily),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .pointerInput(min, max) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val width = size.width.toFloat().takeIf { it > 0f } ?: return@detectHorizontalDragGestures
                        val next = fraction + dragAmount / width
                        onValueChange(min + next.coerceIn(0f, 1f) * range)
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ComponentTokens.bgSurface),
            )
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ComponentTokens.brandGold),
            )
            Box(
                Modifier
                    .offset { IntOffset(((fraction * trackWidthPx) - thumbHalfPx).roundToInt(), 0) }
                    .size(16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}

package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.host.sourcesort.SortMark
import io.legado.app.core.host.sourcesort.SortWeights
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * core 书源域：书源分组排序查看面板（core `sourcesort`）。
 *
 * 面板内状态全部由 [SourcesortPreviewBridge] 委托 core Host 产出；本文件只做参数收集与结果上屏，
 * 不就地复制三因子打分、加权总分或等值兜底规则。面板不接既有书源排序 / 管理链路。
 */
@Composable
fun SourcesortPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { SourcesortPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.sourcesort_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicText(
                text = stringResource(R.string.sourcesort_preview_summary),
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
            )
            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.sourcesort_action_sample), modifier = Modifier.weight(1f)) {
                    bridge.loadSample()
                    view = bridge.snapshot()
                }
                InkButton(
                    stringResource(R.string.sourcesort_action_reset),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(12.dp))

            val counts = sourcesortDegradeCounts(view.state)
            BasicText(
                text = stringResource(
                    R.string.sourcesort_label_weights,
                    view.weights.availability,
                    view.weights.latency,
                    view.weights.enabled,
                ),
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 14.sp),
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = stringResource(R.string.sourcesort_label_direction) +
                    (if (view.ascending) stringResource(R.string.sourcesort_direction_asc)
                    else stringResource(R.string.sourcesort_direction_desc)),
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = markLabel(view.mark) +
                    (view.reason?.let { " · $it" }.orEmpty()),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
            Spacer(Modifier.height(12.dp))

            if (view.ordered.isEmpty()) {
                InkEmptyState(
                    message = view.reason?.let { stringResource(R.string.sourcesort_stage_failed) }
                        ?: stringResource(R.string.sourcesort_summary_empty),
                    state = if (view.reason != null) ComponentVisualState.OFFLINE else ComponentVisualState.EMPTY,
                    compact = true,
                )
            } else {
                BasicText(
                    text = sourcesortSummary(view.ordered),
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                )
                Spacer(Modifier.height(8.dp))
                view.ordered.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        BasicText(
                            text = "${item.rank}. ${item.id}",
                            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                        )
                        Spacer(Modifier.weight(1f))
                        BasicText(
                            text = stringResource(R.string.sourcesort_label_total, item.breakdown.total),
                            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                BasicText(
                    text = stringResource(
                        R.string.sourcesort_degrade_note,
                        counts.first,
                        counts.second,
                        counts.third,
                    ),
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(if (view.ascending) R.string.sourcesort_direction_desc else R.string.sourcesort_direction_asc),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.setDirection(!view.ascending)
                    view = bridge.snapshot()
                }
                InkButton(
                    stringResource(R.string.sourcesort_weight_default),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.applyWeights(SortWeights.Default.availability, SortWeights.Default.latency, SortWeights.Default.enabled)
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    stringResource(R.string.sourcesort_weight_avail_first),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.applyWeights(70, 20, 10)
                    view = bridge.snapshot()
                }
                InkButton(
                    stringResource(R.string.sourcesort_weight_latency_first),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.applyWeights(20, 70, 10)
                    view = bridge.snapshot()
                }
                InkButton(
                    stringResource(R.string.sourcesort_weight_enabled_first),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    bridge.applyWeights(20, 20, 60)
                    view = bridge.snapshot()
                }
            }
        }
    }
}

/** 处置标记人读标签；封闭枚举全覆盖，未知名回落原文。 */
@Composable
private fun markLabel(mark: SortMark): String = when (mark) {
    SortMark.OK -> stringResource(R.string.sourcesort_mark_ok)
    SortMark.CLAMPED -> stringResource(R.string.sourcesort_mark_clamped)
    SortMark.INVALID -> stringResource(R.string.sourcesort_mark_invalid)
}

/** 文本基础件：与既有预览面板同一套字色 / 字号口径。 */
@Composable
private fun BasicText(text: String, style: TextStyle) {
    androidx.compose.foundation.text.BasicText(text = text, style = style)
}

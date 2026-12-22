package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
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
import io.legado.app.core.host.dictpick.PickCandidate
import io.legado.app.core.host.dictpick.PickSpan
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * core 词典 / 朗读域三个只读预览面板（查看型入口，不接既有查词与朗读链路）。
 *
 * 面板内状态全部由 [DictpickPreviewBridge] / [DictionaryPopupPreviewBridge] /
 * [TtsvoicePreviewBridge] 委托 core Host 产出；本文件只做输入收集与结果上屏，
 * 不就地复制清洗、状态机或匹配规则。
 */

/** 取词清洗预览：选区文本 → core 剥标点 / 异体归并 / 最长候选，与 app 原始透传并排对照。 */
@Composable
fun DictpickPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { DictpickPreviewBridge() }
    var raw by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.dictpick_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = raw,
                onValueChange = { raw = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (raw.isBlank()) {
                        BasicText(stringResource(R.string.dictpick_hint_empty), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(stringResource(R.string.dictpick_action_parse), modifier = Modifier.weight(1f)) {
                    view = bridge.parse(raw, 0, raw.length)
                }
                InkButton(
                    stringResource(R.string.dictpick_action_longest),
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    val candidates = raw.split(Regex("\\s+")).filter { it.isNotEmpty() }
                        .mapIndexed { index, token -> PickCandidate(raw = token, span = PickSpan(index, index + token.length)) }
                    view = bridge.pickLongest(candidates)
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.dictpick_label_passthrough), view.passthrough.ifEmpty { "—" })
            PreviewRow(stringResource(R.string.dictpick_label_cleaned), view.word.ifEmpty { "—" })
            PreviewRow(stringResource(R.string.dictpick_label_normalized), view.normalized.ifEmpty { "—" })
            PreviewRow(stringResource(R.string.dictpick_label_mark), view.mark.toString())
            PreviewRow(stringResource(R.string.dictpick_label_stage), view.stage.toString())
            view.reason?.let { PreviewRow(stringResource(R.string.preview_label_reason), it, accent = true) }
            PreviewRow(
                stringResource(R.string.preview_label_stats),
                stringResource(R.string.dictpick_stats, view.stats.parses, view.stats.stripped, view.stats.variants, view.stats.empty, view.stats.invalid, view.stats.longest),
            )
        }
    }
}

/** 查词弹窗状态对照：手动触发事件，可视化 core 加载 / 去重 / STALE 丢弃状态机。 */
@Composable
fun DictionaryPopupPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { DictionaryPopupPreviewBridge() }
    var query by remember { mutableStateOf("") }
    var definitions by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.dict_popup_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (query.isBlank()) {
                        BasicText(stringResource(R.string.dict_popup_label_query), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            BasicTextField(
                value = definitions,
                onValueChange = { definitions = it },
                singleLine = true,
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (definitions.isBlank()) {
                        BasicText(stringResource(R.string.dict_popup_label_defs), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.dict_popup_action_query), modifier = Modifier.weight(1f)) {
                    bridge.query(query)
                    view = bridge.snapshot()
                }
                InkButton(stringResource(R.string.dict_popup_action_result), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    val defs = definitions.split(Regex("[,，\\n]")).filter { it.isNotBlank() }
                    bridge.deliverResult(query.trim(), null, defs, "预览")
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(stringResource(R.string.dict_popup_action_timeout), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.timeout()
                    view = bridge.snapshot()
                }
                InkButton(stringResource(R.string.dict_popup_action_retry), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.retry()
                    view = bridge.snapshot()
                }
                InkButton(stringResource(R.string.dict_popup_action_dismiss), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.dismiss()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.dict_popup_label_phase), view.phase.toString())
            PreviewRow(stringResource(R.string.dictpick_label_stage), view.stage.toString())
            PreviewRow(stringResource(R.string.dict_popup_label_mark), view.lastMark.toString())
            PreviewRow(stringResource(R.string.dict_popup_label_query), view.currentQuery ?: "—")
            PreviewRow(
                stringResource(R.string.dict_popup_label_result),
                view.result?.let { "${it.word}：${it.definitions.joinToString(" / ")}" } ?: "—",
            )
            view.reason?.let { PreviewRow(stringResource(R.string.preview_label_reason), it, accent = true) }
            PreviewRow(
                stringResource(R.string.preview_label_stats),
                stringResource(R.string.dict_popup_stats, view.stats.eventTotal, view.stats.rejectedCount, view.stats.dedupCount, view.stats.staleCount, view.stats.cachedCount),
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.dict_popup_rule_legend),
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/** 音色候选匹配：语种 + 性别偏好 → core 候选排序结果，并附与 app 系统引擎枚举的差别说明。 */
@Composable
fun TtsvoicePreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { TtsvoicePreviewBridge() }
    var language by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.ttsvoice_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicTextField(
                    value = language,
                    onValueChange = { language = it },
                    singleLine = true,
                    textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    decorationBox = { inner ->
                        if (language.isBlank()) {
                            BasicText(stringResource(R.string.ttsvoice_label_language), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                        }
                        inner()
                    },
                )
                BasicTextField(
                    value = gender,
                    onValueChange = { gender = it },
                    singleLine = true,
                    textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    decorationBox = { inner ->
                        if (gender.isBlank()) {
                            BasicText(stringResource(R.string.ttsvoice_label_gender), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                        }
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(stringResource(R.string.ttsvoice_action_load), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
                    view = bridge.snapshot()
                }
                InkButton(stringResource(R.string.ttsvoice_action_match), modifier = Modifier.weight(1f)) {
                    bridge.match(language.trim(), gender.trim())
                    view = bridge.snapshot()
                }
                InkButton(stringResource(R.string.dictpick_action_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(stringResource(R.string.dictpick_label_stage), view.stage.toString())
            PreviewRow(
                stringResource(R.string.ttsvoice_label_chosen),
                view.chosen?.let { "${it.voiceId}${if (it.fallback) stringResource(R.string.ttsvoice_fallback_mark) else ""}" } ?: "—",
            )
            PreviewRow(stringResource(R.string.dict_popup_label_mark), view.lastMark.toString())
            view.reason?.let { PreviewRow(stringResource(R.string.preview_label_reason), it, accent = true) }
            PreviewRow(
                stringResource(R.string.ttsvoice_label_candidates),
                view.candidates.joinToString("、") { "${it.label}/${it.language}/${it.gender}" }.ifEmpty { "—" },
            )
            PreviewRow(
                stringResource(R.string.preview_label_stats),
                "事件 ${view.stats.eventTotal} · 非法 ${view.stats.invalidCount} · 完成 ${view.stats.finishedCount} · 回退 ${view.stats.fallbackCount}",
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.ttsvoice_diff_note),
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

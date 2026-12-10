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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.dictpick.PickCandidate
import io.legado.app.core.host.dictpick.PickSpan
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "取词清洗预览") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = raw,
                onValueChange = { raw = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (raw.isBlank()) {
                        io.legado.app.ui.config.settings.BasicText("输入待解析文本", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton("解析", modifier = Modifier.weight(1f)) {
                    view = bridge.parse(raw, 0, raw.length)
                }
                InkButton(
                    "最长词",
                    variant = InkButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                ) {
                    val candidates = raw.split(Regex("\\s+")).filter { it.isNotEmpty() }
                        .mapIndexed { index, token -> PickCandidate(raw = token, span = PickSpan(index, index + token.length)) }
                    view = bridge.pickLongest(candidates)
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow("原文透传", view.passthrough.ifEmpty { "—" })
            PreviewRow("清洗后", view.word.ifEmpty { "—" })
            PreviewRow("归一后", view.normalized.ifEmpty { "—" })
            PreviewRow("标记", view.mark.toString())
            PreviewRow("阶段", view.stage.toString())
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "解析 ${view.stats.parses} · 剥标点 ${view.stats.stripped} · 归并 ${view.stats.variants} · 空 ${view.stats.empty} · 非法 ${view.stats.invalid} · 最长 ${view.stats.longest}",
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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "查词弹窗状态对照") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (query.isBlank()) {
                        io.legado.app.ui.config.settings.BasicText("查询词", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            BasicTextField(
                value = definitions,
                onValueChange = { definitions = it },
                singleLine = true,
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (definitions.isBlank()) {
                        io.legado.app.ui.config.settings.BasicText("释义", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("查词", modifier = Modifier.weight(1f)) {
                    bridge.query(query)
                    view = bridge.snapshot()
                }
                InkButton("出结果", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    val defs = definitions.split(Regex("[,，\\n]")).filter { it.isNotBlank() }
                    bridge.deliverResult(query.trim(), null, defs, "预览")
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("超时", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.timeout()
                    view = bridge.snapshot()
                }
                InkButton("重试", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.retry()
                    view = bridge.snapshot()
                }
                InkButton("收起", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.dismiss()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow("阶段", view.phase.toString())
            PreviewRow("阶段", view.stage.toString())
            PreviewRow("标记", view.lastMark.toString())
            PreviewRow("查询词", view.currentQuery ?: "—")
            PreviewRow(
                "结果",
                view.result?.let { "${it.word}：${it.definitions.joinToString(" / ")}" } ?: "—",
            )
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "事件 ${view.stats.eventTotal} · 拒 ${view.stats.rejectedCount} · 去重 ${view.stats.dedupCount} · 丢弃 ${view.stats.staleCount} · 缓存 ${view.stats.cachedCount}",
            )
            Spacer(Modifier.height(12.dp))
            io.legado.app.ui.config.settings.BasicText(
                "规则说明",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "音色候选匹配") {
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
                    textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    decorationBox = { inner ->
                        if (language.isBlank()) {
                            io.legado.app.ui.config.settings.BasicText("语种", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                        }
                        inner()
                    },
                )
                BasicTextField(
                    value = gender,
                    onValueChange = { gender = it },
                    singleLine = true,
                    textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    decorationBox = { inner ->
                        if (gender.isBlank()) {
                            io.legado.app.ui.config.settings.BasicText("性别", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                        }
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton("载入候选", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
                    view = bridge.snapshot()
                }
                InkButton("匹配", modifier = Modifier.weight(1f)) {
                    bridge.match(language.trim(), gender.trim())
                    view = bridge.snapshot()
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow("阶段", view.stage.toString())
            PreviewRow(
                "已选音色",
                view.chosen?.let { "${it.voiceId}${if (it.fallback) "（回退）" else ""}" } ?: "—",
            )
            PreviewRow("标记", view.lastMark.toString())
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "候选列表",
                view.candidates.joinToString("、") { "${it.label}/${it.language}/${it.gender}" }.ifEmpty { "—" },
            )
            PreviewRow(
                "统计",
                "事件 ${view.stats.eventTotal} · 非法 ${view.stats.invalidCount} · 完成 ${view.stats.finishedCount} · 回退 ${view.stats.fallbackCount}",
            )
            Spacer(Modifier.height(12.dp))
            io.legado.app.ui.config.settings.BasicText(
                "仅预览：按语种与性别偏好查看候选排序，不改既有朗读音色配置。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        io.legado.app.ui.config.settings.BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif))
        io.legado.app.ui.config.settings.BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

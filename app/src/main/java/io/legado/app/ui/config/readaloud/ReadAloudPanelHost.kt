package io.legado.app.ui.config.readaloud

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.audiobar.TrackStage
import io.legado.app.core.host.audiochapter.ChapterStage
import io.legado.app.core.host.ttsseek.SeekRange
import io.legado.app.core.host.ttsseek.TtsseekStage
import io.legado.app.core.host.ttsrate.RateStage
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.readaloud.bridge.AudioBarBridge
import io.legado.app.ui.config.readaloud.bridge.AudiochapterBridge
import io.legado.app.ui.config.readaloud.bridge.TtsrateBridge
import io.legado.app.ui.config.readaloud.bridge.TtsseekBridge
import io.legado.app.ui.config.readaloud.bridge.barProgressText
import io.legado.app.ui.config.readaloud.bridge.barStageLabel
import io.legado.app.ui.config.readaloud.bridge.chapterSpanText
import io.legado.app.ui.config.readaloud.bridge.chapterStateSummary
import io.legado.app.ui.config.readaloud.bridge.dialLabel
import io.legado.app.ui.config.readaloud.bridge.rateDisplay
import io.legado.app.ui.config.readaloud.bridge.seekRangeText
import io.legado.app.ui.config.readaloud.bridge.seekTargetLabel

/**
 * 朗读面板宿主：把设置页注册行（[ReadAloudPanelRoute]）分发到对应 core Host 面板。
 *
 * 接线口径：
 *  - 注册点在 B3 设置页「阅读 → 朗读」分组（`b3ReadAloudPanelRows`）；点击经 `openReadAloud(route)`
 *    上交设置页宿主挂面板；本宿主不直接读偏好、不碰数据库。
 *  - 每个面板内部构造对应桥，桥把输入翻译成 core 事件；面板只回读 core 状态 / 统计做展示，
 *    不重复实现 core 判定规则。
 *  - 空态（core 尚未收到有效记录）落 [InkEmptyState] 兜底文案；失败态保留上次结果并显式提示，
 *    不留白页。本面板为朗读域对照面板，不改写既有朗读 / 播放链路。
 */
@Composable
fun ReadAloudPanelHost(route: ReadAloudPanelRoute, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        BasicText(
            text = route.title,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
        )
        Spacer(Modifier.height(4.dp))
        BasicText(
            text = route.summary,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
        )
        Spacer(Modifier.height(12.dp))
        when (route) {
            ReadAloudPanelRoute.AUDIOCHAPTER -> AudiochapterPanel()
            ReadAloudPanelRoute.AUDIOBAR -> AudioBarPanel()
            ReadAloudPanelRoute.TTSRATE -> TtsratePanel()
            ReadAloudPanelRoute.TTSSEEK -> TtsseekPanel()
        }
    }
}

/** 章节切分面板：读桥切片快照与整除 / 余数修正标记。 */
@Composable
private fun AudiochapterPanel() {
    var bridge by remember { mutableStateOf(AudiochapterBridge()) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    when {
        view.stage == ChapterStage.Failed -> InkEmptyState(
            message = "章节切分不可用：${view.reason ?: "参数非法"}",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        view.spans.isEmpty() -> InkEmptyState(message = "暂无章节切片，载入演示后查看均分对照", compact = true)
        else -> {
            LedgerRow("概览", chapterStateSummary(
                io.legado.app.core.host.audiochapter.ChapterState(view.spans, view.totalMs, view.chapterCount),
            ))
            view.spans.forEach { span ->
                LedgerRow("切片", chapterSpanText(span))
            }
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = "标记：${view.lastMark.name} · 提示：${view.lastHint ?: "无"}",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        InkButton("载入演示", modifier = Modifier.weight(1f)) {
            bridge.split(totalMs = 10_000L, chapterCount = 4)
            view = bridge.snapshot()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            view = bridge.snapshot()
        }
    }
}

/** 朗读浮条面板：读桥播放段 / 进度 / 闪避状态。 */
@Composable
private fun AudioBarPanel() {
    var bridge by remember { mutableStateOf(AudioBarBridge()) }
    var view by remember { mutableStateOf(bridge.snapshot()) }
    var stageIndex by remember { mutableStateOf(0) }

    when {
        view.hostStage == io.legado.app.core.host.audiobar.AudioStage.Failed -> InkEmptyState(
            message = "朗读浮条不可用：${view.reason ?: "状态不变量被破坏"}",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        view.durationMs <= 0L -> InkEmptyState(message = "尚未选轨，载入演示曲目后查看浮条", compact = true)
        else -> {
            LedgerRow("段落", barStageLabel(view.stage))
            LedgerRow("进度", barProgressText(
                io.legado.app.core.host.audiobar.AudioState(
                    stage = view.stage,
                    playing = view.playing,
                    progressMs = view.progressMs,
                    durationMs = view.durationMs,
                    ducked = view.ducked,
                ),
            ))
            LedgerRow("状态", if (view.playing) "播放中" else "已暂停")
            LedgerRow("闪避", if (view.ducked) "已压低" else "未压低")
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = "标记：${view.lastMark.name} · 提示：${view.lastHint ?: "无"}",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        InkButton(if (view.playing) "暂停" else "起播", modifier = Modifier.weight(1f)) {
            if (view.playing) bridge.pause() else bridge.play()
            view = bridge.snapshot()
        }
        InkButton("进度 3000ms", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.seek(3_000L)
            view = bridge.snapshot()
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        InkButton("切段", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            val stage = TrackStage.entries[stageIndex % TrackStage.entries.size]
            stageIndex += 1
            bridge.setStage(stage)
            view = bridge.snapshot()
        }
        InkButton(if (view.ducked) "解除闪避" else "闪避", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.duck(!view.ducked)
            view = bridge.snapshot()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            stageIndex = 0
            view = bridge.snapshot()
        }
    }
}

/** 语速档位面板：读桥档位 → 倍率换算快照。 */
@Composable
private fun TtsratePanel() {
    var bridge by remember { mutableStateOf(TtsrateBridge()) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    when {
        view.stage == RateStage.Failed -> InkEmptyState(
            message = "语速换算不可用：${view.reason ?: "上下文上下界非法"}",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        !view.loaded -> InkEmptyState(message = "未载换算上下文，载入演示后查看档位倍率", compact = true)
        else -> {
            LedgerRow("倍率", rateDisplay(view.rate))
            LedgerRow("档位", dialLabel(
                io.legado.app.core.host.ttsrate.RateState(
                    rate = view.rate,
                    dial = view.dial,
                    clamped = view.clamped,
                    loaded = view.loaded,
                    lastEventMs = view.lastEventMs,
                ),
            ))
            LedgerRow("夹紧", if (view.clamped) "已越界夹紧" else "未夹紧")
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = "标记：${view.lastMark.name} · 提示：${view.lastHint ?: "无"}",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        InkButton("载入上下文", modifier = Modifier.weight(1f)) {
            bridge.loadContext(minDial = 0, maxDial = 100, minRate = 0.5, maxRate = 3.0)
            view = bridge.snapshot()
        }
        InkButton("换算 50 档", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.convert(dial = 50, nowMs = 0L)
            view = bridge.snapshot()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            view = bridge.snapshot()
        }
    }
}

/** 朗读定位面板：读桥区间表与落点目标快照。 */
@Composable
private fun TtsseekPanel() {
    var bridge by remember { mutableStateOf(TtsseekBridge()) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    when {
        view.stage == TtsseekStage.Failed -> InkEmptyState(
            message = "朗读定位不可用：${view.reason.ifBlank { "区间表非法" }}",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        view.ranges.isEmpty() -> InkEmptyState(message = "暂无跳转区间，载入演示后查看定位对照", compact = true)
        else -> {
            LedgerRow("落点", seekTargetLabel(view.target))
            LedgerRow("回退", if (view.target.fallback) "已回退最近位置" else "未回退")
            Spacer(Modifier.height(8.dp))
            view.ranges.forEach { range ->
                LedgerRow("区间", seekRangeText(range))
            }
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = "提示：${view.lastHint.ifBlank { "无" }}",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        InkButton("载入区间", modifier = Modifier.weight(1f)) {
            bridge.loadRanges(
                listOf(
                    SeekRange(paraIndex = 0, sentenceIndex = 0, start = 0, end = 80),
                    SeekRange(paraIndex = 0, sentenceIndex = 1, start = 80, end = 160),
                    SeekRange(paraIndex = 1, sentenceIndex = 0, start = 160, end = 240),
                ),
            )
            view = bridge.snapshot()
        }
        InkButton("点按 120", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.seek(offset = 120, nowMs = 0L)
            view = bridge.snapshot()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.reset()
            view = bridge.snapshot()
        }
    }
}

/** 台账面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun LedgerRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp))
        BasicText(
            value,
            style = TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
            ),
        )
    }
}

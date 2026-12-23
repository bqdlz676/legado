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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * core 音频与朗读域三个查看型面板（朗读队列、淡入淡出包络、断点续播 / 书签）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做参数收集与结果上屏，
 * 不就地复制排序、包络增益、续听钳制或书签合并规则。面板不接既有朗读 / 播放链路。
 */

// ────────────────────────────────────────────────────────────────────────────
// 入口 1：朗读队列查看器（core `ttsqueue`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun TtsqueuePreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { TtsqueuePreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "朗读队列查看器") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("载入样例", modifier = Modifier.weight(1f)) {
                    bridge.loadSample()
                    view = bridge.snapshot()
                }
                InkButton("下一条", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.next(nowMs = 1_700_000_000_000L)
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("打断", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.interrupt(nowMs = 1_700_000_000_000L)
                    view = bridge.snapshot()
                }
                InkButton("恢复", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.resume(nowMs = 1_700_000_001_000L)
                    view = bridge.snapshot()
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow("队列态", view.stage.toString())
            PreviewRow(
                "当前条目",
                view.current?.let { "${it.itemId} · 第${it.chapterIndex}章 偏移${it.offset} · ${it.text}" } ?: "—",
            )
            PreviewRow(
                "挂起条目",
                view.held?.let { "${it.itemId} · 第${it.chapterIndex}章 偏移${it.offset}" } ?: "无挂起条目",
            )
            PreviewRow(
                "队列剩余",
                view.items.joinToString("、") { "${it.itemId}（${it.chapterIndex}/${it.offset}）" }.ifEmpty { "队列为空" },
            )
            PreviewRow("处置标记", view.lastMark.toString())
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "事件 ${view.stats.eventTotal} · 非法 ${view.stats.invalidCount} · 完成 ${view.stats.finishedCount} · 打断 ${view.stats.interruptedCount} · 恢复 ${view.stats.resumedCount}",
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                "app 既有朗读链路按段落顺序播报；core 队列按章下标 + 偏移排序，支持打断挂起与跨章出队。本面板只做对照查看，不改写既有播放链。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 2：音频淡入淡出包络预览（core `audiofade`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun AudiofadePreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { AudiofadePreviewBridge() }
    var probeIndex by remember { mutableIntStateOf(0) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "淡入淡出包络预览") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("载入样例包络", modifier = Modifier.weight(1f)) {
                    val env = AudiofadePreviewBridge.SampleEnvelope
                    bridge.define(env.fadeInStartMs, env.fadeInEndMs, env.fadeOutStartMs, env.fadeOutEndMs)
                    probeIndex = 0
                    view = bridge.snapshot()
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    probeIndex = 0
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val probeTime = AudiofadePreviewBridge.SampleProbeTimes[probeIndex]
                InkButton("取样 ${probeTime}ms", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.probe(probeTime)
                    probeIndex = (probeIndex + 1) % AudiofadePreviewBridge.SampleProbeTimes.size
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(
                "包络点",
                view.envelope?.let { "0 点 ${it.fadeInStartMs}ms → 止 ${it.fadeInEndMs}ms；淡出起 ${it.fadeOutStartMs}ms → 止 ${it.fadeOutEndMs}ms" }
                    ?: "未定义包络",
            )
            PreviewRow("当前增益", view.gain.toString())
            PreviewRow("包络态", view.stage.toString())
            PreviewRow("处置标记", view.lastMark.toString())
            PreviewRow(
                "取样轨迹",
                view.samples.joinToString("；") { "${it.nowMs}ms→${it.gain}" }.ifEmpty { "尚未取样" },
            )
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "事件 ${view.stats.eventTotal} · 非法 ${view.stats.invalidCount} · 越界夹紧 ${view.stats.clampedCount} · 渐变 ${view.stats.rampCount} · 保持 ${view.stats.holdCount}",
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                "增益口径：淡入段 0→1000，保持段 1000，淡出段 1000→0；包络之外夹紧到 0。本面板只预览 core 包络取样结果，不改写既有播放器淡入淡出设置。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────────────
// 入口 3：断点续播 / 音频书签规则对照（core `audioresume` + `audiobookmark`）
// ────────────────────────────────────────────────────────────────────────────

@Composable
fun AudioResumeBookmarkPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { AudioResumeBookmarkPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "断点续播 / 书签对照") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("载入上下文", modifier = Modifier.weight(1f)) {
                    bridge.loadContext(chapterCount = 3, chapterLengthMs = 1_000L)
                    view = bridge.snapshot()
                }
                InkButton("中段续听", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.resume(chapterIndex = 0, lastPositionMs = 420L, playedMs = 400L)
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("越界续听", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.resume(chapterIndex = 0, lastPositionMs = 1_200L, playedMs = 900L)
                    view = bridge.snapshot()
                }
                InkButton("读完顺延", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.resume(chapterIndex = 0, lastPositionMs = 900L, playedMs = 1_000L)
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(
                "续听落点",
                "第${view.resumePoint.chapterIndex}章 · ${view.resumePoint.offsetMs}ms" +
                    if (view.resumePoint.advanced) "（读完顺延）" else "",
            )
            PreviewRow("续听态 / 标记", "${view.resumeStage} · ${view.resumeMark}")
            view.resumeReason?.let { PreviewRow("续听原因", it, accent = true) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton("载入样例书签", modifier = Modifier.weight(1f)) {
                    bridge.loadBookmarks(AudioResumeBookmarkPreviewBridge.SampleBookmarks, AudioResumeBookmarkPreviewBridge.SAMPLE_THRESHOLD_MS)
                    view = bridge.snapshot()
                }
                InkButton("删除首条", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    view.bookmarks.firstOrNull()?.let { bridge.removeBookmark(it.id) }
                    view = bridge.snapshot()
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    bridge.reset()
                    view = bridge.snapshot()
                }
            }
            Spacer(Modifier.height(16.dp))
            PreviewRow(
                "书签表",
                view.bookmarks.joinToString("；") { "${it.id} · ${it.chapterId} @${it.positionMs}ms" }.ifEmpty { "暂无书签" },
            )
            PreviewRow("书签态 / 标记", "${view.bookmarkStage} · ${view.bookmarkMark}")
            PreviewRow(
                "书签统计",
                "事件 ${view.bookmarkStats.eventTotal} · 去重 ${view.bookmarkStats.duplicateCount} · 合并 ${view.bookmarkStats.mergedCount} · 存活 ${view.bookmarkStats.survivorsCount}",
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                "续听口径：位置越界钳到章内，本章读完跳到下一章起点；书签口径：同章同位去重，临近书签合并留位置更早者。本面板只做规则对照，不改写既有播放进度持久化。",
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

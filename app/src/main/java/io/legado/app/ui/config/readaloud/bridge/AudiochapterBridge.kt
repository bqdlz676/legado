package io.legado.app.ui.config.readaloud.bridge

import io.legado.app.core.host.audiochapter.AudiochapterHost
import io.legado.app.core.host.audiochapter.AudiochapterStats
import io.legado.app.core.host.audiochapter.ChapterEvent
import io.legado.app.core.host.audiochapter.ChapterMark
import io.legado.app.core.host.audiochapter.ChapterSpan
import io.legado.app.core.host.audiochapter.ChapterStage
import io.legado.app.core.host.audiochapter.ChapterState

/**
 * 章节切分桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的均分 / 复位动作翻译成 core `audiochapter` 事件；
 *  base = total / count、余数前置补 1ms、相邻首尾相接、末章尾界等于总时长等口径全部收口在
 *    [AudiochapterHost]，本桥不复制切分规则。
 *  - 非法（总时长为负或章节数非正）落 Failed，不改既有切片；桥侧不做 try-catch 兜底。
 */
class AudiochapterBridge(
    private val host: AudiochapterHost = AudiochapterHost(),
) {

    /** 按总时长与章节数均分；非法参数由 core 落 Failed。 */
    fun split(totalMs: Long, chapterCount: Int) {
        host.dispatch(ChapterEvent.Split(totalMs, chapterCount))
    }

    /** 复位：清空切片（累计统计不清零）。 */
    fun reset() {
        host.dispatch(ChapterEvent.Reset)
    }

    /** 当前切分快照只读视图。 */
    fun snapshot(): AudiochapterView {
        val state = host.state
        return AudiochapterView(
            spans = state.spans,
            totalMs = state.totalMs,
            chapterCount = state.chapterCount,
            stage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }
}

/**
 * 一帧章节切分对照视图（app 上屏模型，纯数据）。
 *
 * @property spans 章节起止切片（endMs 排他尾界）。
 * @property totalMs 原始总时长毫秒。
 * @property chapterCount 章节数。
 * @property stage core 显式四态：Ready / Degraded / Empty / Failed。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats 累计只读统计。
 */
data class AudiochapterView(
    val spans: List<ChapterSpan>,
    val totalMs: Long,
    val chapterCount: Int,
    val stage: ChapterStage,
    val reason: String?,
    val lastMark: ChapterMark,
    val lastHint: String?,
    val stats: AudiochapterStats,
)

/**
 * 章节概览摘要纯函数：章节数 + 总时长毫秒；空态（0 章）返回空串落空态文案。
 * 纯 JVM，供面板摘要行与单测复用同一口径。
 */
fun chapterStateSummary(state: ChapterState): String {
    if (state.chapterCount <= 0) return ""
    return "${state.chapterCount} 章 · ${state.totalMs} ms"
}

/**
 * 单章切片人读文案纯函数：下标 + 起止毫秒 + 本章时长。
 * 纯 JVM，供面板条目行与单测复用同一口径。
 */
fun chapterSpanText(span: ChapterSpan): String =
    "第 ${span.index + 1} 章：${span.startMs}–${span.endMs}（${span.lengthMs} ms）"

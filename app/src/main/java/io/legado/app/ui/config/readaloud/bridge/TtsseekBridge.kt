package io.legado.app.ui.config.readaloud.bridge

import io.legado.app.core.host.ttsseek.SeekRange
import io.legado.app.core.host.ttsseek.SeekTarget
import io.legado.app.core.host.ttsseek.TtsseekEvent
import io.legado.app.core.host.ttsseek.TtsseekHost
import io.legado.app.core.host.ttsseek.TtsseekStage
import io.legado.app.core.host.ttsseek.TtsseekState
import io.legado.app.core.host.ttsseek.TtsseekStats

/**
 * 朗读定位桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的载入区间表 / 点按偏移 / 复位动作翻译成 core `ttsseek` 事件；
 *    区间命中、段句边界衔接、越界回退最近有效位置并置 fallback 标记等口径全部收口在
 *    [TtsseekHost]，本桥不复制定位规则。
 */
class TtsseekBridge(
    private val host: TtsseekHost = TtsseekHost(),
) {

    /** 载入跳转区间表；区间非法或下标为负由 core 落 Failed。 */
    fun loadRanges(ranges: List<SeekRange>) {
        host.dispatch(TtsseekEvent.LoadRanges(ranges))
    }

    /** 点按一个字符偏移；[nowMs] 由面板传入，core 不读系统钟。 */
    fun seek(offset: Int, nowMs: Long) {
        host.dispatch(TtsseekEvent.Seek(offset, nowMs))
    }

    /** 复位到初始快照（累计统计不清零）。 */
    fun reset() {
        host.dispatch(TtsseekEvent.Reset)
    }

    /** 当前定位快照只读视图。 */
    fun snapshot(): TtsseekView {
        val state = host.state
        return TtsseekView(
            ranges = state.ranges,
            target = state.target,
            loaded = state.loaded,
            lastEventMs = state.lastEventMs,
            stage = host.stage,
            reason = host.reason,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }
}

/**
 * 一帧朗读定位对照视图（app 上屏模型，纯数据）。
 *
 * @property ranges 可读区间表（段 / 句下标 + 原文区间 [start, end)）。
 * @property target 当前跳转目标；[SeekTarget.Empty] 表示尚无有效落点。
 * @property loaded 是否已载入区间表。
 * @property lastEventMs 最近一次事件时间戳（壳层传入）。
 * @property stage core 显式四态：Ready / Degraded / Empty / Failed。
 * @property reason Failed 携带原因；常规态为空串。
 * @property lastHint 最近一次可读提示码；无则空串。
 * @property stats 累计只读统计。
 */
data class TtsseekView(
    val ranges: List<SeekRange>,
    val target: SeekTarget,
    val loaded: Boolean,
    val lastEventMs: Long,
    val stage: TtsseekStage,
    val reason: String,
    val lastHint: String,
    val stats: TtsseekStats,
)

/**
 * 落点人读文案纯函数：段 / 句下标 + 实际落定偏移；空目标（下标 -1）返回空串落空态文案。
 * 纯 JVM，供面板落点行与单测复用同一口径。
 */
fun seekTargetLabel(target: SeekTarget): String {
    if (target.paraIndex < 0 || target.sentenceIndex < 0) return ""
    return "段 ${target.paraIndex} · 句 ${target.sentenceIndex} · 偏移 ${target.landedOffset}"
}

/**
 * 区间条目人读文案纯函数：段 / 句下标 + [start, end) 原文区间。
 * 纯 JVM，供面板区间列表与单测复用同一口径。
 */
fun seekRangeText(range: SeekRange): String =
    "段 ${range.paraIndex} · 句 ${range.sentenceIndex}：${range.start}–${range.end}"

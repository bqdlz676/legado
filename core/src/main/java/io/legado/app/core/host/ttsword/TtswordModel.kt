package io.legado.app.core.host.ttsword

/**
 * 朗读跟随高亮 · 句内进度模型（纯 JVM 纯数据，不持有 UI / 平台类型）。
 * 本包独立声明句段、进度快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：当前朗读位置落到某一句段；句内进度为 0–1000 的整数；
 * 位置越界时夹紧到最近有效句段，不丢句、不抛异常。
 */

/** 一个可读句段：原文区间 [start, end) 与稳定标签。 */
const val PROGRESS_MAX = 1000

/** 句内进度量程：句内位置折算到 0–1000，超出夹紧。 */
data class WordSegment(
    val start: Int,
    val end: Int,
    val label: String,
)

/**
 * 宿主快照：句段表、当前光标、命中句段下标、命中区间、句内进度、是否被夹紧。
 * currentIndex 为 -1 表示尚无有效句段。
 */
data class TtswordState(
    val segments: List<WordSegment>,
    val cursor: Int,
    val currentIndex: Int,
    val curStart: Int,
    val curEnd: Int,
    val progress: Int,
    val clamped: Boolean,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，命中与进度口径收口在 [TtswordHost]。 */
sealed interface TtswordEvent {

    /** 载入句段表；区间非法（end < start）落 Failed。 */
    data class LoadSegments(
        val segments: List<WordSegment>,
    ) : TtswordEvent

    /** 移动朗读光标；nowMs 由壳层传入，本包不读系统钟。 */
    data class Move(
        val cursor: Int,
        val nowMs: Long,
    ) : TtswordEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TtswordEvent
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 光标越界被夹紧；
 * [Empty] 未载上下文或句段表为空；[Failed] 句段区间非法。
 */
sealed interface TtswordStage {

    data object Ready : TtswordStage

    data object Degraded : TtswordStage

    data object Empty : TtswordStage

    data object Failed : TtswordStage
}

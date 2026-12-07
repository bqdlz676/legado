package io.legado.app.core.host.ttspara

/**
 * 朗读跟随高亮 · 段落队列模型（纯 JVM 纯数据，不持有 UI / 平台类型）。
 * 本包独立声明句段、段落快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：段落按换行切分；句段按句末标点（。！？!?；;）切分；
 * 每个句段给出原文首尾字符偏移、字数与整数毫秒预计时长。
 */

/** 朗读队列中的一个句段：原文区间 [start, end)、字数与整数毫秒预计时长。 */
data class ParaSentence(
    val text: String,
    val start: Int,
    val end: Int,
    val charCount: Int,
    val estMs: Int,
)

/** 一个朗读段落：句段集合，含段落首尾偏移、字数与累计预计时长。 */
data class ParaBlock(
    val paraIndex: Int,
    val start: Int,
    val end: Int,
    val charCount: Int,
    val estMs: Int,
    val sentences: List<ParaSentence>,
)

/** 宿主快照：段落队列、语速（字 / 分钟）、是否已载入上下文、最近事件时间戳。 */
data class TtsparaState(
    val blocks: List<ParaBlock>,
    val charsPerMin: Int,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，切分与时长口径收口在 [TtsparaHost]。 */
sealed interface TtsparaEvent {

    /** 载入语速；必须为正整数，否则落 Failed。 */
    data class LoadContext(
        val charsPerMin: Int,
    ) : TtsparaEvent

    /** 按段落 / 句子组装朗读队列；nowMs 由壳层传入，本包不读系统钟。 */
    data class Compose(
        val text: String,
        val nowMs: Long,
    ) : TtsparaEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TtsparaEvent
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 存在无句末标点被迫收口的段落；
 * [Empty] 未载上下文或空文本；[Failed] 语速非法。
 */
sealed interface TtsparaStage {

    data object Ready : TtsparaStage

    data object Degraded : TtsparaStage

    data object Empty : TtsparaStage

    data object Failed : TtsparaStage
}

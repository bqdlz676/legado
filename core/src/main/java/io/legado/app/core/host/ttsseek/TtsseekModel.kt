package io.legado.app.core.host.ttsseek

/**
 * 朗读跟随高亮 · 点按跳转模型（纯 JVM 纯数据，不持有 UI / 平台类型）。
 * 本包独立声明跳转区间、目标快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：点按字符偏移落到某段某句；越界时回退到最近有效位置，
 * 回退位置在目标快照里显式置 fallback 标记，不静默吞掉。
 */

/** 一个可读区间：所属段落 / 句下标与原文区间 [start, end)。 */
data class SeekRange(
    val paraIndex: Int,
    val sentenceIndex: Int,
    val start: Int,
    val end: Int,
)

/**
 * 跳转目标：落点段 / 句下标、区间、实际落定偏移与回退标记。
 * [Empty] 表示尚无有效目标，字段全零、下标 -1。
 */
data class SeekTarget(
    val paraIndex: Int,
    val sentenceIndex: Int,
    val start: Int,
    val end: Int,
    val landedOffset: Int,
    val fallback: Boolean,
) {

    companion object {

        /** 空目标：尚无有效落点，避免 null 兜底。 */
        val Empty: SeekTarget = SeekTarget(-1, -1, 0, 0, 0, false)
    }
}

/** 宿主快照：区间表、当前跳转目标、是否已载入上下文、最近事件时间戳。 */
data class TtsseekState(
    val ranges: List<SeekRange>,
    val target: SeekTarget,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，命中与回退口径收口在 [TtsseekHost]。 */
sealed interface TtsseekEvent {

    /** 载入跳转区间表；区间非法或下标为负落 Failed。 */
    data class LoadRanges(
        val ranges: List<SeekRange>,
    ) : TtsseekEvent

    /** 点按一个字符偏移；nowMs 由壳层传入，本包不读系统钟。 */
    data class Seek(
        val offset: Int,
        val nowMs: Long,
    ) : TtsseekEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TtsseekEvent
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 偏移越界被回退；
 * [Empty] 未载上下文或区间表为空；[Failed] 区间表非法。
 */
sealed interface TtsseekStage {

    data object Ready : TtsseekStage

    data object Degraded : TtsseekStage

    data object Empty : TtsseekStage

    data object Failed : TtsseekStage
}

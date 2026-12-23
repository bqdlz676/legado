package io.legado.app.core.host.ttsvoice

/**
 * 音色匹配模型：纯 JVM 纯数据，不持有 UI / 平台类型；
 * 本包独立声明记录、快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：先按语种 + 性别偏好精确命中；次按语种命中任意性别；
 * 都缺档时回退候选表首条并标 Degraded / fallback。候选表为空落 Empty。
 */

/** 候选音色（不可变，外部只读）。 */
data class VoiceCandidate(
    val voiceId: String,
    val language: String,
    val gender: String,
    val label: String,
)

/** 命中结果（不可变，外部只读）；fallback 为 true 表示缺档回退。 */
data class VoiceChoice(
    val voiceId: String,
    val fallback: Boolean,
)

/** 宿主快照（不可变，外部只读）；未匹配时命中间为空占位。 */
data class VoiceState(
    val candidates: List<VoiceCandidate>,
    val chosen: VoiceChoice?,
    val language: String,
    val gender: String,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TtsvoiceHost]。 */
sealed interface VoiceEvent {
    /** 载入候选音色表；允许空表，空表匹配时落 Empty。 */
    data class LoadCandidates(
        val candidates: List<VoiceCandidate>,
    ) : VoiceEvent

    /** 按语种与性别偏好匹配一次；nowMs 由壳层传入，本包不读系统钟。 */
    data class Match(
        val language: String,
        val gender: String,
        val nowMs: Long,
    ) : VoiceEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : VoiceEvent
}

/** 命中标记：PLAIN 精确命中；FALLBACK 缺档回退；EMPTY 无候选；INVALID 非法偏好。 */
enum class VoiceMark {
    PLAIN,
    FALLBACK,
    EMPTY,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过缺档回退；[Empty] 无候选；[Failed] 参数非法。
 */
sealed interface VoiceStage {

    data object Ready : VoiceStage

    data object Degraded : VoiceStage

    data object Empty : VoiceStage

    data object Failed : VoiceStage
}

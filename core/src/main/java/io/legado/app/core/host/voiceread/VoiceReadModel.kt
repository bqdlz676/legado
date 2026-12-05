package io.legado.app.core.host.voiceread

/**
 * TTS 朗读状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 */

/** 朗读五相位：空闲 / 朗读中 / 已暂停 / 缓冲中 / 失败。 */
enum class SpeakPhase {
    IDLE,
    SPEAKING,
    PAUSED,
    BUFFERING,
    FAILED,
}

/**
 * 语音配置（不可变）。
 *
 * @property speechRate 语速，合法区间 [0.5, 2.0]，越界由 Host 钳制。
 * @property pitch 音调，合法区间 [0.5, 2.0]，越界由 Host 钳制。
 * @property voiceId 发音人标识；空串表示沿用默认发音人。
 */
data class VoiceProfile(
    val speechRate: Float,
    val pitch: Float,
    val voiceId: String,
)

/**
 * 朗读快照（不可变，外部只读）。
 *
 * @property profile 当前语音配置。
 * @property phase 当前朗读相位。
 * @property sentenceIndex 当前句序（0 起）。
 * @property sentenceCount 全章句数；0 表示尚未载入章节。
 * @property pendingMs 缓冲等待累计最长毫秒；非缓冲相位下恒为 0。
 */
data class VoiceState(
    val profile: VoiceProfile,
    val phase: SpeakPhase,
    val sentenceIndex: Int,
    val sentenceCount: Int,
    val pendingMs: Long,
)

/** 事件封闭集合：朗读壳层发动作，迁移规则收口在 [VoiceReadHost]。 */
sealed interface VoiceEvent {
    /** 下发语音配置；语速 / 音调越界钳到合法区间并计 clamped。 */
    data class SetProfile(val p: VoiceProfile) : VoiceEvent

    /** 起播指定句序；越界回落 0 并计 invalid。 */
    data class Play(val index: Int) : VoiceEvent

    /** 暂停朗读。 */
    data object Pause : VoiceEvent

    /** 恢复朗读；从缓冲相位恢复时清零等待并计 buffered。 */
    data object Resume : VoiceEvent

    /** 单句播完上报；暂停相位下被丢弃并计 rejected。 */
    data object SentenceDone : VoiceEvent

    /** 进入缓冲；只保留最长等待毫秒。 */
    data class Buffer(val ms: Long) : VoiceEvent

    /** 朗读失败，携带原因。 */
    data class Fail(val reason: String) : VoiceEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : VoiceEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class VoiceMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    INVALID,
    FINISHED,
    BUFFERED,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有钳制或非法入参；
 * - [Empty] 尚未载入章节；
 * - [Failed] 朗读失败落定。
 */
enum class VoiceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

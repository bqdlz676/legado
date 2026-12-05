package io.legado.app.core.host.volumetristate

/**
 * 喇叭三态开关状态机模型（沙盘页 / 阅读页共用）。纯 JVM 纯数据，不持有任何 UI /
 * 平台类型；本包独立声明自己的标记与状态枚举，不引用包 A / 包 B。
 */

/** 三态：FULL 全响 / SFX_ONLY 仅音效 / MUTED 全静。 */
enum class VolumeMode { FULL, SFX_ONLY, MUTED }

/**
 * 音量状态快照。
 *
 * @property mode 当前三态。
 * @property bgmGain 配乐增益，恒 ≤ [sfxGain]。
 * @property sfxGain 音效增益。
 * @property userMusicActive 用户音乐是否在响（事实态，切模式不改写它）。
 */
data class VolumeState(
    val mode: VolumeMode,
    val bgmGain: Float,
    val sfxGain: Float,
    val userMusicActive: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [VolumeTriStateHost]。 */
sealed interface VolumeEvent {
    /** 顺时针循环三态：FULL → SFX_ONLY → MUTED → FULL。 */
    data object Toggle : VolumeEvent

    /** 直接指定三态。 */
    data class SetMode(val mode: VolumeMode) : VolumeEvent

    /** 用户音乐起 / 停（事实态）。 */
    data class UserMusic(val active: Boolean) : VolumeEvent

    /** 交战爆音瞬间压低 BGM，untilMs 由调用方传参，Host 不取系统时钟。 */
    data class SuppressBgm(val untilMs: Long) : VolumeEvent

    /** 解除 BGM 压制；仅在模式允许且无用户音乐时恢复。 */
    data object Restore : VolumeEvent
}

/**
 * 本包内收口标记。[PLAIN] 常规；[INVALID] 持久化记录非法 / 缺失已回落；
 * [SUPPRESSED] BGM 被压制；[RESTORED] BGM 已解除压制；[FALLBACK] 回落默认态。
 */
enum class VolumeMark { PLAIN, INVALID, SUPPRESSED, RESTORED, FALLBACK }

/**
 * 宿主三态：Ready / Degraded（持久化记录缺失或非法，已回落）/ Failed（无法解释的
 * 坏状态）。音量恒有默认值，因此没有 Empty 态——理由见交付报告 §5。
 */
enum class VolumeStage {
    Ready,
    Degraded,
    Failed,
}

package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetRegistry
import io.legado.app.audio.SfxMode

/**
 * 单次音效触发的决策结果（纯 JVM，不持平台类型）。
 *
 * 决策链顺序固定：三态闸门 → 资产登记 → 静音项 → 铃声态降级 → 音量零档 → 放行。
 * 每个跳过原因单列一枚，供设置面 / 排障逐条观测，不合并成一个笼统的“不播”。
 */
enum class SfxPlaybackDecision {

    /** 放行：可触达播放层发声。 */
    PLAY,

    /** 三态为全静（MUTED），闸门提前返回，不触达底层池。 */
    SKIPPED_MUTED,

    /** 资产键未在注册表登记，未知键静默 no-op。 */
    SKIPPED_UNKNOWN_ASSET,

    /** 登记条目为明确无声项（气泡消失 / 放大镜消失），安全 no-op。 */
    SKIPPED_SILENT_ASSET,

    /** 系统铃声态为静音，兜底降级不发声。 */
    SKIPPED_RINGER_SILENT,

    /** 系统铃声态为振动，兜底降级不发声（口径待规格确认）。 */
    SKIPPED_RINGER_VIBRATE,

    /** 铃声态读取失败 / 未知码值，保守降级不发声。 */
    SKIPPED_RINGER_UNKNOWN,

    /** 音量档位为零档，无声。 */
    SKIPPED_VOLUME_ZERO,

    /** 未接入播放宿主：非设备环境（纯 JVM 单测 / 未绑桩），整体静默不发声。 */
    SKIPPED_NO_HOST,
    ;

    /** 是否放行播放；仅 [PLAY] 为 true。 */
    val isPlayable: Boolean
        get() = this == PLAY
}

/**
 * 音效播放决策策略（纯 JVM 核心，可离线单测）。
 *
 * 输入全部为基线既有类型：三态 [SfxMode]、铃声态 [SfxRingerMode]、资产键位字符串、
 * 音量档位整数。策略只读不写，不触达偏好 / 音频硬件，副作用由门面层收口。
 *
 * 降级边界：系统静音 / 振动行为属路线-D27 第七节 F-73 第 5 条推导兜底，正式口径待规格；
 * 音量流选型（F-73 第 4 条）未定时，本层不读系统音量流。
 */
object SfxPlaybackPolicy {

    /**
     * 按三态 / 铃声态 / 资产 / 音量评估一次触发决策。
     *
     * @param mode 当前三态，取自基线 [SfxMode]。
     * @param ringer 当前系统铃声态，取自 [SfxRingerMode]。
     * @param assetKey 待触发资产键位，须在 [SfxAssetRegistry] 登记。
     * @param volumeLevel 音量档位 0–100，越界由 [SfxVolume] 钳制后参与判定。
     */
    fun evaluate(
        mode: SfxMode,
        ringer: SfxRingerMode,
        assetKey: String,
        volumeLevel: Int,
    ): SfxPlaybackDecision {
        if (mode == SfxMode.MUTED) return SfxPlaybackDecision.SKIPPED_MUTED

        val entry = SfxAssetRegistry.entryFor(assetKey)
            ?: return SfxPlaybackDecision.SKIPPED_UNKNOWN_ASSET
        if (entry.silent) return SfxPlaybackDecision.SKIPPED_SILENT_ASSET

        when (ringer) {
            SfxRingerMode.SILENT -> return SfxPlaybackDecision.SKIPPED_RINGER_SILENT
            SfxRingerMode.VIBRATE -> return SfxPlaybackDecision.SKIPPED_RINGER_VIBRATE
            SfxRingerMode.UNKNOWN -> return SfxPlaybackDecision.SKIPPED_RINGER_UNKNOWN
            SfxRingerMode.NORMAL -> Unit
        }

        if (!SfxVolume.isAudible(volumeLevel)) return SfxPlaybackDecision.SKIPPED_VOLUME_ZERO

        return SfxPlaybackDecision.PLAY
    }

    /**
     * 决策是否放行；与 [SfxPlaybackDecision.isPlayable] 同源，供门面层短路判断。
     */
    fun shouldPlay(decision: SfxPlaybackDecision): Boolean = decision.isPlayable
}

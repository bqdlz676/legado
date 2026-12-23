package io.legado.app.audio.hear

/**
 * 听力保护（AUDIO-HEAR-01，纯 JVM 裁决内核）。
 *
 * 〔规格口径〕最高音量锁定或外放前确认「取下耳机、降低音量」；不擅自最大音量外放；
 * 首次外放弹确认；拒绝后不强制最大音量；确认组件失败不自动外放。
 *
 * 〔裁决口径〕耳机播放直接放行；外放需已确认，首次外放未确认则拒绝并提示确认；
 * 确认组件不健康（弹框 / 权限链路失败）一律不外放；外放音量钳在安全上限内。
 */
enum class SpeakerRoute { HEADPHONE, SPEAKER }

/** 听力保护裁决结果。 */
data class HearingDecision(
    val allowed: Boolean,
    val cappedVolume: Int,
    val reason: String,
)

object HearingProtection {

    /** 外放安全音量上限（0–100 刻度）。 */
    const val MAX_SAFE_VOLUME: Int = 80

    /** 音量刻度上界。 */
    const val VOLUME_MAX: Int = 100

    /**
     * 裁决一次外放 / 耳机播放是否允许。
     *
     * @param route 发声路径。
     * @param volume 请求音量（0–100）。
     * @param alreadyConfirmed 外放确认是否已通过（本次会话 / 历史）。
     * @param firstConfirmed 本次首次外放确认弹窗是否被用户确认；false 表示拒绝或未确认。
     * @param gateHealthy 确认组件链路是否健康（弹窗可弹、权限可用）；false 不外放。
     */
    fun decide(
        route: SpeakerRoute,
        volume: Int,
        alreadyConfirmed: Boolean,
        firstConfirmed: Boolean,
        gateHealthy: Boolean,
    ): HearingDecision {
        val requested = volume.coerceIn(0, VOLUME_MAX)

        if (route == SpeakerRoute.HEADPHONE) {
            return HearingDecision(
                allowed = true,
                cappedVolume = requested,
                reason = "耳机播放",
            )
        }

        if (!gateHealthy) {
            return HearingDecision(
                allowed = false,
                cappedVolume = MAX_SAFE_VOLUME,
                reason = "确认组件不可用，不自动外放",
            )
        }

        if (!alreadyConfirmed && !firstConfirmed) {
            return HearingDecision(
                allowed = false,
                cappedVolume = MAX_SAFE_VOLUME,
                reason = "首次外放需确认：请取下耳机并降低音量",
            )
        }

        val capped = requested.coerceAtMost(MAX_SAFE_VOLUME)
        return HearingDecision(
            allowed = true,
            cappedVolume = capped,
            reason = "外放已确认，音量已锁定在安全上限内",
        )
    }
}

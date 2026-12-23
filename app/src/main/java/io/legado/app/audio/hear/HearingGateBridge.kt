package io.legado.app.audio.hear

/**
 * 听力保护音量弹窗裁决桥（AUDIO-HEAR-01 接入音量链路的状态持有者）。
 *
 * 〔职责〕在 [HearingProtection] 纯裁决内核之上持有会话态：本次会话是否已通过外放确认、
 * 确认组件链路是否健康；音量弹窗 / 外放动作出口统一经 [decide] 裁决，不各自判断耳机与
 * 音量上限。耳机路径直接放行；外放未确认、组件不健康或超安全上限一律按内核口径收口。
 *
 * 〔边界〕本桥不读系统音频路由（耳机插拔由调用面探测后传入 [SpeakerRoute]），不弹框、
 * 不写偏好；确认结果只在会话内有效，[reset] 后重新走首次外放确认。
 */
class HearingGateBridge(
    /** 本次会话是否已通过外放确认；true 表示不再要求首次确认。 */
    private var alreadyConfirmed: Boolean = false,
) {

    /** 确认组件链路是否健康（弹窗可弹、权限可用）；false 时一律不自动外放。 */
    var gateHealthy: Boolean = true
        private set

    /**
     * 裁决一次发声是否允许。
     *
     * @param route 发声路径：耳机 / 外放。
     * @param volume 请求音量（0–100 刻度）。
     * @param firstConfirmed 本次首次外放确认弹窗是否被用户确认；拒绝或未确认传 false。
     */
    fun decide(
        route: SpeakerRoute,
        volume: Int,
        firstConfirmed: Boolean,
    ): HearingDecision {
        val decision = HearingProtection.decide(
            route = route,
            volume = volume,
            alreadyConfirmed = alreadyConfirmed,
            firstConfirmed = firstConfirmed,
            gateHealthy = gateHealthy,
        )
        // 外放放行后记录本次会话已确认，后续外放不再重复弹首次确认。
        if (decision.allowed && route == SpeakerRoute.SPEAKER) {
            alreadyConfirmed = true
        }
        return decision
    }

    /** 标记确认组件不健康（弹窗 / 权限链路失败）；此后不外放，直到 [reset]。 */
    fun markGateUnhealthy() {
        gateHealthy = false
    }

    /** 复位会话态：清除已确认标记与组件健康标记，下次外放重新走首次确认。 */
    fun reset() {
        alreadyConfirmed = false
        gateHealthy = true
    }
}

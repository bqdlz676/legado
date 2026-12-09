package io.legado.app.core.privacyveil.reveal

/**
 * 临时揭示会话裁决结果（sealed）。正常态给出新会话快照；各边界态均带非空 [reason]，
 * 上层可直接落提示，不允许出现无因可溯的空白态。
 *
 * 为什么裁决口径放 core：开启 / 续期 / 到期 / 关闭是给定快照与时刻后的纯规则判定，
 * 不碰视图、不读系统钟、不持有会话外状态；时间一律由入参 nowMs 传入，本层不解释时钟来源。
 */
sealed class RevealVerdict {

    /** 裁决通过：[session] 为开启 / 续期 / 关闭后的新快照。 */
    data class Revealed(
        val session: RevealSession,
        val reason: String,
    ) : RevealVerdict()

    /** 会话已被主动关闭：关闭后再续期 / 再揭示被拒，[reason] 对照关闭状态。 */
    data class Closed(val reason: String) : RevealVerdict()

    /** 授予时长非法：0、负值或超出单次上限，[reason] 带具体取值与上限。 */
    data class DurationInvalid(val reason: String) : RevealVerdict()

    /** 会话已到期：到期后再次揭示 / 续期被拒，[reason] 对照截止时刻与当前时刻。 */
    data class Expired(val reason: String) : RevealVerdict()
}

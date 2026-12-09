package io.legado.app.core.privacyveil.reveal

/**
 * 临时揭示会话无状态裁决内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：会话开 / 续期 / 到期 / 关闭是给定快照与时刻后的确定性判定，同输入两次
 * 调用逐字一致；不读系统钟、不引时钟库、不触 IO、不持随机，时间戳由 nowMs 入参传入。
 *
 * 〔口径冻结〕
 * - 时长合法：单次授予必须 > 0 且不超过 [maxGrantMs]；0、负值、超上限一律判 DurationInvalid。
 * - 续期前置：会话未关闭且未到期；已关闭续期判 Closed，到期后续期判 Expired。
 * - 累计口径：续期时长累加进 totalGrantedMs，renewCount 递增；截止时刻顺延到 nowMs + extraMs。
 * - 到期边界：nowMs >= expiresAtMs 即视为到期（等号算到期），到期后再次揭示被拒。
 * - 主动关闭：关闭后 closed=true，截止时刻对齐到关闭时刻，不再接受续期。
 */
object RevealManager {

    /**
     * 开启新揭示会话：授予 [durationMs] 毫秒窗口，截止时刻为 nowMs + durationMs。
     * 适用条件：时长 > 0 且不超过单次上限 [maxGrantMs]。
     */
    fun open(durationMs: Long, nowMs: Long, maxGrantMs: Long): RevealVerdict {
        if (maxGrantMs <= 0) {
            return RevealVerdict.DurationInvalid("单次时长上限配置非法：maxGrantMs=$maxGrantMs")
        }
        if (durationMs <= 0) {
            return RevealVerdict.DurationInvalid("授予时长必须为正：durationMs=$durationMs")
        }
        if (durationMs > maxGrantMs) {
            return RevealVerdict.DurationInvalid(
                "授予时长 $durationMs 超过单次上限 $maxGrantMs",
            )
        }
        val session = RevealSession(
            openedAtMs = nowMs,
            expiresAtMs = nowMs + durationMs,
            totalGrantedMs = durationMs,
            renewCount = 0,
            closed = false,
        )
        return RevealVerdict.Revealed(session, "会话开启，窗口 ${durationMs}ms")
    }

    /**
     * 续期现有会话：追加 [extraMs] 毫秒，截止时刻顺延，累计时长与续期次数同步累加。
     * 适用条件：当前会话未关闭、未到期；追加时长 > 0 且不超过单次上限 [maxGrantMs]。
     */
    fun renew(
        current: RevealSession,
        extraMs: Long,
        nowMs: Long,
        maxGrantMs: Long,
    ): RevealVerdict {
        if (current.closed) {
            return RevealVerdict.Closed("会话已主动关闭，不能再续期（renewCount=${current.renewCount}）")
        }
        if (nowMs >= current.expiresAtMs) {
            return RevealVerdict.Expired(
                "会话已于 ${current.expiresAtMs} 到期，当前时刻 $nowMs，再次揭示被拒",
            )
        }
        if (maxGrantMs <= 0) {
            return RevealVerdict.DurationInvalid("单次时长上限配置非法：maxGrantMs=$maxGrantMs")
        }
        if (extraMs <= 0) {
            return RevealVerdict.DurationInvalid("追加时长必须为正：extraMs=$extraMs")
        }
        if (extraMs > maxGrantMs) {
            return RevealVerdict.DurationInvalid(
                "追加时长 $extraMs 超过单次上限 $maxGrantMs",
            )
        }
        val session = current.copy(
            expiresAtMs = nowMs + extraMs,
            totalGrantedMs = current.totalGrantedMs + extraMs,
            renewCount = current.renewCount + 1,
        )
        return RevealVerdict.Revealed(session, "会话续期 ${extraMs}ms，累计 ${session.totalGrantedMs}ms")
    }

    /**
     * 主动关闭会话：closed=true，截止时刻对齐到 nowMs；已关闭 / 已到期不重复改写。
     * 适用条件：当前会话处于开启且未到期状态。
     */
    fun close(current: RevealSession, nowMs: Long): RevealVerdict {
        if (current.closed) {
            return RevealVerdict.Closed("会话本就处于关闭态，无需重复关闭")
        }
        if (nowMs >= current.expiresAtMs) {
            return RevealVerdict.Expired(
                "会话已于 ${current.expiresAtMs} 到期，当前时刻 $nowMs，无需再关闭",
            )
        }
        val session = current.copy(closed = true, expiresAtMs = nowMs)
        return RevealVerdict.Revealed(session, "会话已主动关闭")
    }

    /** 到期判定：未关闭且 nowMs < expiresAtMs 视为仍在揭示窗口内（纯查询，不改写快照）。 */
    fun isActive(session: RevealSession, nowMs: Long): Boolean =
        !session.closed && nowMs < session.expiresAtMs

    /**
     * 会话状态裁决：未关闭未到期落 Revealed；已关闭落 Closed；已到期落 Expired。
     * 适用条件：对接上层展示前的一次性状态核对。
     */
    fun status(session: RevealSession, nowMs: Long): RevealVerdict = when {
        session.closed -> RevealVerdict.Closed("会话已主动关闭")
        nowMs >= session.expiresAtMs ->
            RevealVerdict.Expired("会话已于 ${session.expiresAtMs} 到期，当前时刻 $nowMs")
        else -> RevealVerdict.Revealed(session, "会话仍在揭示窗口内")
    }
}

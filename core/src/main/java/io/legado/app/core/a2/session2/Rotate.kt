package io.legado.app.core.a2.session2

/** 凭据：令牌串与到期时刻毫秒。内核不持有时区与刷新通道，只判时刻与轮换结果。 */
data class Credential(
    val token: String,
    val expiresAtMs: Long,
)

/**
 * 轮换回执：当选凭据（失败时保留旧凭据）、是否轮换成功、是否刷新失败、配置是否非法、剩余毫秒。
 * 不可变一帧：成功/失败结论与带出的凭据来自同一次轮换，拆开读会出现失败却挂新凭据的错位。
 */
data class RotateResult(
    val credential: Credential,
    val refreshed: Boolean,
    val refreshFailed: Boolean,
    val invalid: Boolean,
    val remainingMs: Long,
)

/**
 * 凭据轮换：到期前 leadMinutes 分钟内判定该刷新；刷新失败标 refreshFailed 并保留旧凭据。
 *
 * leadMinutes ≤0 判 invalid：提前量为零或负等于不预留刷新窗口，配置不成立；
 * 此支路调用照常计数留痕，不抛异常炸调用方。
 */
class Rotator(leadMinutes: Long) {

    /** 配置闸：提前量必须为正，否则不构成合法轮换器。 */
    val invalid: Boolean = leadMinutes <= 0L

    /** 提前量换算毫秒；外露只读，避免各层各写 60_000 魔数。 */
    private val leadMs: Long = leadMinutes.coerceAtLeast(0L) * 60_000L

    var refreshFailed: Long = 0L
        private set

    var invalidCalls: Long = 0L
        private set

    /** 是否进入提前刷新窗口：剩余寿命不超过提前量即该刷新；invalid 下恒不触发。 */
    fun shouldRefresh(nowMs: Long, credential: Credential): Boolean {
        if (invalid) return false
        return credential.expiresAtMs - nowMs <= leadMs
    }

    /**
     * 执行一次轮换。
     * 未进窗口：原样保留凭据，不触发刷新通道；进窗口后调用 refresh 取新凭据，
     * 返回 null 或抛异常都按失败处理，旧凭据原样带回，不让半新半旧的凭据外泄。
     */
    fun rotate(
        nowMs: Long,
        credential: Credential,
        refresh: () -> Credential?,
    ): RotateResult {
        if (invalid) {
            invalidCalls++
            return RotateResult(credential, refreshed = false, refreshFailed = false, invalid = true, remainingMs = -1L)
        }
        if (!shouldRefresh(nowMs, credential)) {
            return RotateResult(
                credential, refreshed = false, refreshFailed = false,
                invalid = false, remainingMs = credential.expiresAtMs - nowMs,
            )
        }
        val fresh = runCatching { refresh() }.getOrNull()
        return if (fresh != null) {
            RotateResult(fresh, refreshed = true, refreshFailed = false, invalid = false, remainingMs = fresh.expiresAtMs - nowMs)
        } else {
            refreshFailed++
            RotateResult(credential, refreshed = false, refreshFailed = true, invalid = false, remainingMs = credential.expiresAtMs - nowMs)
        }
    }
}

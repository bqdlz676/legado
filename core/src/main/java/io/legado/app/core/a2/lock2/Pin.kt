package io.legado.app.core.a2.lock2

/** 口令两型：纯数字或纯字母；落不进所定型的混合口令按形态非法处理。 */
enum class PinKind { DIGITS, LETTERS }

/**
 * 单次校验回执：是否放行、是否形态非法、是否锁定、剩余冷却时长、失败原因。
 *
 * 为什么压成一帧不可变数据：放行与锁定结论来自同一时刻的失败 streak，
 * 拆开读会出现「判放行、读出已锁定」的错位；回执冻结这次决策的全部结论。
 */
data class PinVerdict(
    val accepted: Boolean,
    val invalid: Boolean,
    val lockedOut: Boolean,
    val cooldownMs: Long,
    val reason: String?,
)

/**
 * 定长口令校验器：按型与定长校验形态，连续失败达阈值即锁定并给冷却时长。
 *
 * 形态非法（长度不符或字符型不符）判 invalid：不进入失败 streak，但照常计入校验次数，
 * 便于上层区分是「记不住口令」还是「敲错了键盘」。
 */
class Pin(
    val kind: PinKind,
    val length: Int,
    private val expected: String,
    private val maxFailures: Int,
    private val cooldownMs: Long,
    windowMs: Long,
) {

    /** 配置闸：长度非正、阈值非正、冷却为负、期望口令本身不合法，任一不成立即 invalid。 */
    val invalid: Boolean = length <= 0 || maxFailures <= 0 || cooldownMs < 0L ||
        expected.length != length || !matchesShape(expected)

    private val bookkeeper = AttemptBookkeeper(windowMs)

    /** 锁定截止时刻毫秒；-1 表示当前未锁定。 */
    var lockedOutUntil: Long = -1L
        private set

    private var verifications = 0L
    private var lockedOutHits = 0L
    private var invalidHits = 0L

    /**
     * 校验候选口令。
     * 先看锁定冷却是否仍在期内；期内直接拒并回剩余冷却，不再比对口令。
     * 冷却已过则清段解锁，给一次重新开始的机会。
     */
    fun verify(candidate: String, nowMs: Long): PinVerdict {
        verifications++
        if (invalid) {
            invalidHits++
            return PinVerdict(
                accepted = false, invalid = true, lockedOut = false,
                cooldownMs = -1L, reason = "invalid-config",
            )
        }
        if (nowMs < lockedOutUntil) {
            lockedOutHits++
            return PinVerdict(
                accepted = false, invalid = false, lockedOut = true,
                cooldownMs = lockedOutUntil - nowMs, reason = "locked-out",
            )
        }
        if (lockedOutUntil >= 0L) {
            bookkeeper.resetStreak()
            lockedOutUntil = -1L
        }
        if (candidate.length != length || !matchesShape(candidate)) {
            invalidHits++
            return PinVerdict(
                accepted = false, invalid = true, lockedOut = false,
                cooldownMs = 0L, reason = "shape",
            )
        }
        return if (candidate == expected) {
            bookkeeper.recordSuccess(nowMs)
            PinVerdict(accepted = true, invalid = false, lockedOut = false, cooldownMs = 0L, reason = null)
        } else {
            bookkeeper.recordFailure(nowMs)
            val active = bookkeeper.activeFailures(nowMs)
            if (active >= maxFailures) {
                lockedOutUntil = nowMs + cooldownMs
                lockedOutHits++
                PinVerdict(
                    accepted = false, invalid = false, lockedOut = true,
                    cooldownMs = cooldownMs, reason = "threshold",
                )
            } else {
                PinVerdict(
                    accepted = false, invalid = false, lockedOut = false,
                    cooldownMs = 0L, reason = "mismatch",
                )
            }
        }
    }

    /** 取当前计数只读快照；过期账取自记账器，锁定与非法账记在校验器自己账上。 */
    fun snapshot(): LockStats = LockStats(
        verifications = verifications,
        lockedOut = lockedOutHits,
        expired = bookkeeper.expired,
        invalid = invalidHits,
        failures = bookkeeper.totalFailures,
    )

    /** 字符型判定：数字型只收 0-9，字母型只收字母；空白与符号落不进任一型。 */
    private fun matchesShape(candidate: String): Boolean = when (kind) {
        PinKind.DIGITS -> candidate.all { it.isDigit() }
        PinKind.LETTERS -> candidate.all { it.isLetter() }
    }
}

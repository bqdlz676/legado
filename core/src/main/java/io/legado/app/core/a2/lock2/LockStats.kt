package io.legado.app.core.a2.lock2

/**
 * 口令校验计数只读快照：校验次数、lockedOut/expired/invalid 计数、失败总账。
 *
 * 为什么用不可变快照：计数在记账器与校验器内持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照冻结一帧，平均失败次数基于同一帧数字对账。
 */
data class LockStats(
    val verifications: Long,
    val lockedOut: Long,
    val expired: Long,
    val invalid: Long,
    val failures: Long,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段；新建校验器先以此为底。 */
        val Empty: LockStats = LockStats(0, 0, 0, 0, 0)
    }

    /**
     * 平均每次校验的失败次数。
     * 分母取全部校验：上层要看的是「整体尝试里失败占多重」，空样本返 0.0 不除零；
     * 形态非法不计入失败 streak，故失败账与非法账分列，不互相顶替。
     */
    val avgFailures: Double
        get() = if (verifications == 0L) 0.0 else failures.toDouble() / verifications

    /** 形态非法占比：长度/字符型不符的校验在全部校验中的比重，供巡检键盘误触。 */
    val invalidRatio: Double
        get() = if (verifications == 0L) 0.0 else invalid.toDouble() / verifications
}

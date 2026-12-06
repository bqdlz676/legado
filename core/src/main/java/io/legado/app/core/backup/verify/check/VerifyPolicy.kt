package io.legado.app.core.backup.verify.check

/**
 * 校验策略：遇到首个失败是否继续、失败上限。
 *
 * 为什么策略与结果分离：批多大、要不要早停是编排选择，条目裁决规则在 check 数据层；
 * 策略对象不可变，接线层按场景选一套（完整复核 / 快速排雷），校验执行器只读本对象。
 *
 * @param stopOnFirstFailure 为 true 时遇首个失败即停，不再继续后续条目。
 * @param maxFailures 失败条数上限；达到即停。必须 ≥ 1。
 */
data class VerifyPolicy(
    val stopOnFirstFailure: Boolean,
    val maxFailures: Int,
) {

    init {
        // 上限必须 ≥1：传 0 或负数会让 shouldStop 恒真、withinLimit 恒假，等于「一条都不许失败」，
        // 与调用方意图（不限 / 到 N 停）背离。脏值一律抬到 1，先钳后算不抛异常。
        require(maxFailures >= 1) { "maxFailures 必须 ≥ 1，实际 $maxFailures" }
    }

    /** 当前失败条数下是否应当停止后续校验。 */
    fun shouldStop(failedCount: Int): Boolean {
        if (failedCount >= maxFailures) return true
        return stopOnFirstFailure && failedCount >= 1
    }

    /** 失败条数是否仍在上限内（还允许继续登记失败）。 */
    fun withinLimit(failedCount: Int): Boolean = failedCount < maxFailures

    companion object {
        /** 完整复核：遇失败继续，不设失败上限。 */
        val CONTINUE_NO_LIMIT: VerifyPolicy =
            VerifyPolicy(stopOnFirstFailure = false, maxFailures = Int.MAX_VALUE)

        /** 快速排雷：首个失败即停。 */
        val STOP_ON_FIRST: VerifyPolicy =
            VerifyPolicy(stopOnFirstFailure = true, maxFailures = 1)
    }
}

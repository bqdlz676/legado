package io.legado.app.core.backup.verify.check

/**
 * 校验策略：遇到首个失败是否继续、失败上限。
 *
 * 为什么策略与结果分离：批多大、要不要早停是编排选择，条目裁决规则在 check 数据层；
 * 策略对象不可变，接线层按场景选一套（完整复核 / 快速排雷），校验执行器只读本对象。
 *
 * 〔上限口径〕上限必须 ≥ 1：0 或负数会让 shouldStop 恒真、withinLimit 恒假，等于「一条都不许失败」，
 * 与调用方意图（不限 / 到 N 停）背离。脏值不走抛异常，统一抬到 1 —— core 层口径是脏数据先钳后算。
 *
 * @property stopOnFirstFailure 为 true 时遇首个失败即停，不再继续后续条目。
 * @property rawMaxFailures 调用方原样传入的上限；对外一律用 [maxFailures] 读钳后值，别直接读它。
 */
data class VerifyPolicy private constructor(
    val stopOnFirstFailure: Boolean,
    private val rawMaxFailures: Int,
) {

    /** 失败条数上限（钳后）；达到即停，恒 ≥ 1。 */
    val maxFailures: Int get() = rawMaxFailures.coerceAtLeast(1)

    /** 当前失败条数下是否应当停止后续校验。 */
    fun shouldStop(failedCount: Int): Boolean {
        if (failedCount >= maxFailures) return true
        return stopOnFirstFailure && failedCount >= 1
    }

    /** 失败条数是否仍在上限内（还允许继续登记失败）。 */
    fun withinLimit(failedCount: Int): Boolean = failedCount < maxFailures

    companion object {
        /** 公开构造入口：显式同名工厂，等价于 `VerifyPolicy(stopOnFirstFailure, maxFailures)`。 */
        operator fun invoke(stopOnFirstFailure: Boolean, maxFailures: Int): VerifyPolicy =
            VerifyPolicy(stopOnFirstFailure, maxFailures)

        /** 完整复核：遇失败继续，不设失败上限。 */
        val CONTINUE_NO_LIMIT: VerifyPolicy =
            VerifyPolicy(stopOnFirstFailure = false, maxFailures = Int.MAX_VALUE)

        /** 快速排雷：首个失败即停。 */
        val STOP_ON_FIRST: VerifyPolicy =
            VerifyPolicy(stopOnFirstFailure = true, maxFailures = 1)
    }
}

package io.legado.app.core.lock.gesture.throttle

/**
 * 连续失败计数器（W625 · 纯 JVM，不持时钟）。
 *
 * 〔职责边界〕只维护「连续失败次数」这一整数：失败 +1、成功清零；负值与极大值钳制
 * 在合法区间，不抛异常。计数何时累加由调用方按注入的 nowMs 判定，本件不读钟。
 */
data class FailureCounter(

    /** 连续失败次数；0..[MAX_FAILURES]。 */
    val count: Int = 0,
) {
    companion object {

        /** 计数上界：防止极端输入把失败档位推到不可计算的大数。 */
        const val MAX_FAILURES: Int = 99

        /** 计数下界：次数不可能为负，负输入钳到 0。 */
        const val MIN_FAILURES: Int = 0

        /** 钳制工厂：外部快照可能带越界值，收口一处归一。 */
        fun of(raw: Int): FailureCounter =
            FailureCounter(raw.coerceIn(MIN_FAILURES, MAX_FAILURES))
    }

    /** 记一次失败：次数 +1 并钳到上界；成功路径不走本方法。 */
    fun recordFailure(): FailureCounter = of(count + 1)

    /** 记一次成功：连续失败清零；成功即打断连败链，不保留历史残数。 */
    fun recordSuccess(): FailureCounter = FailureCounter(MIN_FAILURES)
}

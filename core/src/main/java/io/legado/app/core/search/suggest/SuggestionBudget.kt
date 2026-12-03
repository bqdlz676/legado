package io.legado.app.core.search.suggest

/**
 * 单 provider 预算裁决：超时阈值与调用次数配额，纯逻辑，不碰线程时钟。
 *
 * 为什么不读时钟：合并层是纯 JVM 内核，elapsedMs 由调用方在域外实测后传入；本件只按
 * 传入值与配额做放行 / 跳过判定，换无时钟的测试环境也能逐条断言裁决结果，不依赖
 * System.currentTimeMillis 之类的墙钟。
 */
object SuggestionBudget {

    /** 默认单 provider 耗时阈值（毫秒）。兜底：一屏建议要求即时反馈，200ms 以上视为拖累整屏。 */
    const val DEFAULT_MAX_ELAPSED_MS: Long = 200L

    /** 默认单 provider 调用次数配额。单次合并只应调一次，配额留余量供上层重复编排复用。 */
    const val DEFAULT_MAX_CALLS: Int = 1

    /**
     * 按传入实测值裁决。
     *
     * @param maxElapsedMs 单 provider 耗时阈值（毫秒）
     * @param maxCalls 单 provider 调用次数配额
     * @param elapsedMs 调用方实测的本次耗时（毫秒）；未实测传 0
     * @param callsUsed 该 provider 已被调用次数
     * @return [Verdict.Allow] 放行；[Verdict.Rejected] 跳过并带原因与明细
     */
    fun evaluate(
        maxElapsedMs: Long,
        maxCalls: Int,
        elapsedMs: Long,
        callsUsed: Int,
    ): Verdict {
        if (elapsedMs >= maxElapsedMs) {
            return Verdict.Rejected(
                reason = RejectReason.TIMEOUT,
                detail = "耗时 $elapsedMs ms 达阈值 $maxElapsedMs ms",
            )
        }
        if (callsUsed >= maxCalls) {
            return Verdict.Rejected(
                reason = RejectReason.QUOTA_EXHAUSTED,
                detail = "已调用 $callsUsed 次达配额 $maxCalls",
            )
        }
        return Verdict.Allow
    }

    /** 预算裁决封闭态：放行 / 被拒跳过。 */
    sealed interface Verdict {

        /** 放行：该 provider 可参与本次合并。 */
        object Allow : Verdict

        /** 被拒：跳过该 provider，原因与明细供留痕。 */
        data class Rejected(
            val reason: RejectReason,
            val detail: String,
        ) : Verdict
    }

    /** 跳过原因封闭枚举；新增原因须同步裁决分支与留痕口径。 */
    enum class RejectReason {
        /** 实测耗时达到 / 超过超时阈值。 */
        TIMEOUT,

        /** 调用次数达到 / 超过配额。 */
        QUOTA_EXHAUSTED,
    }
}

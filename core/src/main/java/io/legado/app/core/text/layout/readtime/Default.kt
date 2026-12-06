package io.legado.app.core.text.layout.readtime

/**
 * 默认速度回执：无实测样本时落到的保守速度口径。
 *
 * @property speed 落地字/分；配置非法回落 [Default.FALLBACK_RATE]。
 * @property invalid 注入的默认值存在但非法（≤0 或非有限）。
 * @property assumed 非法配置被回落成保守默认，数值是推定而非配置原值。
 * @property fallback 本次走的是兜底默认值，而不是有效注入的配置速度。
 */
data class DefaultResult(
    val speed: Double,
    val invalid: Boolean,
    val assumed: Boolean,
    val fallback: Boolean,
)

/**
 * 无样本时的保守默认速度。
 *
 * 为什么宁可估慢：刚打开书还没有速度样本，按保守字/分估，估出来偏长也比显示
 * 「0 分钟」骗人强；真有实测样本后由 [Speed] 覆盖本口径。
 */
object Default {

    /** 兜底字/分；配置非法或未注入时回落到此值。 */
    const val FALLBACK_RATE: Double = 400.0

    /**
     * 解析注入的默认速度。
     *
     * @param configured 注入字/分；null 表示未注入，直接走兜底。
     * @return 回执；非法配置回落 400 并留 invalid/assumed 痕。
     */
    fun resolve(configured: Double? = null): DefaultResult {
        if (configured == null) {
            return DefaultResult(
                speed = FALLBACK_RATE,
                invalid = false,
                assumed = false,
                fallback = true,
            )
        }
        if (configured <= 0.0 || !configured.isFinite()) {
            return DefaultResult(
                speed = FALLBACK_RATE,
                invalid = true,
                assumed = true,
                fallback = true,
            )
        }
        return DefaultResult(
            speed = configured,
            invalid = false,
            assumed = false,
            fallback = false,
        )
    }
}

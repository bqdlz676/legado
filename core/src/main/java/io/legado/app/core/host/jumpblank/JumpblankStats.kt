package io.legado.app.core.host.jumpblank

/**
 * 跳转空态只读累计统计：展示次数、自定义建议次数、回退内置次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与文案与建议规则；两个口径分开，
 * 避免「为了统计好看」反过来改空态判定。
 *
 * @property shown 空态展示次数。
 * @property custom 走自定义建议的次数。
 * @property fallback 自定义失效、回退内置建议的次数。
 * @property invalid 上下文被判定非法的次数。
 */
data class JumpblankStats(
    val shown: Long,
    val custom: Long,
    val fallback: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：四项计数全部归零。 */
        val Empty: JumpblankStats = JumpblankStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "shown" to shown,
        "custom" to custom,
        "fallback" to fallback,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class JumpblankStatsRecorder {

    private var shown = 0L
    private var custom = 0L
    private var fallback = 0L
    private var invalid = 0L

    /** 登记一次空态展示。 */
    fun recordShown() {
        shown++
    }

    /** 登记一次自定义建议。 */
    fun recordCustom() {
        custom++
    }

    /** 登记一次回退内置。 */
    fun recordFallback() {
        fallback++
    }

    /** 登记一次非法上下文。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): JumpblankStats = JumpblankStats(
        shown,
        custom,
        fallback,
        invalid,
    )
}

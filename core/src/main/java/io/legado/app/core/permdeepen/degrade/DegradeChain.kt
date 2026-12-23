package io.legado.app.core.permdeepen.degrade

/**
 * 一条降级链：主能力标识 + 预置退路顺序。不可变规格，运行时不就地改写顺序。
 *
 * 为什么顺序作为构造入参而不是枚举内置：不同主能力的退让幅度排序不同，
 * 规格显式列顺序，探测 / 裁决两侧都按这份顺序走，便于测试回源对照。
 */
data class DegradeChain(
    /** 主能力标识：哪项功能在找退路，留痕回源用。 */
    val primary: String,
    /** 预置退路顺序：靠前的先尝试；空序列表示无任何退路，直接落兜底说明。 */
    val routes: List<DegradeRoute>,
) {

    companion object {

        /**
         * 默认降级链：四条退路按退让幅度从小到大排序——先只读、再缓存、再手动补全、
         * 最后关功能。未显式给规格时的基线，调用方可另构链条覆盖。
         */
        val Default: DegradeChain = DegradeChain(
            primary = "default",
            routes = listOf(
                DegradeRoute.READ_ONLY,
                DegradeRoute.USE_CACHE,
                DegradeRoute.MANUAL_INPUT,
                DegradeRoute.DISABLE_FEATURE,
            ),
        )
    }
}

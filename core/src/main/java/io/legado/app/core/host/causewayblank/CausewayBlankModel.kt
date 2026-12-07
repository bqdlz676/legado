package io.legado.app.core.host.causewayblank

/**
 * 空态兜底结果：六种边界输入各自返回确定对象，字段清洗为有限值。
 *
 * 设计约束：不许返回 null、不许抛异常；调用方拿到对象后可以直接读字段，
 * 异常情形靠 code / category / 标志位识别，而不是靠类型分支或判空。
 */
data class CausewayBlankResult(
    val code: Int,
    val message: String,
    /** 清洗后的跨径（米）：NaN 与无穷回退 0.0，极巨钳到上限。 */
    val spanM: Double,
    /** 清洗后的拱矢（米）：非有限回退 0.0。 */
    val riseM: Double,
    /** 清洗后的桥宽（米）：负值钳到 0.0。 */
    val widthM: Double,
    val hadNaN: Boolean,
    val hadNegativeWidth: Boolean,
    val hadZeroRise: Boolean,
    val hadHuge: Boolean,
    val hadTiny: Boolean,
    /** 情形标签：empty_span / zero_rise / neg_width / all_nan / huge / tiny / normal。 */
    val category: String
) {
    /** 是否为兜底情形；正常记录供统计层单独归组。 */
    fun isFallback(): Boolean = category != Companion.NORMAL

    companion object {
        /** 正常输入，无兜底情形。 */
        const val BLANK_OK = 7

        /** 空跨径：跨径为 NaN（其余字段未必异常）。 */
        const val BLANK_EMPTY_SPAN = 1

        /** 零拱矢：拱矢为 0.0，按坦化兜底处理。 */
        const val BLANK_ZERO_RISE = 2

        /** 负宽：桥宽小于 0，钳零并标记。 */
        const val BLANK_NEG_WIDTH = 3

        /** 全 NaN：三个字段均为 NaN。 */
        const val BLANK_ALL_NAN = 4

        /** 极巨：跨径达到接近双精度上限的量级。 */
        const val BLANK_HUGE = 5

        /** 极微：跨径处于接近零的正量级。 */
        const val BLANK_TINY = 6

        /** 正常情形标签常量，避免统计层散落字面量。 */
        const val NORMAL = "normal"

        /** 极巨钳制上限：超过此量级的跨径统一回落到该值，避免下游指数计算溢出。 */
        const val HUGE_CAP = 1e300

        /** 极微下界：小于等于此正值视为极微。 */
        const val TINY_FLOOR = 1e-200

        /** 六种兜底情形标签全集，分布图例遍历此表。 */
        val FALLBACK_CATEGORIES = listOf(
            "empty_span", "zero_rise", "neg_width", "all_nan", "huge", "tiny"
        )
    }
}

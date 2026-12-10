package io.legado.app.core.a2.duration2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 正常区间 / 正常取整 / 正常跨日差。
 * - [ASSUMED] 兜底推定态：区间拼接缺侧时按相邻段推定。
 * - [CLAMPED] 越界钳制态：钟点越界被夹回一日内。
 * - [INVALID] 非法输入态：区间反转、时长为负、档位非正；非法结果不参与交并差。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 半开区间 [start, end)：起点含、终点不含；长度为 end - start。
 *
 * @param start 起点（含），口径由上层定（分钟 / 秒 / 字）
 * @param end 终点（不含）
 * @param mark 三态标记
 */
data class HalfOpenSpan(
    val start: Long,
    val end: Long,
    val mark: Mark2,
) {
    /** 区间长度；反转区间长度记 0。 */
    val length: Long get() = if (end > start) end - start else 0L
}

/** 取整档位：时长四舍五入就近归到的刻度。 */
enum class RoundTier(val minutes: Long) {
    ONE(1),
    FIVE(5),
    FIFTEEN(15),
    THIRTY(30),
    HOUR(60),
}

/**
 * 两钟点间隔回执。
 *
 * @param minutes 间隔分钟数（0..1439）
 * @param crossesMidnight 是否跨过零点（t2 早于 t1 视为跨夜）
 * @param mark 三态标记
 */
data class WallClockGap(
    val minutes: Long,
    val crossesMidnight: Boolean,
    val mark: Mark2,
)

/** 时长就近取整回执。 */
data class RoundResult(
    val rounded: Long,
    val mark: Mark2,
)

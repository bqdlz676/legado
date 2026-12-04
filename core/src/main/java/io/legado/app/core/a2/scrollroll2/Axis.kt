package io.legado.app.core.a2.scrollroll2

/** 卷轴展开四向：上 / 下 / 左 / 右。 */
enum class AxisDirection {
    /** 向上展开。 */
    UP,

    /** 向下展开。 */
    DOWN,

    /** 向左展开。 */
    LEFT,

    /** 向右展开。 */
    RIGHT,
}

/**
 * 轴心定向与卷起比例结果。
 *
 * @param direction 展开方向；非法方向回退上行（UP）兜底
 * @param ratio 卷起比例，钳到 0..1
 * @param clamped 比例曾越界被钳制的留痕
 * @param invalid 方向无法识别
 */
data class AxisResult(
    val direction: AxisDirection,
    val ratio: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 轴心定向解析器：把方向称呼归一到四向，并把卷起比例收进合法区间。
 *
 * 方向识别失败不抛错：卷轴默认向上展开是最常见持卷姿势，回退 UP 保证上层总有一个
 * 可渲染方向；识别失败另留 invalid 痕，供上层提示方向配置有误。
 */
object Axis {

    /**
     * 解析方向称呼 [direction] 与卷起比例 [ratio]。
     *
     * 口径：中英文方向词均可识别；无法识别判 invalid 并回退 UP；
     * 比例 <0 或 >1 标 clamped，分别钳到 0 与 1。
     */
    fun resolve(direction: String?, ratio: Double): AxisResult {
        val dir = when (direction?.trim()?.lowercase()) {
            "up", "top", "上" -> AxisDirection.UP
            "down", "bottom", "下" -> AxisDirection.DOWN
            "left", "左" -> AxisDirection.LEFT
            "right", "右" -> AxisDirection.RIGHT
            else -> null
        }
        val invalid = dir == null
        val safeDir = dir ?: AxisDirection.UP
        val clamped = ratio < 0.0 || ratio > 1.0
        val safeRatio = ratio.coerceIn(0.0, 1.0)
        return AxisResult(
            direction = safeDir,
            ratio = safeRatio,
            clamped = clamped,
            invalid = invalid,
        )
    }
}

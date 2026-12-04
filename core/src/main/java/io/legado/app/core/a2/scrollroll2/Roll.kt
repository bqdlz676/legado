package io.legado.app.core.a2.scrollroll2

import kotlin.math.max

/**
 * 卷轴卷起结果。
 *
 * @param rolledLength 已卷长度；超总长钳到全长，不允许卷过卷尾
 * @param visibleLength 可见展开长度 = 总长 − 已卷长
 * @param axisRadius 轴半径；≤0 判非法并取最小 1（半径为零卷轴退化成线，撑不起弧面）
 * @param overRolled 卷起长度超过总长的留痕
 * @param invalid 轴半径非正
 */
data class RollResult(
    val rolledLength: Double,
    val visibleLength: Double,
    val axisRadius: Double,
    val overRolled: Boolean,
    val invalid: Boolean,
)

/**
 * 卷轴卷起换算器：已卷长度与轴半径折算可见区域。
 *
 * 卷起长度越过卷尾时不拒收，先钳到全长再留 overRolled 痕——上层按痕提示回卷，
 * 而不是把越界长度原样带进可见区计算。
 */
object Roll {

    /** 半径下限：几何半径不能为零，取 1 为最小可读轴径。 */
    const val MIN_RADIUS: Double = 1.0

    /**
     * 按总长 [totalLength]、已卷长度 [rolledLength]、轴半径 [axisRadius] 折算。
     *
     * 口径：半径 ≤0 判 invalid，半径取 MIN_RADIUS；总长为负按 0 兜底；
     * 已卷长度超总长标 overRolled 并钳到全长，负卷起长度钳到 0。
     */
    fun roll(totalLength: Double, rolledLength: Double, axisRadius: Double): RollResult {
        val invalid = axisRadius <= 0.0
        val radius = if (invalid) MIN_RADIUS else axisRadius
        val safeTotal = max(0.0, totalLength)
        val overRolled = rolledLength > safeTotal
        val safeRolled = rolledLength.coerceIn(0.0, safeTotal)
        val visible = safeTotal - safeRolled
        return RollResult(
            rolledLength = safeRolled,
            visibleLength = visible,
            axisRadius = radius,
            overRolled = overRolled,
            invalid = invalid,
        )
    }
}

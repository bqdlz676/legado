package io.legado.app.core.text.layout.metal

/**
 * 方向性色偏：同一档金属随观察角偏移色相——近正对偏亮黄，掠射大角偏暗褐。
 *
 * 〔口径〕角度 angleDeg ∈ [0,180]：0 为正对，180 为背对掠射；归一化后以 90° 为中轴，
 * 正对侧取正偏移（向亮黄），掠射侧取负偏移（向暗褐）。偏移幅度受材质阶 edgeBoost
 * 微调：边缘加成高的阶色偏走得更开；最终偏移再按可注入的 [defaultMaxShiftDeg] 限角，
 * 超限标 [HueShiftResult.excess]，避免金属偏出彩色像塑料反光。
 * 〔钳制口径〕angleDeg 越 [0,180] 钳制标 [HueShiftResult.clamped]；偏移量越限角标 excess。
 * 本件只出带符号的色相偏移量与方向枚举，不改 ARGB、不绘制。
 */
object HueShift {

    /** 默认最大偏角：单侧色相偏移不得超过这个度数，超了仍按此值封顶。 */
    const val DEFAULT_MAX_SHIFT_DEG: Double = 30.0

    /** 内部基准摆幅：未限角前的单侧最大偏移，限角上限低于它时才会触发 excess。 */
    const val BASE_AMPLITUDE_DEG: Double = 40.0

    /**
     * 计算一次观察角色偏。
     *
     * @param grade 材质阶，edgeBoost 微调摆幅。
     * @param angleDeg 观察角，合法域 [0,180]。
     * @param maxShiftDeg 单侧最大偏角，默认 [DEFAULT_MAX_SHIFT_DEG]。
     */
    fun shift(
        grade: MetalGrade,
        angleDeg: Double,
        maxShiftDeg: Double = DEFAULT_MAX_SHIFT_DEG,
    ): HueShiftResult {
        var clamped = false
        var excess = false

        var ang = angleDeg
        if (ang < 0.0) {
            ang = 0.0
            clamped = true
        } else if (ang > 180.0) {
            ang = 180.0
            clamped = true
        }

        val amplitude = BASE_AMPLITUDE_DEG * (0.5 + 0.5 * grade.edgeBoost)
        val normalized = ang / 180.0
        val raw = (0.5 - normalized) * 2.0 * amplitude

        val limit = if (maxShiftDeg < 0.0) DEFAULT_MAX_SHIFT_DEG else maxShiftDeg
        var out = raw
        if (out > limit) {
            out = limit
            excess = true
        } else if (out < -limit) {
            out = -limit
            excess = true
        }

        val direction = when {
            out > 0.0 -> HueDirection.FRONT_YELLOW
            out < 0.0 -> HueDirection.EDGE_BROWN
            else -> HueDirection.NEUTRAL
        }
        return HueShiftResult(
            shiftDeg = out,
            direction = direction,
            angleDeg = ang,
            clamped = clamped,
            excess = excess,
        )
    }
}

/** 色偏方向：正对侧偏亮黄，掠射侧偏暗褐，零偏移为中性。 */
enum class HueDirection {
    FRONT_YELLOW,
    EDGE_BROWN,
    NEUTRAL,
}

/**
 * 一次色偏计算结果。
 *
 * @property shiftDeg 带符号色相偏移：正为偏黄，负为偏褐，恒在 ±限角内。
 * @property direction 偏移方向枚举。
 * @property angleDeg 钳后的观察角。
 * @property clamped 角度是否越界被钳制。
 * @property excess 偏移是否越过限角被截断。
 */
data class HueShiftResult(
    val shiftDeg: Double,
    val direction: HueDirection,
    val angleDeg: Double,
    val clamped: Boolean,
    val excess: Boolean,
)

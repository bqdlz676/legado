package io.legado.app.ui.map.hud

/**
 * 罗盘纯 JVM 模型（MAP-HUD-01 独立成层）。
 *
 * 〔分层断言〕本件不读 3D 渲染帧数据、不持渲染句柄，只对外部传入的方位角标量做归一化与
 * 八向裁决；关闭 3D 层时罗盘仍可按入参独立显示，也不参与 3D 帧预算。
 *
 * 〔归一化口径〕方位角为任意实数（含负值、大于 360、非数值）：有限值按模 360 折到
 * [0, 360)；NaN / 无穷等非有限值回落 0（正北兜底），不抛异常、不把非法值带上画布。
 *
 * 〔八向裁决〕以正方位为中心、每 45° 一向，扇区边界在 ±22.5°；输出短名（N/NE/E/…）
 * 与中文名（北/东北/…）。量化值供 Compose 层只在量化档位变化时重组，避免每帧分配对象。
 */
object CompassModel {

    /** 八向裁决结果：序号 0 起顺时针，短名 + 中文名成对出现。 */
    data class Direction(
        val index: Int,
        val short: String,
        val zh: String,
    )

    /** 八向步长（度）：每 45° 一向。 */
    const val SECTOR_STEP_DEG: Double = 45.0

    /** 扇区半宽（度）：边界距正方位 22.5°。 */
    private const val HALF_STEP_DEG = 22.5

    /** 八向总数。 */
    private const val DIRECTION_COUNT = 8

    private val SHORT_NAMES: Array<String> = arrayOf(
        "N", "NE", "E", "SE", "S", "SW", "W", "NW",
    )

    private val ZH_NAMES: Array<String> = arrayOf(
        "北", "东北", "东", "东南", "南", "西南", "西", "西北",
    )

    /**
     * 方位角归一化到 [0, 360)。
     *
     * 〔适用条件〕任意实数均可入参；非有限值（NaN / ±Inf）回落 0.0，对应正北兜底。
     */
    fun normalize(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var wrapped = deg % 360.0
        if (wrapped < 0.0) wrapped += 360.0
        return wrapped
    }

    /**
     * 裁决八向扇区。
     *
     * 〔边界〕扇区半宽 22.5°，平局沿顺时针归入下一扇区：22.5° 整归 NE、157.5° 整归 S、
     * 337.5° 整归 N；非有限入参回落正北。
     */
    fun direction(deg: Double): Direction {
        val normalized = normalize(deg)
        val index = (((normalized + HALF_STEP_DEG) / SECTOR_STEP_DEG).toInt()) % DIRECTION_COUNT
        val safeIndex = if (index < 0) index + DIRECTION_COUNT else index
        return Direction(safeIndex, SHORT_NAMES[safeIndex], ZH_NAMES[safeIndex])
    }

    /**
     * 量化到指定刻度步长后再归一化：供 Compose 派生状态，只有量化档位变化才触发重组。
     *
     * 〔适用条件〕[tickStep] 必须为正；非正回落 [SECTOR_STEP_DEG]。非有限入参回落 0.0。
     */
    fun quantized(deg: Double, tickStep: Double): Double {
        if (!deg.isFinite()) return 0.0
        val step = if (tickStep > 0.0) tickStep else SECTOR_STEP_DEG
        val stepped = Math.round(deg / step).toDouble() * step
        return normalize(stepped)
    }
}

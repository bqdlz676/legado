package io.legado.app.core.map3d.camera

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 目标点取景内核（纯函数，无状态）：给定目标点与期望俯仰，反算相机位姿。
 *
 * 几何口径（局部平面，对齐高度场 u/v 轴系）：
 *  - 相机绕目标点站在方位角 [yawDeg]、仰角 [pitchDeg] 上；
 *  - 水平半径 = 距离 × cos(pitch)，相机高度偏移 = 距离 × sin(pitch)；
 *  - 位置 = 目标点 + (sin(yaw)·水平半径, 高度偏移, cos(yaw)·水平半径)。
 *
 * 边界口径：
 *  - 距离过近保底 [minDistance]：实际距离 = max(期望距离, 保底距离)；
 *  - 期望距离 / 保底距离非有限时按另一侧合法值兜底，不产出 NaN 位姿；
 *  - 俯仰钳到 ±89°，避免垂直俯视 / 仰视时水平半径退化除零。
 */
object CamFocus {

    /** 俯仰安全上限（度）：避开 ±90° 的水平半径退化点。 */
    const val PITCH_LIMIT_DEG: Double = 89.0

    /**
     * @param targetX 目标点世界坐标 x
     * @param targetY 目标点世界坐标 y
     * @param targetZ 目标点世界坐标 z
     * @param desiredPitchDeg 期望俯仰（度）
     * @param desiredDistance 期望取景距离
     * @param minDistance 保底距离；期望距离不足时抬到此值
     * @param yawDeg 朝向方位角（度）
     */
    fun frame(
        targetX: Double,
        targetY: Double,
        targetZ: Double,
        desiredPitchDeg: Double,
        desiredDistance: Double,
        minDistance: Double,
        yawDeg: Double,
    ): CamPose {
        val safeMin = if (minDistance.isFinite()) minDistance.coerceAtLeast(0.0) else 0.0
        val dist = when {
            !desiredDistance.isFinite() -> safeMin
            else -> desiredDistance.coerceAtLeast(safeMin)
        }
        val pitch = if (desiredPitchDeg.isFinite()) {
            desiredPitchDeg.coerceIn(-PITCH_LIMIT_DEG, PITCH_LIMIT_DEG)
        } else {
            0.0
        }
        val yaw = if (yawDeg.isFinite()) yawDeg else 0.0

        val pitchRad = pitch * PI / 180.0
        val yawRad = yaw * PI / 180.0
        val horizontal = dist * cos(pitchRad)
        val height = dist * sin(pitchRad)

        return CamPose(
            x = targetX + horizontal * sin(yawRad),
            y = targetY + height,
            z = targetZ + horizontal * cos(yawRad),
            pitchDeg = pitch,
            yawDeg = yaw,
        )
    }
}

package io.legado.app.core.map3d.camera

/**
 * 相机可视范围边界盒（不可变快照，纯 JVM）。
 * 位置三分量分别夹在 [minX, maxX] / [minY, maxY] / [minZ, maxZ] 内。
 */
data class CamBounds(
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
    val minZ: Double,
    val maxZ: Double,
)

/**
 * 位姿夹取内核（纯函数，无状态）：俯仰上下限、位置在可视范围内夹取。
 *
 * 边界口径：
 *  - 俯仰非有限值回落到下限；上下限写反时自动按 min/max 重排，不抛异常；
 *  - 位置分量非有限值回落到该轴下限；夹取只收窄不外延，不出边界盒。
 */
object CamClamp {

    /** 俯仰钳到 [minPitchDeg, maxPitchDeg]；上下限倒置时自动交换。 */
    fun clampPitch(pitchDeg: Double, minPitchDeg: Double, maxPitchDeg: Double): Double {
        val lo = minOf(minPitchDeg, maxPitchDeg)
        val hi = maxOf(minPitchDeg, maxPitchDeg)
        if (!pitchDeg.isFinite()) return lo
        return pitchDeg.coerceIn(lo, hi)
    }

    /** 位置三分量按边界盒夹取；俯仰 / 朝向原样保留。 */
    fun clampPosition(pose: CamPose, bounds: CamBounds): CamPose {
        fun axis(value: Double, lo: Double, hi: Double): Double =
            if (value.isFinite()) value.coerceIn(lo, hi) else lo
        return pose.copy(
            x = axis(pose.x, bounds.minX, bounds.maxX),
            y = axis(pose.y, bounds.minY, bounds.maxY),
            z = axis(pose.z, bounds.minZ, bounds.maxZ),
        )
    }
}

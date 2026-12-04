package io.legado.app.core.a2.contour2

import kotlin.math.floor

/**
 * 一次分层 / 跨层判定的只读结果。
 *
 * @param layer 单点所在的等高层序号；非法等高距时回默认距 1 计层
 * @param multiCross 一段高程跨越多层（越过 ≥2 条等高线）时为 true
 * @param crossedLayers 本段跨越的层数；单点判定恒为 0
 * @param invalid 等高距 ≤0 或非有限值时为 true
 */
data class LevelAssignment(
    val layer: Int,
    val multiCross: Boolean,
    val crossedLayers: Int,
    val invalid: Boolean,
) {

    companion object {
        /** 空兜底：层号 0、无跨层、非法标记置位，避免上层对 null 结果拆字段。 */
        val Empty: LevelAssignment = LevelAssignment(0, multiCross = false, crossedLayers = 0, invalid = true)
    }
}

/**
 * 等高线分层器：按等高距把高程切到整数层，并判定相邻两点跨了几层。
 *
 * 为什么跨层要数越过的等高线而不是比层号大小：同一层内往返不跨线，层号差为 0；
 * 只有真的越过等高边界才算跨层，跨多层时保留层数供上层加密等高线标注。
 */
object Level {

    /** 等高距非法时回退的默认间距：1 单位一层，保证分层口径不崩。 */
    const val DEFAULT_INTERVAL: Double = 1.0

    /** 取 [height] 所在层号；等高距非法回默认距并标 invalid。 */
    fun layerOf(height: Double, interval: Double): LevelAssignment {
        val step = effectiveStep(interval)
        val invalid = intervalInvalid(interval)
        if (!height.isFinite()) return LevelAssignment(0, multiCross = false, crossedLayers = 0, invalid = true)
        val layer = floor(height / step).toInt()
        return LevelAssignment(layer, multiCross = false, crossedLayers = 0, invalid = invalid)
    }

    /**
     * 判定 [from] 到 [to] 这段高程跨越的层数。
     *
     * crossedLayers 为两点之间越过的等高线条数；≥2 标 multiCross。
     */
    fun cross(from: Double, to: Double, interval: Double): LevelAssignment {
        val step = effectiveStep(interval)
        val invalid = intervalInvalid(interval)
        if (!from.isFinite() || !to.isFinite()) return LevelAssignment.Empty
        val a = floor(from / step).toInt()
        val b = floor(to / step).toInt()
        val crossed = if (a >= b) a - b else b - a
        return LevelAssignment(
            layer = b,
            multiCross = crossed >= 2,
            crossedLayers = crossed,
            invalid = invalid,
        )
    }

    private fun intervalInvalid(interval: Double): Boolean = interval <= 0.0 || !interval.isFinite()

    private fun effectiveStep(interval: Double): Double =
        if (intervalInvalid(interval)) DEFAULT_INTERVAL else interval
}

package io.legado.app.core.text.layout.tatter

import io.legado.app.core.random.DeterministicRng

/** 撕裂边所属页边方向；法向朝页内为正方向。 */
enum class TearSide { TOP, RIGHT, BOTTOM, LEFT }

/**
 * 撕裂边采样点（页内坐标）。
 *
 * @param x 横坐标；TOP / BOTTOM 边上为沿边位置，LEFT / RIGHT 边上为法向偏移。
 * @param y 纵坐标；LEFT / RIGHT 边上为沿边位置，TOP / BOTTOM 边上为法向偏移。
 */
data class EdgePoint(val x: Double, val y: Double)

/**
 * 撕裂边回执：沿边点列 + 钳制 / 平直留痕。
 *
 * @property side 本边所属页边。
 * @property points 从一端到另一端的采样点列；法向偏移 ∈ [−depth, depth]。
 * @property flat 抖动幅度为 0 / 边长 ≤0 时为真，点列退化为直线。
 * @property clamped 采样数 <2 被钳到 2 时为真。
 */
data class TearEdgeResult(
    val side: TearSide,
    val points: List<EdgePoint>,
    val flat: Boolean,
    val clamped: Boolean,
)

/**
 * 按种子派生一条撕裂边的点列：沿边参数均匀取点，法向按显式 [DeterministicRng] 抖动。
 * 同种子两次调用逐字段相等；幅度 0 时不消耗随机数，直线可复算。
 */
object TearEdge {
    /**
     * @param spec 磨损规格（撕裂深度取钳后值）。
     * @param side 所属页边。
     * @param lengthPx 沿边长度；≤0 按平直退化处理。
     * @param samples 采样点数；<2 钳到 2 并标 [TearEdgeResult.clamped]。
     * @param seed 随机种子。
     */
    fun edge(
        spec: WearSpec,
        side: TearSide,
        lengthPx: Double,
        samples: Int,
        seed: Long,
    ): TearEdgeResult {
        val samplesClamped = samples < 2
        val count = if (samplesClamped) 2 else samples
        val depth = spec.tearDepthPx
        val flat = depth <= 0.0 || !depth.isFinite() || lengthPx <= 0.0 || !lengthPx.isFinite()

        // 口径替换：显式 seed 构造确定性 LCG，抖动同种子可复算，不引 kotlin.random.Random。
        val random = DeterministicRng(seed)
        val points = buildList {
            repeat(count) { i ->
                val t = if (count <= 1) 0.0 else i.toDouble() / (count - 1)
                val jitter = if (flat) 0.0 else depth * (random.nextDouble() * 2.0 - 1.0)
                add(pointAt(side, lengthPx, t, jitter))
            }
        }
        return TearEdgeResult(side = side, points = points, flat = flat, clamped = samplesClamped)
    }

    private fun pointAt(side: TearSide, lengthPx: Double, t: Double, jitter: Double): EdgePoint =
        when (side) {
            TearSide.TOP -> EdgePoint(x = t * lengthPx, y = jitter)
            TearSide.BOTTOM -> EdgePoint(x = t * lengthPx, y = -jitter)
            TearSide.LEFT -> EdgePoint(x = jitter, y = t * lengthPx)
            TearSide.RIGHT -> EdgePoint(x = -jitter, y = t * lengthPx)
        }
}

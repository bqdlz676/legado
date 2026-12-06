package io.legado.app.core.graph.settle.force

import kotlin.math.cos
import kotlin.math.sin

/**
 * 确定性微小偏移向量（不可变）。
 * @param dx 偏移 x 分量；[dy] 同。
 * @param magnitude 偏移长度；为 0 表示不偏移。
 */
data class DeterministicShift(
    val dx: Float,
    val dy: Float,
    val magnitude: Float,
)

/**
 * 偏移留痕（DUP：与 collide / stop 包内同名 `Trace` 按 FQN 隔离，互不 import）。
 * @param index 偏移对应节点下标。
 * @param angleRad 实际采用的方向角（弧度），回源用。
 * @param magnitude 偏移长度。
 * @param nowMs 调用方带入的时刻（毫秒）；本包不读系统钟，禁止内部取时。
 */
data class Trace(
    val index: Int,
    val angleRad: Float,
    val magnitude: Float,
    val nowMs: Long,
)

/**
 * 节点重叠时的确定性微小偏移（纯函数，零随机源）。
 *
 * 为什么不用随机：随机偏移让同一份布局两帧结果不一致，收敛判据无法复现；
 * 按下标黄金角轮转方向，既分散重叠节点，又保证确定性、可回测、可回源。
 */
object DeterministicOffset {

    /** 黄金角近似：相邻下标方向均匀错开，避免同点节点挤在同一象限。 */
    private const val GOLDEN_ANGLE = 2.399963229f

    /** 默认偏移步长：仅用于打破同点重合，量级远小于碰撞推开距离。 */
    internal const val DEFAULT_BASE = 0.5f

    /**
     * 按下标生成确定性偏移。
     *
     * 边界口径：
     * - [index] 为负按绝对值参与轮转，保证负下标也有确定方向；
     * - [base] < 0 回落默认步长；base 为 0 返回零偏移；
     * - 方向角 = 下标轮转 × 黄金角；同下标同 base 必产出同向量。
     */
    fun shift(index: Int, base: Float = DEFAULT_BASE): DeterministicShift {
        val safeBase = when {
            base < 0f -> DEFAULT_BASE
            else -> base
        }
        if (safeBase == 0f) return DeterministicShift(0f, 0f, 0f)
        val angle = ((kotlin.math.abs(index) % 360) * GOLDEN_ANGLE)
        val dx = cos(angle) * safeBase
        val dy = sin(angle) * safeBase
        return DeterministicShift(dx, dy, safeBase)
    }

    /**
     * 生成偏移留痕：方向角与步长回写进 [Trace]，供上层画像与验收对照。
     * @param nowMs 调用方时刻入参；本函数内部禁止取系统钟。
     */
    fun trace(index: Int, base: Float = DEFAULT_BASE, nowMs: Long): Trace {
        val angle = ((kotlin.math.abs(index) % 360) * GOLDEN_ANGLE)
        val safeBase = if (base < 0f) DEFAULT_BASE else base
        return Trace(index, angle, safeBase, nowMs)
    }
}

package io.legado.app.core.graph.settle.force

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 力导向迭代中的节点快照（不可变纯数据，纯 JVM，无平台依赖）。
 * 为什么不可变：斥力/引力只读入参快照，位移由调用方回写，避免同一帧内前后计算互相污染。
 *
 * @param index 原始下标：确定性排序与同点方向兜底的锚点，不用对象引用做身份。
 * @param mass  质量（库仑电荷的代理量）；<=0 由 [CoulombRepulsion] 钳为 1f，避免除零/零质量节点。
 */
data class ForceNode(
    val index: Int,
    val x: Float,
    val y: Float,
    val mass: Float,
    val radius: Float,
)

/**
 * 成对斥力结果（作用在节点 a 上的分量，不可变）。
 * @param dx 斥力向量 x 分量；[magnitude] 为 0 时向量必为零向量。
 * @param dy 斥力向量 y 分量。
 * @param magnitude 斥力标量强度；方向退化（同点）时保留标量、向量走确定性兜底。
 */
data class RepulsionForce(
    val dx: Float,
    val dy: Float,
    val magnitude: Float,
)

/**
 * 库仑式斥力（纯函数内核）。
 *
 * 为什么归纯计算：斥力只由两节点坐标/质量/常量推得，不读时钟、不读配置、不抛业务异常；
 * 所有非法输入（NaN、负质量、零距离、负常数）走显式兜底，不把脏值传给渲染侧。
 */
object CoulombRepulsion {

    /** 零距离兜底方向角：黄金角近似，按下标轮转，保证同点节点分散方向确定且不扎堆。 */
    private const val GOLDEN_ANGLE = 2.399963229f

    /** 默认最小距离：防止两节点重合时 d² 趋零导致斥力爆无穷大。 */
    internal const val DEFAULT_MIN_DISTANCE = 0.5f

    /**
     * 计算节点 a 受到 b 的斥力（方向由 b 指向远离 b 的一侧）。
     *
     * 边界口径：
     * - 任一坐标为 NaN → 零斥力（不传播 NaN 给迭代层）；
     * - 距离小于 [minDistance] 时按 [minDistance] 计 d，防爆；[minDistance] <= 0 回落默认值；
     * - 质量 <= 0 按 1f 计，负质量不产生反向吸引；
     * - 斥力常数 [k] <= 0 → 零斥力（关闭斥力的显式口径）；
     * - 两节点同点（d 兜底后方向不可辨）→ 按 a 下标取黄金角方向，结果仍确定可复现。
     */
    fun pair(a: ForceNode, b: ForceNode, k: Float, minDistance: Float = DEFAULT_MIN_DISTANCE): RepulsionForce {
        if (a.x.isNaN() || a.y.isNaN() || b.x.isNaN() || b.y.isNaN()) return RepulsionForce(0f, 0f, 0f)
        if (k <= 0f) return RepulsionForce(0f, 0f, 0f)
        val safeMin = if (minDistance <= 0f || minDistance.isNaN()) DEFAULT_MIN_DISTANCE else minDistance

        val ma = if (a.mass <= 0f) 1f else a.mass
        val mb = if (b.mass <= 0f) 1f else b.mass

        val rawDx = b.x - a.x
        val rawDy = b.y - a.y
        val rawD = hypot(rawDx, rawDy)
        val d = if (rawD < safeMin) safeMin else rawD

        val magnitude = k * ma * mb / (d * d)

        val dirX: Float
        val dirY: Float
        if (rawD < safeMin) {
            // 同点兜底：方向由下标黄金角决定，确定性替代随机抖动，同输入必同输出。
            val angle = ((a.index % 360) + 360) % 360 * GOLDEN_ANGLE
            dirX = cos(angle)
            dirY = sin(angle)
        } else {
            // 斥力把 a 推离 b：方向与 a→b 相反。
            dirX = -rawDx / rawD
            dirY = -rawDy / rawD
        }
        return RepulsionForce(dirX * magnitude, dirY * magnitude, magnitude)
    }
}

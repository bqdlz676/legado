package io.legado.app.core.graph.settle.collide

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 单次推开记录（不可变）。
 * @param lowerIndex 序在下标较小的一侧（锚定侧）。
 * @param higherIndex 序在下标较大的一侧（被推侧）。
 * @param overlap 推开前的重叠量（半径和 − 间距），<=0 表示本不该推。
 * @param pushX 施加给被推侧的位移 x 分量；[pushY] 同。
 */
data class PushRecord(
    val lowerIndex: Int,
    val higherIndex: Int,
    val overlap: Float,
    val pushX: Float,
    val pushY: Float,
)

/**
 * 顺序推开留痕（DUP：与 force / stop 包内同名 `Trace` 按 FQN 隔离，互不 import）。
 * @param pushOrder 本轮参与推开的下标序列（按下标升序），回源用。
 * @param pushesApplied 实际施加的推开次数。
 * @param nowMs 调用方带入的时刻（毫秒）；本包不读系统钟。
 */
data class Trace(
    val pushOrder: List<Int>,
    val pushesApplied: Int,
    val nowMs: Long,
)

/**
 * 索引顺序推开规划（纯函数内核）。
 *
 * 为什么按下标顺序：同点/重叠多体若并发乱序推，结果依赖遍历顺序且来回拉扯；
 * 固定升序依次推，低序下标锚定、高序下标让位，同一输入序列永远产出同一推开计划。
 */
object IndexOrderPush {

    /** 同点兜底方向角：黄金角近似，与 force 包退化方向口径一致。 */
    private const val GOLDEN_ANGLE = 2.399963229f

    /**
     * 按升序下标枚举所有重叠对，并给出被推侧的位移向量（不修改入参）。
     *
     * 边界口径：
     * - 两体重叠量 = 半径和 − 间距；间距小于有效半径和才入列；
     * - 同点（间距 ≈ 0）方向不可辨 → 按高序下标黄金角取确定方向，不引随机；
     * - 坐标 NaN 的节点不参与推开（视为无重叠），避免 NaN 向量扩散；
     * - 位移只作用在高序下标一侧，低序锚定，避免两侧对推产生抖动。
     */
    fun plan(bodies: List<CollisionBody>, epsilon: Float = 1e-3f): List<PushRecord> {
        val ordered = bodies.sortedBy { it.index }
        val records = mutableListOf<PushRecord>()
        for (i in ordered.indices) {
            val a = ordered[i]
            if (a.x.isNaN() || a.y.isNaN()) continue
            for (j in i + 1 until ordered.size) {
                val b = ordered[j]
                if (b.x.isNaN() || b.y.isNaN()) continue
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = hypot(dx, dy)
                val radiusSum = a.effectiveRadius() + b.effectiveRadius()
                val overlap = radiusSum - d
                if (overlap <= epsilon) continue

                val dirX: Float
                val dirY: Float
                if (d < epsilon) {
                    val angle = ((kotlin.math.abs(b.index) % 360) * GOLDEN_ANGLE)
                    dirX = cos(angle)
                    dirY = sin(angle)
                } else {
                    dirX = dx / d
                    dirY = dy / d
                }
                records += PushRecord(
                    lowerIndex = a.index,
                    higherIndex = b.index,
                    overlap = overlap,
                    pushX = dirX * overlap,
                    pushY = dirY * overlap,
                )
            }
        }
        return records
    }

    /**
     * 生成顺序推开留痕：参与下标序列与推开次数回写进 [Trace]。
     * @param nowMs 调用方时刻入参；本函数内部禁止取系统钟。
     */
    fun trace(records: List<PushRecord>, nowMs: Long): Trace {
        val order = records.flatMap { listOf(it.lowerIndex, it.higherIndex) }.distinct().sorted()
        return Trace(order, records.size, nowMs)
    }
}

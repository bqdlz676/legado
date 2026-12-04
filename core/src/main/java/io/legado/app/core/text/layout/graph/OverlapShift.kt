package io.legado.app.core.text.layout.graph

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 重叠避让结果快照。
 *
 * @property nodes 推开后的节点；只回写坐标，不改权重 / 圈层。
 * @property minGapPx 实际使用的最小圆心间距（px）；入参 ≤0 已钳到默认值。
 * @property clamped 间距入参 ≤0 被钳到默认值的留痕。
 * @property piled 轮次用尽仍存在重叠对的留痕：据实上报，不伪装成已全部分开。
 */
data class OverlapResult(
    val nodes: List<GraphNode>,
    val minGapPx: Double,
    val clamped: Boolean,
    val piled: Boolean,
)

/**
 * 重叠节点最小位移推开：每轮沿两节点连线方向，各让一半重叠量；多轮松弛直至散开或轮尽。
 *
 * 为什么用最小位移而不是直接丢到圈上：避让只改重叠这一处，尽量不破坏力导向已经收敛的
 * 相对布局；拉开方向严格沿连线，重合点才退而用黄金角派生方向，避免随机抖动引入二阶偏移。
 */
object OverlapShift {

    /** 间距钳位默认值（px）：入参 ≤0 时兜底，保证节点间至少留一行的呼吸位。 */
    const val DEFAULT_GAP_PX: Double = 8.0

    /** 默认松弛轮次：三轮足以消化同圈两三个挤在一起的点；更多轮交上层按需加。 */
    private const val DEFAULT_ROUNDS = 3

    /** 重合距离阈值：与力导向件同一量级，小于此值连线方向无定义。 */
    private const val COINCIDENCE_EPS = 1e-6

    /** 黄金角（rad）：重合对互斥方向确定性派生，同输入两次结果一致。 */
    private const val GOLDEN_ANGLE = 2.399963229728653

    /**
     * @param nodes 待避让节点。
     * @param minGapPx 最小圆心间距（px）；≤0 钳到 [DEFAULT_GAP_PX] 并置 [OverlapResult.clamped]。
     * @param maxRounds 松弛轮次；≤0 退到默认轮次，不做零轮空跑。
     */
    fun separate(
        nodes: List<GraphNode>,
        minGapPx: Double,
        maxRounds: Int,
    ): OverlapResult {
        val clamped = minGapPx <= 0.0
        val gap = if (clamped) DEFAULT_GAP_PX else minGapPx
        val rounds = if (maxRounds <= 0) DEFAULT_ROUNDS else maxRounds

        var current = nodes
        repeat(rounds) {
            val shiftX = DoubleArray(current.size)
            val shiftY = DoubleArray(current.size)
            for (i in current.indices) {
                for (j in i + 1 until current.size) {
                    accumulateShift(current[i], current[j], i, j, gap, shiftX, shiftY)
                }
            }
            current = current.mapIndexed { index, node ->
                val nextX = node.x + shiftX[index]
                val nextY = node.y + shiftY[index]
                node.copy(
                    x = if (nextX.isFinite()) nextX else node.x,
                    y = if (nextY.isFinite()) nextY else node.y,
                )
            }
        }

        val piled = hasOverlap(current, gap)
        return OverlapResult(current, gap, clamped, piled)
    }

    /** 一对重叠节点各让一半重叠量；重合点按黄金角方向分开。 */
    private fun accumulateShift(
        a: GraphNode,
        b: GraphNode,
        indexA: Int,
        indexB: Int,
        gap: Double,
        shiftX: DoubleArray,
        shiftY: DoubleArray,
    ) {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val d = hypot(dx, dy)
        if (d >= gap) return
        val overlap = gap - d
        if (d < COINCIDENCE_EPS) {
            val angle = indexA * GOLDEN_ANGLE
            val ux = cos(angle)
            val uy = sin(angle)
            shiftX[indexA] += ux * overlap / 2.0
            shiftY[indexA] += uy * overlap / 2.0
            shiftX[indexB] -= ux * overlap / 2.0
            shiftY[indexB] -= uy * overlap / 2.0
            return
        }
        val ux = dx / d
        val uy = dy / d
        shiftX[indexA] += ux * overlap / 2.0
        shiftY[indexA] += uy * overlap / 2.0
        shiftX[indexB] -= ux * overlap / 2.0
        shiftY[indexB] -= uy * overlap / 2.0
    }

    /** 轮尽后复核：仍有任一对圆心距小于间距即记 piled。 */
    private fun hasOverlap(nodes: List<GraphNode>, gap: Double): Boolean {
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val d = hypot(nodes[i].x - nodes[j].x, nodes[i].y - nodes[j].y)
                if (d < gap) return true
            }
        }
        return false
    }
}

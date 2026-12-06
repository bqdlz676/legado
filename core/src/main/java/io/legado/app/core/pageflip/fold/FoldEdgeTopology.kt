package io.legado.app.core.pageflip.fold

import kotlin.math.abs

/**
 * 上下边拓扑判定回执。
 *
 * 〔为什么分三态〕NON_CROSSING 可成形；CROSSING 上下边已交叉，轮廓作废；
 * INVALID 输入退化（点太少 / 脏点 / 走向倒挂），不参与交叉结论。
 */
enum class EdgeVerdict {
    NON_CROSSING,
    CROSSING,
    INVALID,
}

/**
 * 卷角轮廓上下边拓扑校验：上下两条边链不交叉、各自 x 向单调。
 *
 * 〔为什么需要本件〕多边形顶点若顺序错乱或上下边镜像颠倒，渲染会出现翻穿；生成方
 * 自检 + 上层复用第三方顶点时，都需要一条独立的纯判定，不依赖绘图。
 *
 * 〔规则〕
 * - 任一边链少于两点、或含非有限顶点：[EdgeVerdict.INVALID]。
 * - 边链 x 向须单调（同向不回折）；首段方向定向后，后续不得反向越过容差。
 * - 按序号配对比较：上边 y 大于下边 y 越出容差即判交叉。
 */
object FoldEdgeTopology {

    /** 纵向交叉容差：数值噪声内的重合不算交叉。 */
    const val EPS: Double = 1e-9

    /** 校验两条边链；top 为上边链，bottom 为下边链。 */
    fun checkChains(top: List<FoldVertex>, bottom: List<FoldVertex>): EdgeVerdict {
        if (top.size < 2 || bottom.size < 2) return EdgeVerdict.INVALID
        if (top.any { !it.isFinite() } || bottom.any { !it.isFinite() }) return EdgeVerdict.INVALID
        if (!isMonotonic(top) || !isMonotonic(bottom)) return EdgeVerdict.INVALID

        val common = minOf(top.size, bottom.size)
        for (i in 0 until common) {
            // y 向下坐标系：上边 y 应 ≤ 下边 y；反超越容差即交叉。
            if (top[i].y > bottom[i].y + EPS) return EdgeVerdict.CROSSING
        }
        return EdgeVerdict.NON_CROSSING
    }

    /**
     * 由整份轮廓校验页角两条直边（角点→切点一、角点→切点二）不反向叠合。
     * 点数不足、顶点脏值或直边退化为点，回落 [EdgeVerdict.INVALID]；
     * 两直边共线且方向相反（折痕把两条页边翻叠到一起）判 [EdgeVerdict.CROSSING]。
     */
    fun checkOutline(vertices: List<FoldVertex>): EdgeVerdict {
        if (vertices.size < 3) return EdgeVerdict.INVALID
        if (vertices.any { !it.isFinite() }) return EdgeVerdict.INVALID
        val anchor = vertices.first()
        val edgeA = vertices[1]
        val edgeB = vertices.last()
        val ax = edgeA.x - anchor.x
        val ay = edgeA.y - anchor.y
        val bx = edgeB.x - anchor.x
        val by = edgeB.y - anchor.y
        if (ax * ax + ay * ay <= EPS || bx * bx + by * by <= EPS) return EdgeVerdict.INVALID
        val cross = ax * by - ay * bx
        val dot = ax * bx + ay * by
        // 共线判据：叉积近 0；反向叠合判据：点积为负（两直边朝相反方向躺回同一直线）。
        if (abs(cross) <= EPS && dot < -EPS) return EdgeVerdict.CROSSING
        return EdgeVerdict.NON_CROSSING
    }

    /** 边链 x 向单调：首段定方向，后续同向不回折。 */
    private fun isMonotonic(chain: List<FoldVertex>): Boolean {
        val dir = chain[1].x - chain[0].x
        if (dir.isNaN() || dir.isInfinite()) return false
        val sign = if (dir >= 0.0) 1.0 else -1.0
        for (i in 1 until chain.size - 1) {
            val step = chain[i + 1].x - chain[i].x
            if (step * sign < -EPS) return false
        }
        return true
    }
}

package io.legado.app.core.text.layout.warmap

/**
 * 点包含判定结果。
 *
 * @property inside 点落在多边形内。
 * @property degenerate 多边形点数不足 3，不构成有效范围。
 */
data class ContainsResult(
    val inside: Boolean,
    val degenerate: Boolean,
)

/**
 * 势力范围点包含：奇偶射线法。
 *
 * 〔规则口径〕取过点的水平射线向右计数穿边次数，奇偶定内外；自交多边形按
 * 奇偶规则归属（相交次数为奇即在内），不用环绕数，避免自交环带被整圈误判。
 * 〔顶点口径〕边两端在射线同侧判不交；一端压射线、另一端在上方才计一次，
 * 即半开规则，顶点不被两条邻边重复计数。水平边天然不交，跳过。
 */
object Territory {

    /**
     * 判点是否在闭合多边形内。
     *
     * @param polygon 闭合折线顶点列；首尾不必重复书写。
     * @param x 待判点横坐标。
     * @param y 待判点纵坐标。
     */
    fun contains(polygon: List<WarPoint>, x: Double, y: Double): ContainsResult {
        if (polygon.size < 3) return ContainsResult(inside = false, degenerate = true)

        var inside = false
        val n = polygon.size
        for (i in 0 until n) {
            val a = polygon[i]
            val b = polygon[(i + 1) % n]
            // 半开规则：仅当两端分跨射线（一端严格在上、另一端不在上）才参与计数。
            if ((a.y > y) != (b.y > y)) {
                val xCross = a.x + (b.x - a.x) * (y - a.y) / (b.y - a.y)
                if (x < xCross) inside = !inside
            }
        }
        return ContainsResult(inside = inside, degenerate = false)
    }
}

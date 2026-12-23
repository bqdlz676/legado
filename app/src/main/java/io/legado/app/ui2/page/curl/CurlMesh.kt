package io.legado.app.ui2.page.curl

import kotlin.math.min

/**
 * 折角三角面网格：把卷起的页角沿两条邻边切成 [strips] 个梯形条带，
 * 供绘制层逐条贴纸面纹理。纯几何计算，零 Compose 依赖。
 *
 * 每条带一个 [FloatArray]，固定 8 个 float，顺序为四点 xy：
 * `p0(x,y) → p1(x,y) → p2(x,y) → p3(x,y)`（梯形靠近锚点的边 p0-p3，外侧边 p1-p2）。
 *
 * @param g 折角几何；半径 ≤0 时所有条带退化为锚点一点，不崩。
 * @param strips 条带数，夹到 ≥1；1 时整块退化为单个三角梯形。
 */
fun foldPolygons(
    g: CurlGeometry,
    width: Float,
    height: Float,
    strips: Int = 12,
): List<FloatArray> {
    val n = strips.coerceAtLeast(1)
    val reach = g.radius.coerceIn(0f, min(width, height).coerceAtLeast(0f))

    val (e1x, e1y, e2x, e2y) = when (g.corner) {
        Corner.TopLeft -> Quadruple(1f, 0f, 0f, 1f)
        Corner.TopRight -> Quadruple(-1f, 0f, 0f, 1f)
        Corner.BottomLeft -> Quadruple(1f, 0f, 0f, -1f)
        Corner.BottomRight -> Quadruple(-1f, 0f, 0f, -1f)
    }

    val out = ArrayList<FloatArray>(n)
    for (i in 0 until n) {
        val t0 = i.toFloat() / n
        val t1 = (i + 1).toFloat() / n
        val p0x = clampX(g.anchorX + e1x * reach * t0, width)
        val p0y = clampY(g.anchorY + e1y * reach * t0, height)
        val p1x = clampX(g.anchorX + e1x * reach * t1, width)
        val p1y = clampY(g.anchorY + e1y * reach * t1, height)
        val p2x = clampX(g.anchorX + e2x * reach * t1, width)
        val p2y = clampY(g.anchorY + e2y * reach * t1, height)
        val p3x = clampX(g.anchorX + e2x * reach * t0, width)
        val p3y = clampY(g.anchorY + e2y * reach * t0, height)
        out.add(floatArrayOf(p0x, p0y, p1x, p1y, p2x, p2y, p3x, p3y))
    }
    return out
}

/** 四条边方向分量的小载体，避免函数返回 Triple 装不下。 */
private data class Quadruple(val a: Float, val b: Float, val c: Float, val d: Float)

private fun clampX(x: Float, width: Float): Float = x.coerceIn(0f, width.coerceAtLeast(0f))

private fun clampY(y: Float, height: Float): Float = y.coerceIn(0f, height.coerceAtLeast(0f))

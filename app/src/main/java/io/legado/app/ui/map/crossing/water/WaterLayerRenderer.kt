package io.legado.app.ui.map.crossing.water

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeProjectionTransform
import io.legado.app.ui.components.ComponentTokens

/**
 * 水系叠层上屏渲染：经纬投影复用 core/globe 既有投影器，不另造坐标系。
 *
 * 投影口径与地形网格 / 战役路线同一条链：`GlobeProjection.direction(lat, lng)` 取方向向量，
 * `GlobeProjectionTransform.project(dir)` 投屏幕；背面 / 深处段按深度压透明度，口径对齐
 * `TerrainGlobeView.drawCampaignRoutes`。
 *
 * 配色口径：一律取组件 token（石青河水 / 暖金古水道 / 茶褐岸线），不在渲染层解资产 hex、
 * 不散落硬编码色值；资产登记色仅在模型层溯源留存。
 */
internal object WaterLayerRenderer {

    /** 正面段深度阈值：均值高于此判正面；与战役路线口径同值。 */
    private const val FACE_DEPTH: Double = 0.12

    /** 正面 / 深处段透明度。 */
    private const val ALPHA: Float = 0.85f
    private const val FADED_ALPHA: Float = 0.40f

    /** 湖面填充 / 描边透明度。 */
    private const val FILL_ALPHA: Float = 0.16f
    private const val FILL_ALPHA_DEGRADED: Float = 0.10f
    private const val STROKE_ALPHA: Float = 0.45f

    /** 水系快照上屏：先湖面垫底、再岸线 / 今河、最后古水道 / 古湖泽压顶。 */
    fun DrawScope.drawWaterLayer(transform: GlobeProjectionTransform, snapshot: WaterSnapshot) {
        snapshot.lakePolys.forEach { poly -> drawPoly(transform, poly) }
        snapshot.ancientLakes.forEach { poly -> drawPoly(transform, poly) }
        snapshot.coastlines.forEach { line -> drawWaterLine(transform, line) }
        snapshot.rivers.forEach { line -> drawWaterLine(transform, line) }
        snapshot.ancientRivers.forEach { line -> drawWaterLine(transform, line) }
    }

    /** 面状水系：外环 + 孔洞环逐环闭合填充；退化 / 未解析条目降透明度，不补假面。 */
    private fun DrawScope.drawPoly(transform: GlobeProjectionTransform, poly: WaterPoly) {
        val color = polyColor(poly)
        val fillAlpha = if (poly.degraded || poly.unresolved) FILL_ALPHA_DEGRADED else FILL_ALPHA
        poly.rings.forEach { ring ->
            val pts = ring.mapNotNull { p ->
                val q = transform.project(GlobeProjection.direction(p.lat, p.lng))
                if (q.visible) Offset(q.x, q.y) else null
            }
            if (pts.size < 3) return@forEach
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                pts.forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(path, color, alpha = fillAlpha)
            drawPath(path, color, alpha = STROKE_ALPHA, style = Stroke(width = 1.dp.toPx()))
        }
    }

    /** 线状水系：逐段背面剔除 + 深度压透明度；退化段走虚线，未解析条目降透明度。 */
    private fun DrawScope.drawWaterLine(transform: GlobeProjectionTransform, line: WaterLine) {
        val color = lineColor(line)
        val width = lineWidthPx(line)
        val alphaBase = if (line.unresolved) FADED_ALPHA else ALPHA
        line.rings.forEach { ring ->
            val projected = ring.map { p ->
                transform.project(GlobeProjection.direction(p.lat, p.lng))
            }
            projected.zipWithNext { a, b ->
                if (!a.visible || !b.visible) return@zipWithNext
                val depthAvg = (a.depth + b.depth) / 2.0
                val alpha = if (depthAvg > FACE_DEPTH) alphaBase else FADED_ALPHA
                val segment = Path().apply {
                    moveTo(a.x, a.y)
                    lineTo(b.x, b.y)
                }
                val effect = if (line.degraded) {
                    androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(SEG_DP.dp.toPx(), SEG_DP.dp.toPx()), 0f,
                    )
                } else {
                    null
                }
                drawPath(segment, color, alpha = alpha, style = Stroke(width = width, pathEffect = effect))
            }
        }
    }

    /** 线色按类别取 token；未解析条目回落中性灰褐，不抢主水系视觉。 */
    private fun lineColor(line: WaterLine): Color = when {
        line.unresolved -> ComponentTokens.textTertiary
        line.kind == WaterKind.RIVER -> ComponentTokens.stoneBlue
        line.kind == WaterKind.COASTLINE -> ComponentTokens.textSecondary
        line.kind == WaterKind.ANCIENT_RIVER -> ComponentTokens.brandGold
        else -> ComponentTokens.textSecondary
    }

    /** 面色按类别取 token；未解析条目回落中性灰褐。 */
    private fun polyColor(poly: WaterPoly): Color = when {
        poly.unresolved -> ComponentTokens.textTertiary
        poly.kind == WaterKind.LAKE -> ComponentTokens.stoneBlue
        else -> ComponentTokens.brandGold
    }

    /** 线宽按 scalerank 分级；古河道固定中档粗；无等级取细线。 */
    private fun DrawScope.lineWidthPx(line: WaterLine): Float = when {
        line.kind == WaterKind.ANCIENT_RIVER -> 2.0.dp.toPx()
        line.scalerank != null && line.scalerank in 1..3 -> 2.2.dp.toPx()
        line.scalerank != null && line.scalerank in 4..5 -> 1.6.dp.toPx()
        else -> 1.1.dp.toPx()
    }

    /** 退化段虚线实 / 虚段（dp）。 */
    private const val SEG_DP: Int = 6
}

package io.legado.app.ui.map.crossing.water

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    /** 水系快照上屏：先湖面垫底、再岸线 / 今河 / 湖中线、最后古水道 / 古湖泽压顶。 */
    fun DrawScope.drawWaterLayer(
        transform: GlobeProjectionTransform,
        snapshot: WaterSnapshot,
        selectedId: String? = null,
    ) {
        // 复用两条 Path：面状环与线状分段各自重置后重填，避免每帧每环 / 每段新建 Path。
        val polyPath = Path()
        val segmentPath = Path()
        snapshot.lakePolys.forEach { poly -> drawPoly(transform, poly, polyPath) }
        snapshot.ancientLakes.forEach { poly -> drawPoly(transform, poly, polyPath) }
        snapshot.coastlines.forEach { line -> drawWaterLine(transform, line, selectedId, segmentPath) }
        snapshot.rivers.forEach { line -> drawWaterLine(transform, line, selectedId, segmentPath) }
        snapshot.lakeCenterlines.forEach { line -> drawWaterLine(transform, line, selectedId, segmentPath) }
        snapshot.ancientRivers.forEach { line -> drawWaterLine(transform, line, selectedId, segmentPath) }
        drawWaterLabels(transform, snapshot)
    }

    /** 面状水系：外环 + 孔洞环逐环闭合填充；退化 / 未解析条目降透明度，不补假面。 */
    private fun DrawScope.drawPoly(
        transform: GlobeProjectionTransform,
        poly: WaterPoly,
        polyPath: Path,
    ) {
        val color = polyColor(poly)
        val fillAlpha = if (poly.degraded || poly.unresolved) FILL_ALPHA_DEGRADED else FILL_ALPHA
        poly.rings.forEach { ring ->
            val pts = ring.mapNotNull { p ->
                val q = transform.project(GlobeProjection.direction(p.lat, p.lng))
                if (q.visible) Offset(q.x, q.y) else null
            }
            if (pts.size < 3) return@forEach
            polyPath.reset()
            polyPath.apply {
                moveTo(pts[0].x, pts[0].y)
                pts.forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(polyPath, color, alpha = fillAlpha)
            drawPath(polyPath, color, alpha = STROKE_ALPHA, style = Stroke(width = 1.dp.toPx()))
        }
    }

    /**
     * 线状水系：逐段背面剔除 + 深度压透明度；退化段走虚线，未解析条目降透明度。
     * 古河道缺环：`gapAfter` 序号之后的连线断开不绘；文献顶点另绘小点。
     */
    private fun DrawScope.drawWaterLine(
        transform: GlobeProjectionTransform,
        line: WaterLine,
        selectedId: String?,
        segmentPath: Path,
    ) {
        val color = lineColor(line)
        val width = lineWidthPx(line)
        val alphaBase = if (line.unresolved) FADED_ALPHA else ALPHA
        val highlighted = line.id == selectedId
        line.rings.forEach { ring ->
            val projected = ring.map { p ->
                transform.project(GlobeProjection.direction(p.lat, p.lng))
            }
            projected.zipWithNextIndexed { index, a, b ->
                // 缺环断段：该序号后的一段不连画，保持文献推定折线的缺口口径。
                if (line.gapAfter.contains(index)) return@zipWithNextIndexed
                if (!a.visible || !b.visible) return@zipWithNextIndexed
                val depthAvg = (a.depth + b.depth) / 2.0
                val alpha = if (depthAvg > FACE_DEPTH) alphaBase else FADED_ALPHA
                segmentPath.reset()
                segmentPath.moveTo(a.x, a.y)
                segmentPath.lineTo(b.x, b.y)
                val effect = if (line.degraded) {
                    androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(SEG_DP.dp.toPx(), SEG_DP.dp.toPx()), 0f,
                    )
                } else {
                    null
                }
                // 选中河段先压一层暖金辉光底，再叠本色描边；未选中不抢视觉。
                if (highlighted) {
                    drawPath(
                        segmentPath, ComponentTokens.brandGold,
                        alpha = 0.35f, style = Stroke(width = width * 1.8f),
                    )
                }
                drawPath(segmentPath, color, alpha = alpha, style = Stroke(width = width, pathEffect = effect))
            }
        }
        // 文献顶点（积石、龙门等）：小点上屏，不连成实心标记。
        line.vertices.forEach { vertex ->
            val q = transform.project(GlobeProjection.direction(vertex.lat, vertex.lng))
            if (q.visible) {
                drawCircle(
                    color = ComponentTokens.brandGold,
                    radius = VERTEX_DP.dp.toPx(),
                    center = Offset(q.x, q.y),
                    alpha = 0.9f,
                )
            }
        }
    }

    /** 线色按类别取 token；未解析条目回落中性灰褐，不抢主水系视觉。 */
    private fun lineColor(line: WaterLine): Color = when {
        line.unresolved -> ComponentTokens.textTertiary
        line.kind == WaterKind.RIVER -> ComponentTokens.stoneBlue
        line.kind == WaterKind.COASTLINE -> ComponentTokens.textSecondary
        line.kind == WaterKind.ANCIENT_RIVER -> ComponentTokens.brandGold
        line.kind == WaterKind.LAKE_CENTERLINE -> ComponentTokens.stoneBlue
        else -> ComponentTokens.textSecondary
    }

    /** 面色按类别取 token；未解析条目回落中性灰褐。 */
    private fun polyColor(poly: WaterPoly): Color = when {
        poly.unresolved -> ComponentTokens.textTertiary
        poly.kind == WaterKind.LAKE -> ComponentTokens.stoneBlue
        else -> ComponentTokens.brandGold
    }

    /**
     * 线宽分档：curated 重点水系优先（core 已核干流 > branch 待回填支流），其余回落 NE scalerank 档；
     * 古河道固定中档粗；无等级取细线。档位不按河长数值反推。
     */
    private fun DrawScope.lineWidthPx(line: WaterLine): Float = when {
        line.kind == WaterKind.ANCIENT_RIVER -> 2.0.dp.toPx()
        line.majorTier == "core" -> 2.6.dp.toPx()
        line.majorTier == "branch" -> 1.9.dp.toPx()
        line.scalerank != null && line.scalerank in 1..3 -> 2.2.dp.toPx()
        line.scalerank != null && line.scalerank in 4..5 -> 1.6.dp.toPx()
        else -> 1.1.dp.toPx()
    }

    /**
     * 水系名称标注上屏：河 / 湖 / 中线逐条取真实 `name`，缺名退 `nameEn`；
     * 双名皆空落占位文案（河→未命名河，湖→未命名湖），不出空白标签。
     */
    private fun DrawScope.drawWaterLabels(
        transform: GlobeProjectionTransform,
        snapshot: WaterSnapshot,
    ) {
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = with(this@drawWaterLabels) { LABEL_TEXT_SP.sp.toPx() }
        }
        snapshot.rivers.forEach { line ->
            drawLineLabel(transform, paint, line.name, line.nameEn, "未命名河", line.rings)
        }
        snapshot.ancientRivers.forEach { line ->
            drawLineLabel(transform, paint, line.name, line.nameEn, "未命名河", line.rings)
        }
        snapshot.lakeCenterlines.forEach { line ->
            drawLineLabel(transform, paint, line.name, line.nameEn, "未命名湖", line.rings)
        }
        snapshot.coastlines.forEach { line ->
            drawLineLabel(transform, paint, line.name, line.nameEn, "未命名岸线", line.rings)
        }
        snapshot.lakePolys.forEach { poly ->
            drawPolyLabel(transform, paint, poly.name, poly.nameEn, "未命名湖", poly.rings)
        }
        snapshot.ancientLakes.forEach { poly ->
            drawPolyLabel(transform, paint, poly.name, poly.nameEn, "未命名湖", poly.rings)
        }
    }

    /** 线要素标签：锚点取首环重心；背面 / 不可见跳过，不画占位方块。 */
    private fun DrawScope.drawLineLabel(
        transform: GlobeProjectionTransform,
        paint: android.graphics.Paint,
        name: String,
        nameEn: String,
        placeholder: String,
        rings: List<List<WaterLatLng>>,
    ) = drawLabel(transform, paint, name, nameEn, placeholder, rings.firstOrNull())

    /** 面要素标签：同线要素口径，锚点取外环重心。 */
    private fun DrawScope.drawPolyLabel(
        transform: GlobeProjectionTransform,
        paint: android.graphics.Paint,
        name: String,
        nameEn: String,
        placeholder: String,
        rings: List<List<WaterLatLng>>,
    ) = drawLabel(transform, paint, name, nameEn, placeholder, rings.firstOrNull())

    /** 标签归一文案：真名优先，双名皆空落占位；占位文案走中性色。 */
    private fun labelText(name: String, nameEn: String, placeholder: String): String =
        name.takeIf { it.isNotBlank() } ?: nameEn.takeIf { it.isNotBlank() } ?: placeholder

    /**
     * 标签落位：首环重心投影 → 茶玻圆角底衬 + 描字；背面点跳过。
     * 避让排序不在渲染层二次实现，密度兜底靠要素绘制顺序；本件只保证文案 / 配色真实。
     */
    private fun DrawScope.drawLabel(
        transform: GlobeProjectionTransform,
        paint: android.graphics.Paint,
        name: String,
        nameEn: String,
        placeholder: String,
        ring: List<WaterLatLng>?,
    ) {
        if (ring.isNullOrEmpty()) return
        // 重心单趟累加：避免对环点 lat / lng 各 map 一次产生两份临时表；环内点位构造期已定。
        var latSum = 0.0
        var lngSum = 0.0
        ring.forEach { latSum += it.lat; lngSum += it.lng }
        val lat = latSum / ring.size
        val lng = lngSum / ring.size
        val q = transform.project(GlobeProjection.direction(lat, lng))
        if (!q.visible) return
        val text = labelText(name, nameEn, placeholder)
        val unnamed = name.isBlank() && nameEn.isBlank()
        paint.color = if (unnamed) {
            ComponentTokens.textTertiary.toArgb()
        } else {
            ComponentTokens.textPrimary.toArgb()
        }
        // 文案宽度只取决于文字与字号（Paint 字族固定），按文案缓存 measureText 结果。
        val width = labelWidthCache.getOrPut(text) { paint.measureText(text) }
        val height = LABEL_TEXT_SP.sp.toPx()
        val topLeft = Offset(q.x - width / 2f, q.y - height / 2f)
        drawRoundRect(
            color = ComponentTokens.bgOverlay,
            topLeft = topLeft,
            size = Size(width, height),
            cornerRadius = CornerRadius(LABEL_CORNER_DP.dp.toPx()),
        )
        drawContext.canvas.nativeCanvas.drawText(text, q.x, q.y + height / 3f, paint)
    }

    /** 退化段虚线实 / 虚段（dp）。 */
    private const val SEG_DP: Int = 6

    /** 文献顶点标记半径（dp）。 */
    private const val VERTEX_DP: Int = 2

    /** 标签字号（sp）与底衬圆角（dp）。 */
    private const val LABEL_TEXT_SP: Int = 10
    private const val LABEL_CORNER_DP: Int = 3

    /** 标签文案宽度缓存：同一文案不重复 measureText；键为归一后文案，值为像素宽。 */
    private val labelWidthCache = mutableMapOf<String, Float>()
}

/** zipWithNext 带序号：断点序号与 vertices / gapAfter 同口径（0 起，第 i 段接 i 与 i+1）。 */
private inline fun <T> List<T>.zipWithNextIndexed(
    action: (index: Int, a: T, b: T) -> Unit,
) {
    for (i in 0 until size - 1) action(i, this[i], this[i + 1])
}

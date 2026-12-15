package io.legado.app.ui.map.globe.relativity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 四段序列示意画布（3D 球面 / 2D 平面共用同一控制器状态）。
 *
 * 〔一致性〕两处投影都读 [RelativityDemoController]：选中星、段序、进度来自同一份真值；
 * 平面模式只做平移居中，不施加旋转变换；星下点取 ground_track.json 的 subsats，
 * 可见圈半径取 footprintRadiusKm / footprintCentralAngleRad，展示层不反算轨道。
 *
 * 〔配色〕动效图元只走暖金 [ComponentTokens.brandGold] 与朱砂 [ComponentTokens.textAccent]，
 * 底 / 文字走既有 token；不使用线性渐变，辉光以纯色 + 透明度叠层表达。
 */
@Composable
fun RelativityStageCanvas(
    controller: RelativityDemoController,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (controller.mode == DemoMode.GLOBE) {
            drawGlobeStage(controller)
        } else {
            drawPlanarStage(controller)
        }
    }
}

// ─────────────────────────── 3D 球面示意 ───────────────────────────

private fun DrawScope.drawGlobeStage(controller: RelativityDemoController) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val earthRadius = min(size.width, size.height) * 0.24f
    val progress = controller.progress01
    val gold = ComponentTokens.brandGold
    val cinnabar = ComponentTokens.textAccent
    val tertiary = ComponentTokens.textTertiary

    // 地球底盘：绢面纯色圆 + 暖金辉光环（纯色叠层，无线性渐变）。
    drawCircle(color = ComponentTokens.bgSurface, radius = earthRadius, center = Offset(cx, cy))
    drawCircle(
        color = ComponentTokens.colorGlow,
        radius = earthRadius * 1.12f,
        center = Offset(cx, cy),
        alpha = 0.18f,
    )
    drawCircle(
        color = tertiary.copy(alpha = 0.5f),
        radius = earthRadius,
        center = Offset(cx, cy),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
    )

    val sats = controller.dataset.satellites
    if (sats.isEmpty()) return

    // 轨道椭圆（透视压扁）：半径倍数来自 globe_anchor.json orbitRadiusInEarthRadii。
    val orbitRx = earthRadius * 1.9f
    val orbitRy = orbitRx * 0.38f
    drawEllipseRing(cx, cy, orbitRx, orbitRy, tertiary.copy(alpha = 0.35f))

    // 六星点位：按数据集源序 deterministically 布点；选中星暖金环，其余灰褐小点。
    val positions = sats.mapIndexed { i, item ->
        val angle = Math.toRadians((-90 + i * (360.0 / sats.size)).toDouble())
        Offset(cx + orbitRx * cos(angle).toFloat(), cy + orbitRy * sin(angle).toFloat()) to item
    }
    positions.forEach { (pos, item) ->
        val selected = item.id == controller.selectedId
        val dotColor = if (selected) gold else tertiary
        drawCircle(color = dotColor, radius = if (selected) 7f else 4f, center = pos)
        if (selected) {
            val ring = item.anchor.minTapRadiusPx * 0.5f
            drawCircle(
                color = gold.copy(alpha = 0.35f),
                radius = ring,
                center = pos,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
            )
        }
    }

    val selectedPos = positions.firstOrNull { it.second.id == controller.selectedId }?.first
        ?: Offset(cx, cy - orbitRy)

    when (controller.stage) {
        1 -> drawLightCone(selectedPos, Offset(cx, cy), earthRadius, progress, gold)
        2 -> drawDualClocks(cx, cy, earthRadius, progress, gold, cinnabar)
        3 -> drawOrbitTrail(cx, cy, orbitRx, orbitRy, progress, gold)
        4 -> drawStagePips(cx, cy, earthRadius, controller.stage, gold, tertiary)
    }
}

/** 段1 光锥：卫星事件点 → 地面观测点的两道锥边，随进度收缩再展开（纯色描边）。 */
private fun DrawScope.drawLightCone(
    satPos: Offset,
    earthPos: Offset,
    earthRadius: Float,
    progress: Float,
    gold: Color,
) {
    // 半角随进度先收后放：0.30 → 0.10 → 0.30，表达收缩 / 展开一轮。
    val halfAngle = 0.30f - 0.20f * (1f - kotlin.math.abs(progress - 0.5f) * 2f)
    val dir = earthPos - satPos
    val len = dir.getDistance()
    if (len <= 0f) return
    val unit = dir / len
    val px = Offset(-unit.y, unit.x)
    val spread = earthRadius * halfAngle / 0.30f
    val left = earthPos + px * spread
    val right = earthPos - px * spread
    val cone = Path().apply {
        moveTo(satPos.x, satPos.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(cone, color = gold.copy(alpha = 0.55f * (0.5f + 0.5f * progress)),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
    drawLine(gold, satPos, earthPos, strokeWidth = 1f, alpha = 0.6f)
}

/** 段2 双钟面：参考钟与卫星钟同步起步，随后卫星钟缓慢错开（狭义变慢 → 手落后参考钟）。 */
private fun DrawScope.drawDualClocks(
    cx: Float,
    cy: Float,
    earthRadius: Float,
    progress: Float,
    gold: Color,
    cinnabar: Color,
) {
    val faceR = earthRadius * 0.42f
    val gap = faceR * 1.15f
    val refCenter = Offset(cx - gap, cy)
    val satCenter = Offset(cx + gap, cy)
    listOf(refCenter to gold, satCenter to cinnabar).forEach { (center, color) ->
        drawCircle(ComponentTokens.bgPage, faceR, center)
        drawCircle(color.copy(alpha = 0.6f), faceR, center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
    }
    // 参考钟手：恒指上方位（地面参考钟基准）。
    drawHand(refCenter, faceR, -90f, gold)
    // 卫星钟手：起步重合，随进度向落后方向偏开最大 26°（示意，不回算频差）。
    val lagDeg = -26f * progress
    drawHand(satCenter, faceR, -90f + lagDeg, cinnabar)
}

private fun DrawScope.drawHand(center: Offset, radius: Float, angleDeg: Float, color: Color) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val end = Offset(
        center.x + radius * 0.72f * cos(rad).toFloat(),
        center.y + radius * 0.72f * sin(rad).toFloat(),
    )
    drawLine(color, center, end, strokeWidth = 2f)
    drawCircle(color, 4f, center)
}

/** 段3 轨道拖影：沿椭圆弧画一段暖金拖影，长度随进度增长。 */
private fun DrawScope.drawOrbitTrail(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    progress: Float,
    gold: Color,
) {
    val endAngle = Math.toRadians((-90 + 360 * progress).toDouble())
    val steps = 24
    val path = Path()
    for (i in 0..steps) {
        val t = -90.0 + (360.0 * progress) * i / steps
        val rad = Math.toRadians(t)
        val p = Offset(cx + rx * cos(rad).toFloat(), cy + ry * sin(rad).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, color = gold.copy(alpha = 0.7f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
    val head = Offset(cx + rx * cos(endAngle).toFloat(), cy + ry * sin(endAngle).toFloat())
    drawCircle(gold, 6f, head)
}

/** 段4 四段指示点：已到段暖金点亮，未到段灰褐待亮。 */
private fun DrawScope.drawStagePips(
    cx: Float,
    cy: Float,
    earthRadius: Float,
    currentStage: Int,
    gold: Color,
    tertiary: Color,
) {
    (1..RelativityDemoController.STAGE_COUNT).forEach { index ->
        val angle = Math.toRadians((-90 + index * (360.0 / RelativityDemoController.STAGE_COUNT)).toDouble())
        val p = Offset(
            cx + earthRadius * 1.35f * cos(angle).toFloat(),
            cy + earthRadius * 1.35f * sin(angle).toFloat(),
        )
        val lit = index <= currentStage
        drawCircle(if (lit) gold else tertiary.copy(alpha = 0.4f), 6f, p)
    }
}

private fun DrawScope.drawEllipseRing(cx: Float, cy: Float, rx: Float, ry: Float, color: Color) {
    val path = Path()
    val steps = 48
    for (i in 0..steps) {
        val rad = Math.toRadians((360.0 * i / steps))
        val p = Offset(cx + rx * cos(rad).toFloat(), cy + ry * sin(rad).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, color = color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
}

// ─────────────────────────── 2D 平面示意（只平移不旋转） ───────────────────────────

private fun DrawScope.drawPlanarStage(controller: RelativityDemoController) {
    val sat = controller.satellite ?: return
    val points = sat.subsats
    val progress = controller.progress01
    val gold = ComponentTokens.brandGold
    val cinnabar = ComponentTokens.textAccent

    if (points.isEmpty()) {
        // 无轨迹兜底：不空白，画平面坐标系框 + 中心点。
        drawRectFrame(ComponentTokens.textTertiary)
        return
    }

    // 等距圆柱投影（展示层投影口径，不反算轨道）：经度 → x，纬度 → y。
    val lngs = points.map { it.unwrapLng }
    val lats = points.map { it.lat }
    val minLng = (lngs.minOrNull() ?: -180.0)
    val maxLng = (lngs.maxOrNull() ?: 180.0)
    val minLat = (lats.minOrNull() ?: -90.0)
    val maxLat = (lats.maxOrNull() ?: 90.0)
    val spanLng = (maxLng - minLng).coerceAtLeast(1.0)
    val spanLat = (maxLat - minLat).coerceAtLeast(1.0)

    val marker = controller.trackPointAt(progress) ?: points.last()
    // 镜头只平移：把当前星下点居中，不做任何旋转 / 俯仰变换。
    val markerX = size.width * ((marker.unwrapLng - minLng) / spanLng).toFloat()
    val markerY = size.height * (1f - (marker.lat - minLat) / spanLat).toFloat()
    val panX = size.width / 2f - markerX
    val panY = size.height / 2f - markerY

    // 星下点轨迹：用 unwrapLng，跨 ±180° 不在接缝断线。
    val track = Path()
    points.forEachIndexed { i, p ->
        val x = size.width * ((p.unwrapLng - minLng) / spanLng).toFloat() + panX
        val y = size.height * (1f - (p.lat - minLat) / spanLat).toFloat() + panY
        if (i == 0) track.moveTo(x, y) else track.lineTo(x, y)
    }
    drawPath(track, color = gold.copy(alpha = 0.6f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))

    // 可见性圈：半径取 footprintCentralAngleRad 折算 px，随进度扩缩；无中心角时用固定兜底径。
    val angle = sat.footprintCentralAngleRad ?: 0.5
    val ringRadius = (min(size.width, size.height) * 0.16f) *
        (0.55f + 0.45f * progress) * (angle.toFloat().coerceIn(0.2f, 1.2f))
    drawCircle(
        color = gold.copy(alpha = 0.22f),
        radius = ringRadius,
        center = Offset(size.width / 2f, size.height / 2f),
    )
    drawCircle(
        color = gold.copy(alpha = 0.5f),
        radius = ringRadius,
        center = Offset(size.width / 2f, size.height / 2f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
    )

    // 当前星下点：朱砂点 + 暖金环（环径 px 固定兜底，不把 dp 常量当 px 用）。
    drawCircle(cinnabar, 7f, Offset(size.width / 2f, size.height / 2f))
    drawCircle(gold, 12f, Offset(size.width / 2f, size.height / 2f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f))
}

private fun DrawScope.drawRectFrame(color: Color) {
    drawRect(
        color = color.copy(alpha = 0.3f),
        topLeft = Offset(size.width * 0.1f, size.height * 0.15f),
        size = androidx.compose.ui.geometry.Size(size.width * 0.8f, size.height * 0.7f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
    )
}

package io.legado.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.globe.FieldBuildResult
import io.legado.app.core.globe.GlobeCameraContract
import io.legado.app.core.globe.GlobeCameraPose
import io.legado.app.core.globe.GlobeLodPolicy
import io.legado.app.core.globe.GlobeLodState
import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeProjectionTransform
import io.legado.app.core.globe.GlobeProjectedPoint
import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.globe.DisplacementResult
import io.legado.app.core.globe.HillshadeResult
import io.legado.app.core.globe.RouteNode
import io.legado.app.core.globe.RoutePolyline
import io.legado.app.core.globe.RouteResult
import io.legado.app.core.globe.ShadeCell
import io.legado.app.core.globe.TerrainElevationField
import io.legado.app.core.globe.TerrainHillshade
import io.legado.app.core.globe.TerrainSample
import io.legado.app.core.globe.TerrainMeshResult
import io.legado.app.core.globe.TerrainMeshTiling
import io.legado.app.core.globe.scene.GlobeSpheroid
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.crossing.water.WaterLatLng
import io.legado.app.ui.map.crossing.water.WaterLayerRenderer
import io.legado.app.ui.map.crossing.water.WaterLine
import io.legado.app.ui.map.crossing.water.WaterSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignMarkers(
    transform: GlobeProjectionTransform,
    markers: List<CampaignMarker>,
) {
    markers.forEach { marker ->
        val dir = GlobeProjection.direction(marker.lat, marker.lng)
        val p = transform.project(dir)
        if (!p.visible) return@forEach
        val sideColor = markerColor(marker.sideId, marker.sideOrdinal, marker.kind)
        val pos = Offset(p.x, p.y)
        when (marker.kind) {
            CampaignMarkerKind.CENTER -> {
                drawCircle(ComponentTokens.brandGold, radius = CENTER_MARK_RADIUS_DP.dp.toPx() * 0.8f, center = pos, alpha = 0.9f)
            }
            CampaignMarkerKind.OBJECTIVE -> {
                drawCircle(
                    ComponentTokens.brandGold,
                    radius = OBJECTIVE_RING_DP.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.6.dp.toPx()),
                    alpha = 0.95f,
                )
                drawCircle(sideColor, radius = ARMY_DOT_RADIUS_DP.dp.toPx(), center = pos)
            }
            CampaignMarkerKind.ARMY -> {
                drawCircle(sideColor, radius = ARMY_DOT_RADIUS_DP.dp.toPx(), center = pos, alpha = 0.92f)
            }
        }
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignRoutes(
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
    routes: List<CampaignRoute>,
) {
    routes.forEach { route ->
        val projected = route.waypoints.map { wp ->
            val lift = groundLift(field, wp.lat, wp.lng)
            transform.project(GlobeProjection.direction(wp.lat, wp.lng) * (1.0 + lift))
        }
        val nodes = projected.mapIndexed { i, p ->
            RouteNode(
                id = "${route.routeId}#$i",
                x = p.x.toDouble(),
                y = p.y.toDouble(),
                label = route.waypoints.getOrNull(i)?.label,
            )
        }
        // 内核闸门：节点不足 / 坐标退化 / 数据不足的路线整条不画；合法折线才进逐段遮挡绘制。
        when (RoutePolyline.plan(nodes)) {
            is RouteResult.InsufficientData -> return@forEach
            else -> Unit
        }
        val color = if (route.sideOrdinal < 0) {
            TerrainFactionPalette.neutralColor()
        } else {
            TerrainFactionPalette.colorOf(route.sideId, route.sideOrdinal)
        }
        val strokeWidth = ROUTE_STROKE_DP.dp.toPx()
        val effect = if (route.retreat) {
            PathEffect.dashPathEffect(floatArrayOf(ROUTE_DASH_ON_DP.dp.toPx(), ROUTE_DASH_OFF_DP.dp.toPx()), 0f)
        } else {
            null
        }
        // 逐段遮挡：端点任一背面不可见跳过；深处（深度均值偏低）压透明度，不与前排线抢视觉。
        projected.zipWithNext { pa, pb ->
            if (!pa.visible || !pb.visible) return@zipWithNext
            val depthAvg = ((pa.depth + pb.depth) / 2f).toDouble()
            val alpha = if (depthAvg > ROUTE_FACE_DEPTH) ROUTE_ALPHA else ROUTE_FADED_ALPHA
            val segment = Path().apply {
                moveTo(pa.x, pa.y)
                lineTo(pb.x, pb.y)
            }
            drawPath(segment, color, alpha = alpha, style = Stroke(width = strokeWidth, pathEffect = effect))
        }
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCampaignLabels(
    placed: List<TerrainLabelPlaced>,
) {
    val paint = android.graphics.Paint().apply {
        color = ComponentTokens.bgPage.toArgb()
        textSize = with(this@drawCampaignLabels) { LABEL_TEXT_SP.sp.toPx() }
        isAntiAlias = true
        textAlign = android.graphics.Paint.Align.CENTER
    }
    placed.forEach { label ->
        val width = label.rectRight - label.rectLeft
        val height = label.rectBottom - label.rectTop
        if (width <= 0f || height <= 0f) return@forEach
        val topLeft = Offset(label.rectLeft, label.rectTop)
        val size = Size(width, height)
        val corner = LABEL_CORNER_DP.dp.toPx()
        val cornerRadius = CornerRadius(corner, corner)
        drawRoundRect(color = ComponentTokens.bgOverlay, topLeft = topLeft, size = size, cornerRadius = cornerRadius)
        drawRoundRect(
            color = label.color,
            topLeft = topLeft,
            size = size,
            cornerRadius = cornerRadius,
            style = Stroke(width = LABEL_BORDER_DP.dp.toPx()),
        )
        val centerX = (label.rectLeft + label.rectRight) / 2f
        val centerY = (label.rectTop + label.rectBottom) / 2f
        val baseline = centerY - (paint.descent() + paint.ascent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(label.displayName, centerX, baseline, paint)
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInkBurst(
    controller: InkBurstController,
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
) {
    controller.aliveParticles().forEach { ink ->
        val p = ink.particle
        val lifeTotal = (p.lifeMs + p.ageMs).coerceAtLeast(1L)
        val fade = (p.lifeMs.toDouble() / lifeTotal).coerceIn(0.0, 1.0).toFloat()
        val radius = (PARTICLE_BASE_RADIUS_DP + PARTICLE_ENERGY_RADIUS_DP * ink.energy.toFloat()) * fade
        if (radius <= 0.5f) return@forEach
        val pos = groundParticlePosition(ink, transform, field)
        drawCircle(INK_COLOR, radius = radius, center = pos, alpha = 0.85f * fade)
        if (ink.energy > 0.78) {
            drawCircle(ComponentTokens.brandGold, radius = radius * 0.45f, center = pos, alpha = 0.6f * fade)
        }
    }
}

internal fun groundParticlePosition(
    ink: InkParticle,
    transform: GlobeProjectionTransform,
    field: TerrainElevationField,
): Offset {
    val p = ink.particle
    val anchor = ink.anchor ?: return Offset(p.x.toFloat(), p.y.toFloat())
    val lift = groundLift(field, anchor.lat, anchor.lng)
    val ground = transform.project(GlobeProjection.direction(anchor.lat, anchor.lng) * (1.0 + lift))
    val offsetX = (p.x - ink.originX).toFloat()
    val offsetY = (p.y - ink.originY).toFloat()
    return Offset(ground.x + offsetX, ground.y + offsetY)
}

internal fun groundLift(field: TerrainElevationField, lat: Double, lng: Double): Double {
    val sample = field.sampleAt(lat, lng)
    val height = (sample as? TerrainSample.Sampled)?.height ?: return 0.0
    return when (val disp = field.reliefDisplacement(height)) {
        is DisplacementResult.Ok -> disp.displacement
        is DisplacementResult.InsufficientData -> 0.0
    }
}

internal fun resolveGroundAnchor(
    transform: GlobeProjectionTransform,
    field: TerrainElevationField?,
    x: Float,
    y: Float,
): GroundAnchor? {
    if (field == null) return null
    val dir = transform.unproject(x, y) ?: return null
    val (lat, lng) = GlobeProjection.latLng(dir)
    return anchorAtLatLng(lat, lng, field)
}

internal fun anchorAtLatLng(lat: Double, lng: Double, field: TerrainElevationField): GroundAnchor? {
    return when (val sample = field.sampleAt(lat, lng)) {
        is TerrainSample.Sampled -> GroundAnchor(lat, lng)
        is TerrainSample.OutOfBounds -> GroundAnchor(sample.clampedPoint.first, sample.clampedPoint.second)
        TerrainSample.EmptyField, is TerrainSample.InsufficientData -> null
    }
}

internal fun hitTestWater(
    transform: GlobeProjectionTransform,
    snapshot: WaterSnapshot,
    offset: Offset,
    tolerancePx: Float,
): WaterLine? {
    val tolerance = tolerancePx
    var best: WaterLine? = null
    var bestDist = Float.MAX_VALUE
    val candidates = snapshot.rivers + snapshot.ancientRivers +
        snapshot.coastlines + snapshot.lakeCenterlines
    candidates.forEach { line ->
        line.rings.forEach { ring ->
            ring.zipWithNext { a, b ->
                val pa = transform.project(GlobeProjection.direction(a.lat, a.lng))
                val pb = transform.project(GlobeProjection.direction(b.lat, b.lng))
                if (!pa.visible || !pb.visible) return@zipWithNext
                val d = segmentScreenDistance(offset.x, offset.y, pa.x, pa.y, pb.x, pb.y)
                if (d < bestDist) {
                    bestDist = d
                    best = line
                }
            }
        }
    }
    return if (bestDist <= tolerance) best else null
}

internal fun segmentScreenDistance(
    px: Float, py: Float,
    ax: Float, ay: Float, bx: Float, by: Float,
): Float {
    val abx = bx - ax
    val aby = by - ay
    val len2 = abx * abx + aby * aby
    if (len2 <= 0f) return kotlin.math.hypot(px - ax, py - ay).toFloat()
    val t = ((px - ax) * abx + (py - ay) * aby) / len2
    val clamped = t.coerceIn(0f, 1f)
    val cx = ax + clamped * abx
    val cy = ay + clamped * aby
    return kotlin.math.hypot(px - cx, py - cy).toFloat()
}

internal fun centroidOf(rings: List<List<WaterLatLng>>): WaterLatLng? {
    val ring = rings.firstOrNull() ?: return null
    if (ring.isEmpty()) return null
    return WaterLatLng(
        lat = ring.map { it.lat }.average(),
        lng = ring.map { it.lng }.average(),
    )
}

internal fun globeTransform(
    size: androidx.compose.ui.unit.IntSize,
    camera: GlobeCameraPose,
): GlobeProjectionTransform {
    val radiusPx = minOf(size.width.toFloat(), size.height.toFloat()) * GLOBE_RADIUS_RATIO
    return GlobeProjectionTransform(
        viewportWidth = size.width.toFloat(),
        viewportHeight = size.height.toFloat(),
        radiusPx = radiusPx,
        yawDeg = camera.yawDeg,
        pitchDeg = camera.pitchDeg,
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNotice(text: String) {
    val paint = android.graphics.Paint().apply {
        color = ComponentTokens.textSecondary.toArgb()
        textSize = with(this@drawNotice) { NOTICE_TEXT_SP.sp.toPx() }
        isAntiAlias = true
    }
    drawContext.canvas.nativeCanvas.drawText(text, NOTICE_PAD_DP.dp.toPx(), NOTICE_PAD_DP.dp.toPx(), paint)
}

internal fun markerColor(sideId: String, sideOrdinal: Int, kind: CampaignMarkerKind): Color =
    when (kind) {
        CampaignMarkerKind.CENTER -> ComponentTokens.brandGold
        else -> if (sideOrdinal < 0) {
            TerrainFactionPalette.neutralColor()
        } else {
            TerrainFactionPalette.colorOf(sideId, sideOrdinal)
        }
    }


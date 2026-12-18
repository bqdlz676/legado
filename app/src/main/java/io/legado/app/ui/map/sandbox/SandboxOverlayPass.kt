package io.legado.app.ui.map.sandbox

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** 叠加实体 pass：势力贴地表色块 + 三级城池光柱 / 圆点 + 标签；颜色只走 [SandboxTokens]。 */

/** 势力范围：多边形顶点采样地表高度，贴地表拼半透明色块 + 1px 虚线边界。 */
fun DrawScope.drawSandboxPowers(scene: SandboxScene, rig: CameraRig) {
    val proj = SandboxRigProjection(size.width, size.height, rig)
    scene.visiblePowers().forEach { power ->
        val surface = power.sampleSurface(scene.elevation)
        if (surface.size < 3) return@forEach
        val pts = surface.map { p ->
            val (east, north) = LatLng(p.lat, p.lng).toLocalKm(rig.focus)
            proj.project(east, north, p.height)
        }
        val path = Path().apply {
            pts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            close()
        }
        val fillAlpha = power.fillAlpha()
        if (fillAlpha > 0f) drawPath(path, Color(SandboxTokens.fillFor(power.role)).copy(alpha = fillAlpha))
        drawPath(
            path, Color(SandboxTokens.boundaryFor(power.role)),
            style = Stroke(SandboxConfig.POWER_BOUNDARY_WIDTH_PX.toFloat(), join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)),
        )
    }
}

/** 三级城池：都城光柱 + 金粉 / 郡邑短铜柱 / 关隘脉冲圆点；超额都城降级地面亮点。 */
fun DrawScope.drawSandboxCities(
    scene: SandboxScene, rig: CameraRig, nowMs: Long, textPaint: Paint,
    labelsReduced: Boolean = false, selectedId: String? = null,
    labelFader: SandboxLabelFader? = null,
) {
    val proj = SandboxRigProjection(size.width, size.height, rig)
    val renders = scene.cityRender()
    // 标签可见集：未压档全集；压档按密度确定性挑选。绘制门与 Fader 可见集共用同一 helper，
    // 压档被裁掉的标签不会留在 Fader active 集里再淡出乱闪；光柱 / 圆点 / 短柱一律不裁。
    val labelVisibleIds = sandboxLabelVisibleIds(scene, rig, labelsReduced, selectedId)
    renders.forEach { render ->
        val city = render.city
        val h = runCatching { scene.elevation.heightAt(city.lat, city.lng) }.getOrElse { 0.0 }
        val safeH = if (h.isFinite()) h.coerceAtLeast(0.0) else 0.0
        val (east, north) = LatLng(city.lat, city.lng).toLocalKm(rig.focus)
        val projected = proj.project(east, north, safeH)
        val ground = Offset(projected.x, projected.y)
        val color = Color(city.pillarColor())
        when {
            city.tier == CityTier.PASS_FERRY -> drawPassDot(ground, color, nowMs)
            render.pillar -> drawCapitalPillar(scene, city, ground, proj, east, north, safeH, color, nowMs)
            city.tier == CityTier.COUNTY -> drawShortPillar(ground, color, city.pillarHeight())
            else -> drawCircle(color, radius = 3f, center = ground)
        }
        // 只裁标签文本：未压档时全集可见；压档时仅挑选保留的标签上屏，光柱 / 圆点不受影响。
        if (!labelsReduced || city.id in labelVisibleIds) {
            // 透明度只取自 Fader；未接 Fader（测试 / 其他调用点）兜底全透，位置 / 颜色 / 避让不动。
            val labelAlpha = labelFader?.alphaOf(city.id) ?: 1f
            drawCityLabel(city.name, ground, textPaint, labelAlpha)
        }
    }
}

/**
 * 本帧应保留标签的城池 id 列表（标签可见集的唯一口径）。
 *
 * 未压档：全部城池；压档：role 按城池级别映射、距离取到镜头焦点的局部平面公里数，
 * 经 [SandboxLabelDensity.pick] 确定性挑选。绘制门（[drawSandboxCities]）与帧循环里的
 * Fader update 都调本函数，两侧可见集必须一致：压档被裁掉的标签不计入 Fader active，
 * 避免它在机内挂着半透标签再淡出乱闪。
 */
internal fun sandboxLabelVisibleIds(
    scene: SandboxScene, rig: CameraRig, labelsReduced: Boolean, selectedId: String?,
): List<String> {
    val renders = scene.cityRender()
    if (!labelsReduced) return renders.map { it.city.id }
    val candidates = renders.map { render ->
        val city = render.city
        val (east, north) = LatLng(city.lat, city.lng).toLocalKm(rig.focus)
        LabelCandidate(
            id = city.id,
            role = city.labelRole(),
            distanceToCamera = hypot(east, north).toFloat(),
            isSelected = city.id == selectedId,
        )
    }
    return SandboxLabelDensity.pick(
        candidates,
        SandboxLabelDensity.Density.NO_OTHER,
        budget = 0,
    )
}

/** 城池级别 → 标签 density role：都城=主体，郡邑=辅助，关隘渡口=其他（与 roleRank 口径对齐）。 */
private fun CityNode.labelRole(): String = when (tier) {
    CityTier.CAPITAL -> "protagonist"
    CityTier.COUNTY -> "supporting"
    CityTier.PASS_FERRY -> "other"
}

/** 关隘 / 渡口：1200ms 呼吸脉冲圆点，不打柱。 */
private fun DrawScope.drawPassDot(center: Offset, color: Color, nowMs: Long) {
    val pulse = 0.5f + 0.5f * sin(nowMs / SandboxConfig.PASS_PULSE_MS.toDouble() * 2 * PI).toFloat()
    drawCircle(color.copy(alpha = 0.45f + 0.35f * pulse), radius = 3.5f + 1.5f * pulse, center = center)
}

/** 都城光柱：底粗顶细半透明灯柱 + 柱顶印章点 + 预算内金粉（占领态下落）。 */
private fun DrawScope.drawCapitalPillar(
    scene: SandboxScene, city: CityNode, ground: Offset, proj: SandboxRigProjection,
    east: Double, north: Double, baseHeight: Double, color: Color, nowMs: Long,
) {
    val topPoint = proj.project(east, north, baseHeight + city.baseLift + city.pillarHeight())
    val top = Offset(topPoint.x, topPoint.y)
    val column = Path().apply {
        moveTo(ground.x - BASE_R, ground.y); lineTo(top.x - TOP_R, top.y)
        lineTo(top.x + TOP_R, top.y); lineTo(ground.x + BASE_R, ground.y); close()
    }
    drawPath(column, color.copy(alpha = 0.20f))
    drawPath(column, color, style = Stroke(1f, join = StrokeJoin.Round))
    drawCircle(color, radius = 2.5f, center = top)
    repeat(scene.budgetedParticles(city)) { i ->
        val hash = ((city.id.hashCode() + i * 31) and Int.MAX_VALUE) / Int.MAX_VALUE.toDouble()
        val cycle = (nowMs / PARTICLE_CYCLE_MS + hash) % 1.0
        val t = if (city.particlesFall()) 1.0 - cycle else cycle
        val px = ground.x + sin(hash * PI * 2) * BASE_R * (1f - t)
        val py = ground.y + (top.y - ground.y) * t
        drawCircle(color.copy(alpha = (0.35f + 0.65f * (1f - t)).toFloat()),
            radius = 1.4f, center = Offset(px.toFloat(), py.toFloat()))
    }
}

/** 郡邑短柱：6 单位铜色柱 + 静止光点，无金粉。 */
private fun DrawScope.drawShortPillar(ground: Offset, color: Color, heightUnits: Double) {
    val top = Offset(ground.x, ground.y - (heightUnits * SHORT_PILLAR_PX_PER_UNIT).toFloat())
    val column = Path().apply {
        moveTo(ground.x - 3f, ground.y); lineTo(top.x - 1.5f, top.y)
        lineTo(top.x + 1.5f, top.y); lineTo(ground.x + 3f, ground.y); close()
    }
    drawPath(column, color.copy(alpha = 0.18f))
    drawPath(column, color, style = Stroke(1f))
    drawCircle(color, radius = 2f, center = top)
}

/** 标签：柱身中段偏右 8sp 墨色 serif，画笔宿主跨帧复用；[alpha] 只乘在字色透明度上，不动位置 / 字号 / 颜色。 */
private fun DrawScope.drawCityLabel(
    name: String, anchor: Offset, textPaint: Paint, alpha: Float = 1f,
) {
    if (name.isBlank()) return
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0f) return
    drawIntoCanvas { canvas ->
        textPaint.textSize = SandboxConfig.LABEL_TEXT_SP.sp.toPx()
        textPaint.color = Color(SandboxTokens.textPrimary).copy(alpha = a).toArgb()
        canvas.nativeCanvas.drawText(name, anchor.x + LABEL_GAP_PX, anchor.y - 4f, textPaint)
    }
}

private const val BASE_R: Float = 4f
private const val TOP_R: Float = 2f
private const val SHORT_PILLAR_PX_PER_UNIT: Float = 4.0f
private const val PARTICLE_CYCLE_MS: Long = 1400L
private const val LABEL_GAP_PX: Float = 6f

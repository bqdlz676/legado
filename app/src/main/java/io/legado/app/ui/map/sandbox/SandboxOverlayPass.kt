package io.legado.app.ui.map.sandbox

import android.graphics.Paint
import android.graphics.RectF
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
import io.legado.app.constant.AppLog
import kotlin.math.PI
import kotlin.math.sin

/** 叠加实体 pass：势力贴地表色块 + 三级城池光柱 / 圆点 + 标签；颜色只走 [SandboxTokens]。 */

// 帧间复用 Path / 投影点缓冲：绘制只在主线程循环内发生，容量跨帧保留，避免每实体 new Path / 列表。
private val powerPath = Path()
private val pillarPath = Path()
private val powerPts = ArrayList<Offset>()
// 标签衬底 / 描边画笔与落框缓冲：帧内只改色值、回填矩形，不在每标签 new Paint / RectF。
private val labelBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
private val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 1f
}
private val labelRects = ArrayList<RectF>()

/** 城池高程采样异常计数：配合上限限流，避免日志被逐城逐帧刷爆。 */
private var citySampleErrorCount = 0
private const val CITY_SAMPLE_ERROR_LOG_CAP: Int = 3

/** 势力范围：多边形顶点采样地表高度，贴地表拼半透明色块 + 1px 虚线边界。 */
fun DrawScope.drawSandboxPowers(scene: SandboxScene, rig: CameraRig) {
    val proj = SandboxRigProjection(size.width, size.height, rig)
    scene.visiblePowers().forEach { power ->
        val surface = power.sampleSurface(scene.elevation)
        if (surface.size < 3) return@forEach
        powerPts.clear()
        surface.forEach { p ->
            val (east, north) = LatLng(p.lat, p.lng).toLocalKm(rig.focus)
            val o = proj.project(east, north, p.height)
            powerPts.add(Offset(o.x, o.y))
        }
        powerPath.reset()
        powerPts.forEachIndexed { i, o -> if (i == 0) powerPath.moveTo(o.x, o.y) else powerPath.lineTo(o.x, o.y) }
        powerPath.close()
        val fillAlpha = power.fillAlpha()
        if (fillAlpha > 0f) drawPath(powerPath, Color(SandboxTokens.fillFor(power.role)).copy(alpha = fillAlpha))
        drawPath(
            powerPath, Color(SandboxTokens.boundaryFor(power.role)),
            style = Stroke(SandboxConfig.POWER_BOUNDARY_WIDTH_PX.toFloat(), join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)),
        )
    }
}

/** 三级城池：都城光柱 + 金粉 / 郡邑短铜柱 / 关隘脉冲圆点；超额都城降级地面亮点。 */
fun DrawScope.drawSandboxCities(
    scene: SandboxScene, rig: CameraRig, nowMs: Long, textPaint: Paint,
) {
    val proj = SandboxRigProjection(size.width, size.height, rig)
    labelRects.clear()
    var labelShown = 0
    scene.cityRender().forEach { render ->
        val city = render.city
        val h = runCatching { scene.elevation.heightAt(city.lat, city.lng) }.getOrElse { ex ->
            citySampleErrorCount++
            if (citySampleErrorCount <= CITY_SAMPLE_ERROR_LOG_CAP) {
                runCatching { AppLog.put("城池高程采样失败，回落基准面", ex) }
            }
            0.0
        }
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
        if (labelShown < LABEL_CITY_BUDGET && drawCityLabel(city.name, ground, textPaint)) labelShown++
    }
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
    pillarPath.reset()
    pillarPath.moveTo(ground.x - BASE_R, ground.y); pillarPath.lineTo(top.x - TOP_R, top.y)
    pillarPath.lineTo(top.x + TOP_R, top.y); pillarPath.lineTo(ground.x + BASE_R, ground.y); pillarPath.close()
    drawPath(pillarPath, color.copy(alpha = 0.20f))
    drawPath(pillarPath, color, style = Stroke(1f, join = StrokeJoin.Round))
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
    pillarPath.reset()
    pillarPath.moveTo(ground.x - 3f, ground.y); pillarPath.lineTo(top.x - 1.5f, top.y)
    pillarPath.lineTo(top.x + 1.5f, top.y); pillarPath.lineTo(ground.x + 3f, ground.y); pillarPath.close()
    drawPath(pillarPath, color.copy(alpha = 0.18f))
    drawPath(pillarPath, color, style = Stroke(1f))
    drawCircle(color, radius = 2f, center = top)
}

/**
 * 标签：柱身中段偏右 8sp 墨色 serif，墨底衬 + 古铜描边；矩形避让，落框相交即跳过。
 * @return  true = 标签已落框；false = 空白 / 被避让跳过。画笔宿主跨帧复用。
 */
private fun DrawScope.drawCityLabel(name: String, anchor: Offset, textPaint: Paint): Boolean {
    if (name.isBlank()) return false
    val textW = textPaint.measureText(name)
    val box = RectF(
        anchor.x + LABEL_GAP_PX, anchor.y - LABEL_TOP,
        anchor.x + LABEL_GAP_PX + textW + LABEL_PAD_X, anchor.y + LABEL_BOTTOM,
    )
    if (labelRects.any { RectF.intersects(it, box) }) return false
    labelRects.add(RectF(box))
    drawIntoCanvas { canvas ->
        textPaint.textSize = SandboxConfig.LABEL_TEXT_SP.sp.toPx()
        textPaint.color = Color(SandboxTokens.textPrimary).toArgb()
        labelBoxPaint.color = Color(SandboxTokens.bgOverlay).copy(alpha = LABEL_BG_ALPHA).toArgb()
        labelStrokePaint.color = Color(SandboxTokens.brandCopper).toArgb()
        canvas.nativeCanvas.drawRect(box, labelBoxPaint)
        canvas.nativeCanvas.drawRect(box, labelStrokePaint)
        canvas.nativeCanvas.drawText(name, anchor.x + LABEL_GAP_PX, anchor.y - LABEL_TEXT_BASELINE, textPaint)
    }
    return true
}

private const val BASE_R: Float = 4f
private const val TOP_R: Float = 2f
private const val SHORT_PILLAR_PX_PER_UNIT: Float = 4.0f
private const val PARTICLE_CYCLE_MS: Long = 1400L
private const val LABEL_GAP_PX: Float = 6f
/** 同屏城池标签上限（热路径预算：超标的城只画柱 / 点，不叠字）。 */
private const val LABEL_CITY_BUDGET: Int = 24
private const val LABEL_TOP: Float = 10f
private const val LABEL_BOTTOM: Float = 4f
private const val LABEL_PAD_X: Float = 6f
private const val LABEL_TEXT_BASELINE: Float = -4f
private const val LABEL_BG_ALPHA: Float = 0.78f

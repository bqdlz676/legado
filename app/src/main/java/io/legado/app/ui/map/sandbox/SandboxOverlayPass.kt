package io.legado.app.ui.map.sandbox

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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

/**
 * 叠加实体 pass：势力贴地表色块 + 三级城池光柱 / 圆点 + 标签；颜色只走 [SandboxTokens]。
 *
 * 2026-12-20 垃圾点清理：
 *  - 势力：改读 [SandboxScene.powerSurfaces] 缓存（不再每帧逐顶点 heightAt），复用一条 Path
 *    直接拼点，不造中间投影列表；虚线 Stroke / PathEffect 顶层常量只建一次（原每势力每帧 new）。
 *  - 城池：改读 [SandboxScene.cityRender] / [citySafeHeight] / [budgetedParticles] 缓存；光柱与
 *    短柱复用同一 Path 与顶层 Stroke；标签 textSize 整趟只设一次；标签可见集可由帧循环传入
 *    复用（不再 draw + 帧循环各算一遍）。
 *  - 投影：writeLocalKm + projectInto 进预分配缓冲，不再每点 new LatLng + Pair + RigProjectedPoint。
 */

private val POWER_BOUNDARY_DASH: PathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
private val POWER_BOUNDARY_STROKE: Stroke = Stroke(
    width = SandboxConfig.POWER_BOUNDARY_WIDTH_PX.toFloat(),
    join = StrokeJoin.Round,
    pathEffect = POWER_BOUNDARY_DASH,
)
private val PILLAR_STROKE: Stroke = Stroke(width = 1f, join = StrokeJoin.Round)
private val SHORT_PILLAR_STROKE: Stroke = Stroke(width = 1f)
private val LABEL_BASE_COLOR: Color = Color(SandboxTokens.textPrimary)

/** 势力范围：多边形顶点采样地表高度，贴地表拼半透明色块 + 1px 虚线边界。 */
internal fun DrawScope.drawSandboxPowers(
    scene: SandboxScene,
    rig: CameraRig,
    scratch: SandboxRenderScratch = SandboxRenderScratch(),
) {
    val geometries = scene.powerSurfaces()
    if (geometries.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)
    val localKm = scratch.localKm
    val buf = scratch.projBuf
    val path = scratch.path
    val focus = rig.focus

    geometries.forEach { geo ->
        val surface = geo.surface
        if (surface.size < 3) return@forEach
        path.reset()
        for (i in surface.indices) {
            val p = surface[i]
            writeLocalKm(p.lat, p.lng, focus, localKm)
            proj.projectInto(localKm[0], localKm[1], p.height, buf)
            if (i == 0) path.moveTo(buf.x, buf.y) else path.lineTo(buf.x, buf.y)
        }
        path.close()
        val power = geo.power
        val fillAlpha = power.fillAlpha()
        if (fillAlpha > 0f) {
            drawPath(path, Color(SandboxTokens.fillFor(power.role)).copy(alpha = fillAlpha))
        }
        drawPath(path, Color(SandboxTokens.boundaryFor(power.role)), style = POWER_BOUNDARY_STROKE)
    }
}

/**
 * 三级城池：都城光柱 + 金粉 / 郡邑短铜柱 / 关隘脉冲圆点；超额都城降级地面亮点。
 *
 * @param visibleLabelIds 帧循环已算好的标签可见集（与 Fader 同一列表）；null 时本函数自算
 *        （保持既有调用点/测试兼容）。
 */
internal fun DrawScope.drawSandboxCities(
    scene: SandboxScene, rig: CameraRig, nowMs: Long, textPaint: Paint,
    labelsReduced: Boolean = false, selectedId: String? = null,
    labelFader: SandboxLabelFader? = null,
    visibleLabelIds: List<String>? = null,
    scratch: SandboxRenderScratch = SandboxRenderScratch(),
) {
    val renders = scene.cityRender()
    if (renders.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)
    // 标签可见集：未压档全集（Scene 缓存，零每帧 map）；压档按密度确定性挑选。
    val labelVisibleIds = visibleLabelIds
        ?: sandboxLabelVisibleIds(scene, rig, labelsReduced, selectedId)
    val localKm = scratch.localKm
    val buf = scratch.projBuf
    val path = scratch.path
    val focus = rig.focus
    // 整趟标签同字号：原来每个标签每帧都写一次 textPaint.textSize
    textPaint.textSize = SandboxConfig.LABEL_TEXT_SP.sp.toPx()

    renders.forEach { render ->
        val city = render.city
        val safeH = scene.citySafeHeight(city)
        writeLocalKm(city.lat, city.lng, focus, localKm)
        val east = localKm[0]
        val north = localKm[1]
        proj.projectInto(east, north, safeH, buf)
        val ground = Offset(buf.x, buf.y)
        val color = Color(city.pillarColor())
        when {
            city.tier == CityTier.PASS_FERRY -> drawPassDot(ground, color, nowMs)
            render.pillar -> drawCapitalPillar(
                scene, city, ground, proj, east, north, safeH, color, nowMs, path, buf,
            )
            city.tier == CityTier.COUNTY -> drawShortPillar(ground, color, city.pillarHeight(), path)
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
 * 未压档：直接返回 Scene 缓存的全集（不再每帧 map 新列表）；压档：role 按城池级别映射、
 * 距离取到镜头焦点的局部平面公里数，经 [SandboxLabelDensity.pick] 确定性挑选。
 * 绘制门（[drawSandboxCities]）与帧循环里的 Fader update 共用同一列表：正常由 Screen
 * 帧循环算一次传进 draw，避免同一帧两侧各算一遍。
 */
internal fun sandboxLabelVisibleIds(
    scene: SandboxScene, rig: CameraRig, labelsReduced: Boolean, selectedId: String?,
): List<String> {
    val renders = scene.cityRender()
    if (!labelsReduced) return scene.cityIds()
    val candidates = ArrayList<LabelCandidate>(renders.size)
    val localKm = DoubleArray(2)
    val focus = rig.focus
    for (i in renders.indices) {
        val city = renders[i].city
        writeLocalKm(city.lat, city.lng, focus, localKm)
        candidates.add(
            LabelCandidate(
                id = city.id,
                role = city.labelRole(),
                distanceToCamera = hypot(localKm[0], localKm[1]).toFloat(),
                isSelected = city.id == selectedId,
            ),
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
    path: androidx.compose.ui.graphics.Path, buf: ProjectedPointBuf,
) {
    proj.projectInto(east, north, baseHeight + city.baseLift + city.pillarHeight(), buf)
    val top = Offset(buf.x, buf.y)
    path.reset()
    path.moveTo(ground.x - BASE_R, ground.y)
    path.lineTo(top.x - TOP_R, top.y)
    path.lineTo(top.x + TOP_R, top.y)
    path.lineTo(ground.x + BASE_R, ground.y)
    path.close()
    drawPath(path, color.copy(alpha = 0.20f))
    drawPath(path, color, style = PILLAR_STROKE)
    drawCircle(color, radius = 2.5f, center = top)
    repeat(scene.budgetedParticles(city)) { i ->
        val hash = ((city.id.hashCode() + i * 31) and Int.MAX_VALUE) / Int.MAX_VALUE.toDouble()
        val cycle = (nowMs / PARTICLE_CYCLE_MS + hash) % 1.0
        val t = if (city.particlesFall()) 1.0 - cycle else cycle
        val px = ground.x + sin(hash * PI * 2) * BASE_R * (1f - t)
        val py = ground.y + (top.y - ground.y) * t
        drawCircle(
            color.copy(alpha = (0.35f + 0.65f * (1f - t)).toFloat()),
            radius = 1.4f,
            center = Offset(px.toFloat(), py.toFloat()),
        )
    }
}

/** 郡邑短柱：6 单位铜色柱 + 静止光点，无金粉。 */
private fun DrawScope.drawShortPillar(
    ground: Offset, color: Color, heightUnits: Double, path: androidx.compose.ui.graphics.Path,
) {
    val top = Offset(ground.x, ground.y - (heightUnits * SHORT_PILLAR_PX_PER_UNIT).toFloat())
    path.reset()
    path.moveTo(ground.x - 3f, ground.y)
    path.lineTo(top.x - 1.5f, top.y)
    path.lineTo(top.x + 1.5f, top.y)
    path.lineTo(ground.x + 3f, ground.y)
    path.close()
    drawPath(path, color.copy(alpha = 0.18f))
    drawPath(path, color, style = SHORT_PILLAR_STROKE)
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
        // textSize 已由 drawSandboxCities 整趟设一次；这里只改 alpha 色
        textPaint.color = LABEL_BASE_COLOR.copy(alpha = a).toArgb()
        canvas.nativeCanvas.drawText(name, anchor.x + LABEL_GAP_PX, anchor.y - 4f, textPaint)
    }
}

private const val BASE_R: Float = 4f
private const val TOP_R: Float = 2f
private const val SHORT_PILLAR_PX_PER_UNIT: Float = 4.0f
private const val PARTICLE_CYCLE_MS: Long = 1400L
private const val LABEL_GAP_PX: Float = 6f
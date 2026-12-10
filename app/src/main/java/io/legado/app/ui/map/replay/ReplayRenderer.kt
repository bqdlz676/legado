package io.legado.app.ui.map.replay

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
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 战役回放实体绘制 pass（切片-07，JVM 软渲染 / Compose Canvas 自绘，非 GLES shader）。
 *
 * 模型层在 [ReplayDirector]：棋子视觉态 [PieceVisual]、兵锋 [BattleArrow]、交战
 * [ClashEffect]、遭遇 [EncounterRing]、势力多边形 [ReplayFrontSector] 都已派生完毕；
 * 本 pass 只把这些状态画到画布上，不做状态裁决。消费口径对齐 D9 复核派单：
 * `director.visuals()` / `arrows()` / `clashes` / `encounters` / `sectorSurface()`。
 *
 * 分层顺序：势力多边形垫底 → 行军兵锋 → 交战 / 遭遇特效 → 棋子压最上层。
 * 颜色只走 [ReplayTokens] / [ReplaySurface] 既有 token，不在本层另写色号。
 */
internal fun DrawScope.drawReplayEntities(
    director: ReplayDirector,
    nowMs: Long,
    textPaint: Paint,
) {
    val armies = director.armies()
    val sectors = director.sectorSurface()
    val anchors = buildList {
        armies.forEach { add(LatLng(it.lat, it.lng)) }
        sectors.forEach { (_, surface) -> surface.forEach { add(LatLng(it.lat, it.lng)) } }
    }
    val proj = ReplayProjection.from(anchors, size.width, size.height)

    sectors.forEach { (sector, surface) -> drawSector(sector, surface, proj) }
    director.arrows().forEach { drawArrow(it, proj, nowMs) }
    director.encounters.forEach { drawEncounter(it, proj, nowMs) }
    director.clashes.forEach { drawClash(it, proj, nowMs) }
    director.visuals().forEach { drawPiece(it, proj, nowMs, textPaint) }
}

// ══════════════════════════ 势力 / 战线多边形 ══════════════════════════

private fun DrawScope.drawSector(
    sector: ReplayFrontSector,
    surface: List<GroundPoint>,
    proj: ReplayProjection,
) {
    // 顶点不足 3 个（或资产暂无多边形）时跳过，不崩、不留空白态。
    if (surface.size < 3) return
    val path = Path()
    surface.forEachIndexed { i, g ->
        val o = proj.project(LatLng(g.lat, g.lng))
        if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
    }
    path.close()
    val sectorColor = Color(roleColor(sector.role))
    // 填充不透明度三档：己方 0.12 / 敌方 0.10 / 盟友 0.08（契约 §1.5 E）。
    drawPath(path, sectorColor.copy(alpha = sector.fillAlpha()))
    drawPath(
        path,
        sectorColor.copy(alpha = 0.45f),
        style = Stroke(width = 1f, join = StrokeJoin.Round),
    )
}

// ══════════════════════════ 行军兵锋 ══════════════════════════

private fun DrawScope.drawArrow(arrow: BattleArrow, proj: ReplayProjection, nowMs: Long) {
    if (!arrow.isValid || arrow.style == ArrowStyle.AMBUSH_DOT) return
    val pts = arrow.points.mapIndexed { i, p ->
        val o = proj.project(p)
        // 箭身节点贴地高度取模型层注入高程采样（与棋子同一口径，不二次解码 DEM）。
        val lift = (arrow.ground.getOrNull(i)?.height ?: 0.0) *
            GROUND_LIFT_PX_PER_UNIT
        Offset(o.x, o.y - lift.toFloat())
    }
    val color = Color(roleColor(arrow.role))
    val baseStroke = Stroke(width = 2.5f, join = StrokeJoin.Round)

    when (arrow.style) {
        // 进军：实线金箭头。
        ArrowStyle.SOLID -> {
            drawPath(pathThrough(pts), color.copy(alpha = 0.85f), style = baseStroke)
            arrowHead(pts.first(), pts.last(), color)
        }
        // 急行军：短间距虚线，相位随时间快闪。
        ArrowStyle.DASHED -> {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), phase = (nowMs / 50f) % 11f)
            drawPath(
                pathThrough(pts),
                color.copy(alpha = 0.8f),
                style = Stroke(width = 2.5f, join = StrokeJoin.Round, pathEffect = dash),
            )
            arrowHead(pts.first(), pts.last(), color)
        }
        // 包抄：绕山弧线（起终两点 + 垂直中折点的二次贝塞尔）。
        ArrowStyle.ARC -> {
            val start = pts.first()
            val end = pts.last()
            val dir = end - start
            val len = dir.getDistance()
            if (len < 1f) return
            val perp = Offset(-dir.y / len, dir.x / len) * len * 0.18f
            val ctrl = Offset((start.x + end.x) / 2 + perp.x, (start.y + end.y) / 2 + perp.y)
            val path = Path().apply {
                moveTo(start.x, start.y)
                quadraticBezierTo(ctrl.x, ctrl.y, end.x, end.y)
            }
            drawPath(path, color.copy(alpha = 0.85f), style = baseStroke)
            arrowHead(ctrl, end, color)
        }
        // 撤退：末端散开虚线，不画锋芒三角。
        ArrowStyle.SCATTER -> {
            val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 7f), phase = (nowMs / 60f) % 11f)
            drawPath(
                pathThrough(pts),
                color.copy(alpha = 0.7f),
                style = Stroke(width = 2f, join = StrokeJoin.Round, pathEffect = dash),
            )
        }
        ArrowStyle.AMBUSH_DOT -> Unit
    }

    // 箭身内部 2-3 粒流动金粒子，沿起终点方向循环；撤退散开线不挂行军粒子。
    if (arrow.style != ArrowStyle.SCATTER) repeat(arrow.flowParticles) { i ->
        val t = ((nowMs.toDouble() / ARROW_PARTICLE_PERIOD_MS) +
            i.toDouble() / arrow.flowParticles) % 1.0
        val p = lerpOffset(pts.first(), pts.last(), t.toFloat())
        drawCircle(Color(ReplayTokens.brandGold).copy(alpha = 0.75f), radius = 2f, center = p)
    }
}

/** 起终点连线（实线 / 虚线共用路径）。 */
private fun pathThrough(pts: List<Offset>): Path = Path().apply {
    pts.forEachIndexed { i, o ->
        if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
    }
}

/** 箭头锋芒：以终点为顶点的两笔短线（口径同力导向图有向边箭头）。 */
private fun DrawScope.arrowHead(from: Offset, to: Offset, color: Color) {
    val delta = to - from
    val len = delta.getDistance()
    if (len < 1f) return
    val angle = atan2(delta.y, delta.x)
    val size = 7.dp.toPx()
    val wingA = Offset(to.x - size * cos(angle - 0.4f), to.y - size * sin(angle - 0.4f))
    val wingB = Offset(to.x - size * cos(angle + 0.4f), to.y - size * sin(angle + 0.4f))
    drawLine(color, wingA, to, strokeWidth = 1.4f, alpha = 0.8f)
    drawLine(color, wingB, to, strokeWidth = 1.4f, alpha = 0.8f)
}

// ══════════════════════════ 棋子 ══════════════════════════

private fun DrawScope.drawPiece(
    visual: PieceVisual,
    proj: ReplayProjection,
    nowMs: Long,
    textPaint: Paint,
) {
    val piece = visual.piece
    val anchor = proj.project(LatLng(piece.lat, piece.lng))
    val lift = (visual.groundHeight * GROUND_LIFT_PX_PER_UNIT).toFloat()
    val base = Offset(anchor.x, anchor.y - lift)

    // 动摇态微颤：0.5° 折成水平小抖幅，按呼吸相位左右晃。
    val jitterX = if (visual.jitterDeg > 0) {
        (JITTER_AMP_DP.dp.toPx() * sin(nowMs / 120.0)).toFloat()
    } else {
        0f
    }
    val center = Offset(base.x + jitterX, base.y)

    val radius = PIECE_BASE_RADIUS_DP.dp.toPx() * visual.scale.toFloat()
    val color = Color(visual.color)
    val opacity = visual.opacity.coerceIn(0f, 1f)

    // 溃散：碎片飘散 + 暗红残影圈，不再画棱锥主体。
    if (visual.isRout) {
        drawRout(visual, center, radius, color)
        return
    }

    // 基座地面淡墨阴影。
    drawCircle(
        Color(ReplaySurface.silkBase).copy(alpha = 0.55f),
        radius = radius * 1.15f,
        center = center,
    )

    // 底部发光圆环（软渲染贴地画在基座位置）。
    drawCircle(
        color.copy(alpha = opacity * 0.9f),
        radius = radius,
        center = center,
        style = Stroke(width = 1.5f, join = StrokeJoin.Round),
    )

    // 三角棱锥（四面体 2D 软投影：尖顶朝上的实心三角）。
    val apex = Offset(center.x, center.y - radius * 1.5f)
    val left = Offset(center.x - radius * 0.8f, center.y)
    val right = Offset(center.x + radius * 0.8f, center.y)
    val pyramid = Path().apply {
        moveTo(apex.x, apex.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(pyramid, color.copy(alpha = opacity * 0.85f))

    // 顶部竖直细光线：长度随 topLightUnits，按呼吸周期明暗起伏。
    val lightLen = if (visual.topLightUnits > 0) {
        (visual.topLightUnits / ReplayConfig.TOP_LIGHT_UNITS * PIECE_TOP_LIGHT_PX).toFloat()
    } else {
        0f
    }
    if (lightLen > 0f) {
        val breath = 0.55f + 0.45f *
            sin(nowMs.toDouble() / visual.breathMs * 2 * PI).toFloat()
        drawLine(
            color = color.copy(alpha = opacity * breath),
            start = apex,
            end = Offset(apex.x, apex.y - lightLen),
            strokeWidth = 1.2f,
        )
    }

    // 选中态：两圈慢转金色虚线环。
    if (visual.selected) {
        val phase = (nowMs.toFloat() / SELECTED_RING_PERIOD_MS * 360f) % 360f
        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), phase = phase)
        val ringStroke = Stroke(width = 1f, join = StrokeJoin.Round, pathEffect = dash)
        drawCircle(
            Color(ReplayTokens.brandGold).copy(alpha = 0.8f),
            radius = radius * 1.45f,
            center = center,
            style = ringStroke,
        )
        drawCircle(
            Color(ReplayTokens.brandGold).copy(alpha = 0.5f),
            radius = radius * 1.7f,
            center = center,
            style = ringStroke,
        )
    }

    // 设伏：棋子已压虚到 0.3，地面另画脉冲红点。
    if (piece.intent == Intent.AMBUSH) {
        val pulse = 0.5f + 0.5f * sin(nowMs / 300.0).toFloat()
        drawCircle(
            Color(ReplayTokens.textAccent).copy(alpha = 0.35f + 0.3f * pulse),
            radius = radius * 0.5f,
            center = center,
        )
    }

    // 名字标注：压在顶光上方，文字画笔由宿主跨帧复用。
    drawIntoCanvas { canvas ->
        textPaint.color = color.copy(alpha = opacity).toArgb()
        canvas.nativeCanvas.drawText(
            piece.name,
            center.x,
            apex.y - lightLen - LABEL_GAP_PX,
            textPaint,
        )
    }
}

/** 溃散碎片：6-8 片碎光按稳定散列方向随 elapsed 向外飘散、淡出；超时后原位留暗红残影圈。 */
private fun DrawScope.drawRout(
    visual: PieceVisual,
    center: Offset,
    radius: Float,
    color: Color,
) {
    if (visual.residualRing) {
        drawCircle(
            Color(ReplayTokens.textAccent).copy(alpha = 0.5f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2f, join = StrokeJoin.Round),
        )
    }
    val shards = visual.routShards ?: return
    // 溃散进度由模型层 residualRing 收口：未超时按稳态展布 / 淡隐；超时碎片隐去，只留残影圈。
    val factor = if (visual.residualRing) 1f else 0.5f
    val spread = 0.4f + 0.6f * factor
    val alpha = 0.7f * (1f - factor)
    shards.forEach { shard ->
        val sp = Offset(
            center.x + shard.offsetX.toFloat() * radius * spread,
            center.y + shard.offsetY.toFloat() * radius * spread,
        )
        drawCircle(color.copy(alpha = alpha), radius = 1.8f, center = sp)
    }
}

// ══════════════════════════ 交战 / 遭遇特效 ══════════════════════════

private fun DrawScope.drawEncounter(
    encounter: EncounterRing,
    proj: ReplayProjection,
    nowMs: Long,
) {
    if (!encounter.active(nowMs)) return
    val o = proj.project(encounter.point)
    val lift = (encounter.groundHeight * GROUND_LIFT_PX_PER_UNIT).toFloat()
    val center = Offset(o.x, o.y - lift)
    val t = encounter.progress(nowMs)
    val radius = ENCOUNTER_RING_RADIUS_DP.dp.toPx() * (0.3f + 0.7f * t)
    drawCircle(
        Color(ReplayTokens.textAccent).copy(alpha = 0.6f * (1f - t)),
        radius = radius,
        center = center,
        style = Stroke(width = 2f, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawClash(clash: ClashEffect, proj: ReplayProjection, nowMs: Long) {
    val o = proj.project(clash.point)
    val lift = (clash.groundHeight * GROUND_LIFT_PX_PER_UNIT).toFloat()
    val center = Offset(o.x, o.y - lift)
    when (clash.stage(nowMs)) {
        // 第一阶段 0-200ms：朱砂冲击环扩散到 120dp。
        ClashStage.RING -> {
            val radius = clash.ringRadiusDp(nowMs).dp.toPx()
            drawCircle(
                Color(ReplayTokens.textAccent).copy(alpha = 0.5f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.5f, join = StrokeJoin.Round),
            )
        }
        // 第二阶段 200-600ms：金 / 蓝两三角互冲两趟 + 3-4 粒火花。
        ClashStage.CHARGE -> {
            val cycle = (nowMs % CHARGE_CYCLE_MS).toFloat() /
                CHARGE_CYCLE_MS * (2f * PI).toFloat()
            val sway = sin(cycle).toFloat() * CHARGE_SWAY_DP.dp.toPx()
            val halfGap = CHARGE_SWAY_DP.dp.toPx()
            val goldPos = Offset(center.x - halfGap + sway, center.y)
            val bluePos = Offset(center.x + halfGap - sway, center.y)
            drawTriangle(goldPos, Color(ReplayTokens.brandGold), facing = 1)
            drawTriangle(bluePos, Color(ReplayTokens.enemyColor()), facing = -1)
            clash.sparks().forEach { spark ->
                val sp = Offset(
                    center.x + spark.offsetX.toFloat() * SPARK_RADIUS_PX,
                    center.y + spark.offsetY.toFloat() * SPARK_RADIUS_PX,
                )
                drawCircle(Color(ReplayTokens.brandGold).copy(alpha = 0.8f), radius = 1.8f, center = sp)
            }
        }
        ClashStage.NONE, ClashStage.DONE -> Unit
    }
}

/** 互冲小三角：facing = 1 朝右，-1 朝左。 */
private fun DrawScope.drawTriangle(center: Offset, color: Color, facing: Int) {
    val wing = 7f * facing
    val path = Path().apply {
        moveTo(center.x + wing, center.y)
        lineTo(center.x - wing * 0.8f, center.y - 6f)
        lineTo(center.x - wing * 0.8f, center.y + 6f)
        close()
    }
    drawPath(path, color)
}

// ══════════════════════════ 小工具 ══════════════════════════

private fun roleColor(role: SideRole): Long = when (role) {
    SideRole.OWN -> ReplayTokens.ownColor()
    SideRole.ENEMY -> ReplayTokens.enemyColor()
    SideRole.ALLY -> ReplayTokens.allyColor()
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** 动摇态水平抖幅（dp）。 */
private const val JITTER_AMP_DP: Float = 2f

/** 火花散布半径（px）。 */
private const val SPARK_RADIUS_PX: Float = 6f

/** 名字标注与顶光末端的竖向间距（px）。 */
private const val LABEL_GAP_PX: Float = 6f

/** 贴地高度 → 屏幕抬升换算系数（px / 世界单位）。 */
private const val GROUND_LIFT_PX_PER_UNIT: Double = 1.0

/** 箭身流粒子循环周期（ms）。 */
private const val ARROW_PARTICLE_PERIOD_MS: Long = 900L

/** 棋子基线半径（dp）。 */
private const val PIECE_BASE_RADIUS_DP: Float = 10f

/** 棋子顶光长度（px）。 */
private const val PIECE_TOP_LIGHT_PX: Float = 18f

/** 选中态金环慢转周期（ms）。 */
private const val SELECTED_RING_PERIOD_MS: Long = 2000L

/** 遭遇光环半径（dp）。 */
private const val ENCOUNTER_RING_RADIUS_DP: Float = 24f

/** 交战互冲循环周期（ms）。 */
private const val CHARGE_CYCLE_MS: Long = 300L

/** 交战互冲摆幅（dp）。 */
private const val CHARGE_SWAY_DP: Float = 8f

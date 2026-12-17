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
 * 出生时序闸口（切片-07 §第一帧加载）：GRID / RISE / FOG 三段实体不现身，只由
 * [drawReplayBirth] 画背景；DROP 段只落棋子（错峰下坠 + 落地涟漪）；READY 后势力面 /
 * 兵锋 / 交战特效才上屏。分层顺序：势力多边形垫底 → 行军兵锋 → 交战 / 遭遇特效 → 棋子压最上层。
 * 颜色只走 [ReplayTokens] / [ReplaySurface] 既有 token，不在本层另写色号。
 */
internal fun DrawScope.drawReplayEntities(
    director: ReplayDirector,
    nowMs: Long,
    textPaint: Paint,
) {
    val birthElapsed = director.birthElapsedMs(nowMs)
    val stage = director.birthStage(nowMs)
    // 出生前段：经纬网 / 隆起 / 沉雾阶段不画任何实体，避免棋子与箭头提前透出。
    if (stage == BirthStage.GRID || stage == BirthStage.RISE || stage == BirthStage.FOG) return

    val armies = director.armies()
    val sectors = director.sectorSurface()
    val anchors = buildList {
        armies.forEach { add(LatLng(it.lat, it.lng)) }
        sectors.forEach { (_, surface) -> surface.forEach { add(LatLng(it.lat, it.lng)) } }
    }
    val proj = ReplayProjection.from(anchors, size.width, size.height)

    // 势力面 / 兵锋 / 交战特效 READY 后上屏；DROP 段只落棋子。
    if (stage == BirthStage.READY) {
        sectors.forEach { (sector, surface) -> drawSector(sector, surface, proj) }
        director.arrows().forEach { drawArrow(it, proj, nowMs) }
        director.encounters.forEach { drawEncounter(it, proj, nowMs) }
        director.clashes.forEach { drawClash(it, proj, nowMs) }
    }

    val visuals = director.visuals()
    visuals.forEachIndexed { index, visual ->
        drawPiece(visual, proj, nowMs, textPaint, birthElapsed, stage, index)
    }
}

// ══════════════════════════ 第一帧出生时序（切片-07 §地形出生） ══════════════════════════

/**
 * 地形出生背景 pass：0-400ms 金色经纬网由暗到亮 → 400-800ms 地形隆起 →
 * 800-1000ms 沉雾落谷 → 1000-1200ms 落子（棋子本体在实体 pass 下坠）→ READY 后空转。
 * 全程无转圈 / 进度条；各段时长常数收口在 [ReplayConfig]。
 */
internal fun DrawScope.drawReplayBirth(director: ReplayDirector, nowMs: Long) {
    val elapsed = director.birthElapsedMs(nowMs)
    when (director.birthStage(nowMs)) {
        BirthStage.GRID -> {
            val t = (elapsed.toFloat() / ReplayConfig.BIRTH_GRID_END_MS).coerceIn(0f, 1f)
            drawBirthGrid(t)
        }
        BirthStage.RISE -> {
            val span = (ReplayConfig.BIRTH_RISE_END_MS - ReplayConfig.BIRTH_GRID_END_MS).toFloat()
            val t = ((elapsed - ReplayConfig.BIRTH_GRID_END_MS).toFloat() / span).coerceIn(0f, 1f)
            drawBirthRise(t)
        }
        BirthStage.FOG -> {
            val span = (ReplayConfig.BIRTH_FOG_END_MS - ReplayConfig.BIRTH_RISE_END_MS).toFloat()
            val t = ((elapsed - ReplayConfig.BIRTH_RISE_END_MS).toFloat() / span).coerceIn(0f, 1f)
            drawBirthFog(t)
        }
        BirthStage.DROP -> drawBirthDropGround()
        BirthStage.READY -> Unit
    }
}

/** 0-400ms：黑底浮金色经纬网格，线从暗到亮，像蚕丝被光照透。 */
private fun DrawScope.drawBirthGrid(progress: Float) {
    val lineColor = Color(ReplayTokens.brandGold).copy(alpha = 0.30f * progress)
    val step = GRID_STEP_DP.dp.toPx()
    var x = step
    while (x < size.width) {
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

/** 400-800ms：地形从网格下方缓缓隆起（平面→丘陵→山脊→河谷），山脊线随抬升显出。 */
private fun DrawScope.drawBirthRise(progress: Float) {
    val eased = 1f - (1f - progress) * (1f - progress)
    val baseY = size.height * (0.86f - 0.16f * eased)
    val ridgeStep = size.width / RIDGE_SEGMENTS
    val terrain = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, baseY)
        for (i in 1..RIDGE_SEGMENTS) {
            val x = ridgeStep * i
            // 定点起伏：正弦叠加出丘陵 / 山脊轮廓，相位固定不随帧跳动。
            val ridge = baseY - RIDGE_AMPLITUDE_DP.dp.toPx() * eased *
                (0.55f + 0.45f * sin(i * 1.7).toFloat())
            lineTo(x, ridge)
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(terrain, Color(ReplaySurface.silkBase).copy(alpha = 0.85f * eased))
    // 山脊受光轮廓：米褐细线，随隆起逐渐显形。
    val ridgeLine = Path().apply {
        moveTo(0f, baseY)
        for (i in 1..RIDGE_SEGMENTS) {
            val x = ridgeStep * i
            val ridge = baseY - RIDGE_AMPLITUDE_DP.dp.toPx() * eased *
                (0.55f + 0.45f * sin(i * 1.7).toFloat())
            lineTo(x, ridge)
        }
    }
    drawPath(
        ridgeLine,
        Color(ReplaySurface.summitBeige).copy(alpha = 0.5f * eased),
        style = Stroke(width = 1f, join = StrokeJoin.Round),
    )
}

/** 800-1000ms：贴地雾气沉入河谷，山顶露出；雾带随进度向底部收拢淡出。 */
private fun DrawScope.drawBirthFog(progress: Float) {
    val eased = progress
    val fogHeight = size.height * (0.42f - 0.18f * eased)
    val fogTop = size.height - fogHeight
    drawRect(
        Color(ReplayTokens.bgPage).copy(alpha = 0.16f * (1f - eased)),
        topLeft = Offset(0f, fogTop),
        size = androidx.compose.ui.geometry.Size(size.width, fogHeight),
    )
}

/** 1000-1200ms：落子段地面微光衬底；涟漪由棋子 pass 在各自落点画 80dp 金环。 */
private fun DrawScope.drawBirthDropGround() {
    drawCircle(
        Color(ReplayTokens.colorGlow).copy(alpha = 0.10f),
        radius = size.minDimension * 0.35f,
        center = Offset(size.width / 2f, size.height * 0.72f),
    )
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
            ReplayConfig.GROUND_LIFT_PX_PER_UNIT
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
        val t = ((nowMs.toDouble() / ReplayConfig.ARROW_PARTICLE_PERIOD_MS) +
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
    birthElapsed: Long,
    stage: BirthStage,
    index: Int,
) {
    val piece = visual.piece
    val anchor = proj.project(LatLng(piece.lat, piece.lng))
    val lift = (visual.groundHeight * ReplayConfig.GROUND_LIFT_PX_PER_UNIT).toFloat()
    val base = Offset(anchor.x, anchor.y - lift)

    // 动摇态微颤：0.5° 折成水平小抖幅，按呼吸相位左右晃。
    val jitterX = if (visual.jitterDeg > 0) {
        (JITTER_AMP_DP.dp.toPx() * sin(nowMs / 120.0)).toFloat()
    } else {
        0f
    }

    // 出生落子：DROP 段棋子从天而降，错峰启动；未到落点的棋子暂不绘制。
    val drop = pieceDrop(birthElapsed, stage, index)
    if (drop.hidden) return
    val ground = Offset(base.x + jitterX, base.y)
    val center = Offset(ground.x, ground.y - drop.offsetPx)

    val radius = ReplayConfig.PIECE_BASE_RADIUS_DP.dp.toPx() * visual.scale.toFloat()
    val color = Color(visual.color)
    val opacity = visual.opacity.coerceIn(0f, 1f)

    // 溃散：碎片飘散 + 暗红残影圈，不再画棱锥主体。
    if (visual.isRout) {
        drawRout(visual, ground, radius, color)
        return
    }

    // 落地金色涟漪：落子震颤扩散一圈 80dp 金环，随后淡出。
    if (drop.rippleAgeMs in 0..ReplayConfig.LANDING_RIPPLE_MS) {
        val rt = drop.rippleAgeMs.toFloat() / ReplayConfig.LANDING_RIPPLE_MS
        drawCircle(
            Color(ReplayTokens.brandGold).copy(alpha = 0.5f * (1f - rt)),
            radius = ReplayConfig.LANDING_RIPPLE_DP.dp.toPx() * rt,
            center = ground,
            style = Stroke(width = 1f, join = StrokeJoin.Round),
        )
    }

    // 基座地面淡墨阴影：圆环投在地面上的淡淡圆影，不随棋子悬浮抬升。
    drawCircle(
        Color(ReplaySurface.silkBase).copy(alpha = 0.55f),
        radius = radius * 1.15f,
        center = ground,
    )

    // 底部发光圆环：1px 粗，浮在地表上方 3 单位；抬升量按贴地高度折算口径取同一系数。
    val ringLiftPx = (ReplayConfig.RING_LIFT_UNITS * ReplayConfig.GROUND_LIFT_PX_PER_UNIT).toFloat()
    val ringCenter = Offset(center.x, center.y - ringLiftPx)
    drawCircle(
        color.copy(alpha = opacity * 0.9f),
        radius = radius,
        center = ringCenter,
        style = Stroke(width = 1f, join = StrokeJoin.Round),
    )

    // 三角棱锥（四面体 2D 软投影：尖顶朝上的实心三角），立在悬浮圆环之上。
    val apex = Offset(ringCenter.x, ringCenter.y - radius * 1.5f)
    val left = Offset(ringCenter.x - radius * 0.8f, ringCenter.y)
    val right = Offset(ringCenter.x + radius * 0.8f, ringCenter.y)
    val pyramid = Path().apply {
        moveTo(apex.x, apex.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(pyramid, color.copy(alpha = opacity * 0.85f))

    // 呼吸相位：常态 1200ms，选中态加快到 400ms（模型层已派生 breathMs）。
    val breath = 0.55f + 0.45f *
        sin(nowMs.toDouble() / visual.breathMs * 2 * PI).toFloat()

    // 棱锥内部微光流动：一粒小光核沿锥体内小幅游走，呼应「半透明自发光、内部有光流动」。
    val flow = Offset(
        ringCenter.x + sin(nowMs / 700.0).toFloat() * radius * 0.3f,
        ringCenter.y - radius * 0.5f,
    )
    drawCircle(color.copy(alpha = opacity * 0.30f * breath), radius = radius * 0.16f, center = flow)

    // 顶部竖直细光线：长度随 topLightUnits，按呼吸周期明暗起伏；选中态变亮一档。
    val lightLen = if (visual.topLightUnits > 0) {
        (visual.topLightUnits / ReplayConfig.TOP_LIGHT_UNITS * ReplayConfig.PIECE_TOP_LIGHT_PX).toFloat()
    } else {
        0f
    }
    if (lightLen > 0f) {
        val lightBoost = if (visual.selected) 1.35f else 1f
        drawLine(
            color = color.copy(alpha = (opacity * breath * lightBoost).coerceAtMost(1f)),
            start = apex,
            end = Offset(apex.x, apex.y - lightLen),
            strokeWidth = 1.2f,
        )
    }

    // 选中态：两圈慢转金色虚线环。
    if (visual.selected) {
        val phase = (nowMs.toFloat() / ReplayConfig.SELECTED_RING_PERIOD_MS * 360f) % 360f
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
            center = ground,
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

/** 落子动画派生：是否未到落点 / 下坠偏移 px / 落地后涟漪已持续毫秒（-1 未落地）。 */
private data class DropAnim(val hidden: Boolean, val offsetPx: Float, val rippleAgeMs: Long)

/** DROP 段错峰下坠；READY 及其余阶段棋子直接落定，无偏移、无涟漪。 */
private fun pieceDrop(
    birthElapsed: Long,
    stage: BirthStage,
    index: Int,
): DropAnim {
    if (stage != BirthStage.DROP) return DropAnim(hidden = false, offsetPx = 0f, rippleAgeMs = -1L)
    val start = ReplayConfig.BIRTH_FOG_END_MS + index * ReplayConfig.DROP_STAGGER_MS
    val local = birthElapsed - start
    if (local < 0) return DropAnim(hidden = true, offsetPx = 0f, rippleAgeMs = -1L)
    val t = (local.toFloat() / ReplayConfig.DROP_DESCEND_MS).coerceIn(0f, 1f)
    val eased = 1f - (1f - t) * (1f - t)
    val offset = (1f - eased) * ReplayConfig.DROP_HEIGHT_PX
    val rippleAge = if (t >= 1f) local - ReplayConfig.DROP_DESCEND_MS else -1L
    return DropAnim(hidden = false, offsetPx = offset, rippleAgeMs = rippleAge)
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
    val elapsed = (visual.routElapsedMs ?: 0L).toFloat()
    val factor = (elapsed / ReplayConfig.ROUT_DURATION_MS).coerceIn(0f, 1f)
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
    val lift = (encounter.groundHeight * ReplayConfig.GROUND_LIFT_PX_PER_UNIT).toFloat()
    val center = Offset(o.x, o.y - lift)
    val t = encounter.progress(nowMs)
    val radius = ReplayConfig.ENCOUNTER_RING_RADIUS_DP.dp.toPx() * (0.3f + 0.7f * t)
    drawCircle(
        Color(ReplayTokens.textAccent).copy(alpha = 0.6f * (1f - t)),
        radius = radius,
        center = center,
        style = Stroke(width = 2f, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawClash(clash: ClashEffect, proj: ReplayProjection, nowMs: Long) {
    val o = proj.project(clash.point)
    val lift = (clash.groundHeight * ReplayConfig.GROUND_LIFT_PX_PER_UNIT).toFloat()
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
            val cycle = (nowMs % ReplayConfig.CHARGE_CYCLE_MS).toFloat() /
                ReplayConfig.CHARGE_CYCLE_MS * (2f * PI).toFloat()
            val sway = sin(cycle).toFloat() * ReplayConfig.CHARGE_SWAY_DP.dp.toPx()
            val halfGap = ReplayConfig.CHARGE_SWAY_DP.dp.toPx()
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

/** 出生经纬网线距（dp）。 */
private const val GRID_STEP_DP: Float = 28f

/** 隆起轮廓分段数（定长循环，不分配集合）。 */
private const val RIDGE_SEGMENTS: Int = 12

/** 隆起山脊起伏幅度（dp）。 */
private const val RIDGE_AMPLITUDE_DP: Float = 22f

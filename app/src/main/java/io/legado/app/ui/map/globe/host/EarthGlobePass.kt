package io.legado.app.ui.map.globe.host

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.GlobeSpecSurface
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.Sun
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import io.legado.app.ui.map.globe.replay.FactionPalette
import io.legado.app.ui.map.globe.replay.route.GlobeRiver
import io.legado.app.ui.map.globe.render.FieldGlowOverlay
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.globe.terrain.GlobeContour
import io.legado.app.ui.map.globe.terrain.TerrainSource
import kotlin.math.abs
import kotlin.math.min

/**
 * 地球仪态 pass（D45 从 [GlobeScreenHost] 下沉）：散点星场、大气辉光、昼夜球壳、势力色块、大圆路线、河流 / 等高线、城池光针、地名标签、云层壳、日盘、分野脉冲 overlay。
 *
 * 绘制发生在宿主 [GlobeCanvas] 既有 Canvas 的 [DrawScope] 内；画笔 [labelPaint] 所有权留宿主传入，本 pass 不重建 Paint，避免标签字号 / 颜色串台。星空 pass 仍由 [SkyCanvasRenderer] 在本 pass 之前绘制，不在本文件内。
 *
 * 图层开关：每个图元入口先判 [FrameSnapshot.layerMask] 对应位；关闭的层整段跳过绘制，零 draw call（不画透明填充）。河流 / 等高线 / 卫星底图数据兜底为空，矢量 / 纹理插口见 [FrameSnapshot.rivers] / [FrameSnapshot.contours] 字段注释。
 */
internal fun EarthGlobePass(
    scope: DrawScope,
    host: GlobeHostController,
    snapshot: FrameSnapshot,
    viewport: Pair<Float, Float>,
    labelPaint: Paint,
    density: Float,
    /** R14 关 3D：为真时跳过依赖球面法线的辉光 / 光针挤出件；平面投影与标签保留。 */
    threeDDisabled: Boolean,
    /** R14 关粒子：为真时跳过路线流动金粒子；路线连线与箭头锋芒保留。 */
    noParticle: Boolean,
) = with(scope) {
    val (w, h) = viewport
    val radiusPx = min(w, h) * 0.32f
    val proj = projOf(host, w, h)

    // 绢帛暗底（墨色 token 压底 + 程序化经纬噪点），星空浮在其上。
    with(MapSilkWeave) { drawDarkSilkBase() }

    // 程序化星空：固定不动，地球在里面自转（切片 19）。
    val stars = host.controller.scene.starField.stars
    stars.forEach { star ->
        val p = proj.project(star.direction)
        if (p.depth > 0f) {
            val starColor = if (star.gold) Color(GlobeTokens.brandGold) else Color(GlobeTokens.bgPage)
            drawCircle(color = starColor.copy(alpha = star.brightness), radius = star.sizePx, center = Offset(p.x, p.y))
        }
    }

    val center = Offset(w / 2f, h / 2f)

    // 大气外圈辉光：位门读快照 layerMask 的 ATMOSPHERE 位（真源在图层开关，apply 投影进快照）；关时整层跳过、不画晕。边界：本块是大气层，与末尾分野脉冲 overlay（FieldGlowOverlay）互不相干，关大气不影响战役脉冲。
    // 关 3D 时一并跳过：外圈辉光是球面隆起光晕，静态降级面不再挂出。
    if (!threeDDisabled && snapshot.layerOn(MapLayer.ATMOSPHERE)) {
        drawCircle(color = Color(GlobeTokens.colorGlow), radius = radiusPx * 1.06f, center = center, alpha = GlobeConfig.ATMOS_GLOW_ALPHA)
    }

    // 昼夜球壳：逐格采样 Sun 内核（夜半球 0.15 亮度 + 偏蓝，晨昏 5° smoothstep 过渡，日出侧暖橙 / 日落侧蓝紫）。底色兜底为深海蓝；卫星底图层打开时改取程序化覆盖色，真实 Blue Marble / landcover / 高程 PNG 插口见 [FrameSnapshot] 字段注释。
    drawDayNightShell(proj, snapshot, center, radiusPx, snapshot.layerOn(MapLayer.SATELLITE))

    // 势力色块（疆域层）：贴球壳半透明多边形（己方金 / 敌方石青 / 盟友铜 / 中立灰褐）。
    // 投影结果与 Path 按「势力数据 id + 姿态签名（画幅 / 半径 / 偏航 / 俯仰）」缓存；姿态不动则整份复用，
    // 姿态变化才重算。缓存 Path 与瞬态折线路径分属不同实例，避免复用污染。
    if (snapshot.layerOn(MapLayer.POWER)) {
        val powers = snapshot.powerLayer.powers
        val rotator = host.controller.scene.rotator
        val powerKey = powers.joinToString(",") { it.id } + "|$w|$h|$radiusPx|${rotator.yawDeg}|${rotator.pitchDeg}"
        if (PowerBlockCache.key != powerKey) {
            PowerBlockCache.key = powerKey
            PowerBlockCache.corners = powers.map { p ->
                p.pts.map { (lat, lng) -> proj.project(Geo.direction(lat, lng)) }
            }
            // 路径数对齐势力数；已有实例复用，不足才补建，不每帧 new Path。
            while (PowerBlockCache.paths.size < powers.size) PowerBlockCache.paths.add(Path())
            while (PowerBlockCache.paths.size > powers.size) PowerBlockCache.paths.removeAt(PowerBlockCache.paths.size - 1)
        }
        powers.forEachIndexed { idx, power ->
            val corners = PowerBlockCache.corners[idx]
            if (corners.all { it.visible }) {
                val path = PowerBlockCache.paths[idx]
                path.reset()
                corners.forEachIndexed { i, c -> if (i == 0) path.moveTo(c.x, c.y) else path.lineTo(c.x, c.y) }
                path.close()
                val (r, g, b) = FactionPalette.channels(power.colorHex)
                drawPath(path, Color(r, g, b).copy(alpha = power.alpha()))
            }
        }
    }

    // 大圆行军路线层：高圆弧采样连线 + 锋芒 + 流动金粒子。
    val route = snapshot.route
    if (snapshot.layerOn(MapLayer.ROUTE) && route != null) {
        val worldRadius = GlobeConfig.RADIUS.toDouble()
        // 采样几何只随路线数据与世界半径变化，路线不变时复用缓存；投影坐标写回复用缓冲，帧内覆盖。
        if (RouteSampleCache.routeId != route.id || RouteSampleCache.radius != worldRadius) {
            RouteSampleCache.routeId = route.id
            RouteSampleCache.radius = worldRadius
            RouteSampleCache.points = route.sampledPoints(worldRadius)
        }
        val sampled = RouteSampleCache.points
        while (RouteSampleCache.projected.size < sampled.size) RouteSampleCache.projected.add(ProjectedPoint(0f, 0f, 0f, false))
        sampled.forEachIndexed { i, v -> RouteSampleCache.projected[i] = proj.project(v) }
        val projected = RouteSampleCache.projected
        val (rr, gg, bb) = FactionPalette.channels(route.colorHex)
        val routeColor = Color(rr, gg, bb)
        if (sampled.size >= 2) {
            routePath.reset()
            for (i in 0 until sampled.size) {
                val p = projected[i]
                if (i == 0) routePath.moveTo(p.x, p.y) else routePath.lineTo(p.x, p.y)
            }
            drawPath(routePath, routeColor.copy(alpha = 0.85f), style = Stroke(width = 2.5f, join = StrokeJoin.Round))
        }
        // 箭头锋芒：落在当前进度处。
        val head = route.arrowHead(snapshot.routeProgress, worldRadius)
        val headP = proj.project(head.position)
        if (headP.visible) { drawCircle(routeColor, radius = 4.5f, center = Offset(headP.x, headP.y)) }
        // 路线流动粒子；关粒子偏好下整段跳过，路线连线与箭头锋芒不受影响。
        if (!noParticle) {
            route.particles(worldRadius).forEach { particle ->
                val pp = proj.project(particle)
                if (pp.visible) {
                    drawCircle(Color(GlobeTokens.brandGold).copy(alpha = 0.7f), radius = 2f, center = Offset(pp.x, pp.y))
                }
            }
        }
    }

    // 河流层：兜底空列表（Natural Earth 河流矢量插口见 FrameSnapshot.rivers）；开关关闭时整块不进入，零绘制。
    if (snapshot.layerOn(MapLayer.RIVER)) { snapshot.rivers.forEach { river -> drawRiver(proj, river) } }

    // 等高线层：兜底空列表（SRTM 高程 PNG / 等值线矢量插口见 FrameSnapshot.contours）。
    if (snapshot.layerOn(MapLayer.CONTOUR)) { snapshot.contours.forEach { contour -> drawContour(proj, contour) } }

    // 城池光针层：沿法线穿出球面 + 顶部金点（切片 18）。关 3D 时跳过法线挤出针身，只留地名标签平面标注。
    if (!threeDDisabled && snapshot.layerOn(MapLayer.CITY)) {
        snapshot.markers.forEach { marker ->
            val base = proj.project(marker.needleBase(GlobeConfig.RADIUS.toDouble()))
            val tip = proj.project(marker.needleTip(GlobeConfig.RADIUS.toDouble()))
            if (base.visible && tip.visible) {
                drawLine(Color(GlobeTokens.brandGold).copy(alpha = 0.9f), start = Offset(base.x, base.y), end = Offset(tip.x, tip.y), strokeWidth = 1.6f)
                drawCircle(Color(GlobeTokens.brandGold), radius = GlobeConfig.NEEDLE_TOP_DOT_RADIUS, center = Offset(tip.x, tip.y))
            }
        }
    }

    // 道相图元（N-020）：回归线 / 直射点 / 五方锚点 / 物候线并入本 pass 既有画线通道。
    // 放在地名标签之前、城池光针之后：线压在球面上，标签仍压在最上层，不打乱既有层级。
    // cosmo 为 null 时内部直接 return，一行不画（零残留，切回地相一像素不差）。
    // 档位随帧传入：L1 隐锚点、L2 隐物候线、L4 光晕单层，降级必须在像素上可见。
    CosmoLayerMount.draw(this, proj, snapshot, host.cosmoDegrade.level)

    // 地名标签层：分级淡出，都城恒显（切片 19）；与光针同属城池层。
    if (snapshot.layerOn(MapLayer.CITY)) {
        snapshot.visibleLabels.forEach { (place, fade) ->
            val p = proj.project(Geo.direction(place.lat, place.lng))
            if (p.visible && fade > 0f) {
                labelPaint.alpha = (fade * 235).toInt()
                labelPaint.color = (GlobeTokens.bgPage and 0xFFFFFFFFL).toInt()
                drawContext.canvas.nativeCanvas.drawText(place.name, p.x, p.y - 8f, labelPaint)
            }
        }
    }

    // 云层壳：位门读快照 layerMask 的 CLOUD 位；关时薄环整层跳过。独立 0.9 倍速自转由 scene 状态推进，不随画不画停。
    if (snapshot.layerOn(MapLayer.CLOUD)) {
        drawCircle(Color(GlobeTokens.bgPage).copy(alpha = GlobeConfig.CLOUD_OPACITY * 0.25f), radius = radiusPx * 1.012f, center = center, style = Stroke(width = 6f))
    }

    // 太阳方向指示：金盘方位随 UTC 走，画在投影方向边缘。
    val sunP = proj.project(snapshot.sunDir)
    if (sunP.depth > 0f) {
        drawCircle(Color(GlobeTokens.brandGold).copy(alpha = 0.55f), radius = GlobeConfig.SUN_DISC_DIAMETER, center = Offset(sunP.x, sunP.y))
    }

    // 地球侧分野脉冲 overlay（§十一.1）：一行调用，几何 / 呼吸全在覆盖层内。
    FieldGlowOverlay.draw(
        drawContext.canvas.nativeCanvas,
        SkyCanvasRenderer.fieldRegion(),
        SkyCanvasRenderer.fieldPulseStartMs(),
        System.currentTimeMillis(),
        w, h, density,
        labelPaint,
    )
}

/** 按门面当前姿态构造投影；独立成函数便于单测与双击飞行复用。 */
private fun projOf(host: GlobeHostController, w: Float, h: Float): GlobeProjection {
    val rotator = host.controller.scene.rotator
    return GlobeProjection(viewportWidth = w, viewportHeight = h, radiusPx = min(w, h) * 0.32f, yawDeg = rotator.yawDeg, pitchDeg = rotator.pitchDeg)
}

/**
 * 昼夜球壳栅格：圆盘内接 [DAY_NIGHT_GRID]×[DAY_NIGHT_GRID] 单元，每格反投影取模型法线，交 [Sun] 内核算日照系数 / 夜侧亮度 / 晨昏侧别。不在底色上叠半透明黑圆（那是画透明，关不掉也压不住昼夜分界），逐格着色才是真上屏。
 *
 * 每帧不新建列表 / 位图：格心坐标与法线都是局部标量，Color 为值类；地形兜底源持文件级单例。
 */
private fun DrawScope.drawDayNightShell(
    proj: GlobeProjection, snapshot: FrameSnapshot, center: Offset, radiusPx: Float, satelliteOn: Boolean,
) {
    val sunDir = snapshot.sunDir
    val cell = radiusPx * 2f / DAY_NIGHT_GRID
    for (gy in 0 until DAY_NIGHT_GRID) {
        for (gx in 0 until DAY_NIGHT_GRID) {
            val px = center.x - radiusPx + cell * (gx + 0.5f)
            val py = center.y - radiusPx + cell * (gy + 0.5f)
            val normal = proj.unproject(px, py) ?: continue
            val day = Sun.dayFactor(normal, sunDir)
            val bright = Sun.nightBrightness(day)
            val side = Sun.terminatorSide(normal, sunDir)
            val baseRgb = if (satelliteOn) fallbackTerrain.coverRgb(normal) else GlobeSpecSurface.OCEAN_DEEP
            drawRect(color = shadeTerminator(baseRgb, bright, side, day), topLeft = Offset(px - cell / 2f, py - cell / 2f), size = Size(cell * 1.02f, cell * 1.02f))
        }
    }
}

/** 程序化覆盖色兜底（TerrainSource fbm band；真实 landcover PNG 插口见快照字段注释）。 */
private fun TerrainSource.coverRgb(normal: Vec3): Int {
    val (lat, lng) = Geo.latLng(normal)
    return coverType(lat, lng).hex
}

/**
 * 底色 × 夜侧亮度，叠夜偏蓝与晨昏带侧色。
 * @param bright [Sun.nightBrightness]：夜侧 0.15、昼侧 1
 * @param side [Sun.terminatorSide]：+1 日出暖橙，-1 日落蓝紫，0 不在晨昏带
 * @param day 日照系数 0（夜）→ 1（昼），用于夜蓝压幅与晨昏带淡出
 */
private fun shadeTerminator(baseRgb: Int, bright: Float, side: Int, day: Float): Color {
    var r = ((baseRgb ushr 16) and 0xFF) * bright
    var g = ((baseRgb ushr 8) and 0xFF) * bright
    var b = (baseRgb and 0xFF) * bright
    // 暗半球偏蓝（切片 19：夜侧降到 0.15 亮度 + 偏蓝）；昼侧 day≈1，压幅≈0。
    val nightBlue = (1f - day) * NIGHT_BLUE_MIX
    b = b * (1f - nightBlue) + NIGHT_BLUE_B * nightBlue
    if (side != 0) {
        // 晨昏带混合：带心（day≈0.5）最强，向昼 / 夜两侧淡出；带外 day≈0/1，mix≈0。
        val mix = (1f - abs(2f * day - 1f)).coerceIn(0f, 1f) * TERMINATOR_TINT_ALPHA
        val (tr, tg, tb) = if (side > 0) WARM_ORANGE else BLUE_VIOLET
        r = r * (1f - mix) + tr * mix
        g = g * (1f - mix) + tg * mix
        b = b * (1f - mix) + tb * mix
    }
    return Color(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
}

/** 球面折线通用绘制：背面段断开不连线；点不足两段直接返回（零绘制）。 */
private fun DrawScope.drawGeoPolyline(
    proj: GlobeProjection, pts: List<Vec3>, color: Color, width: Float,
) {
    if (pts.size < 2) return
    geoPolylinePath.reset()
    var started = false
    pts.forEach { v ->
        val p = proj.project(v)
        if (!p.visible) { started = false; return@forEach }
        if (!started) { geoPolylinePath.moveTo(p.x, p.y); started = true } else { geoPolylinePath.lineTo(p.x, p.y) }
    }
    drawPath(geoPolylinePath, color, style = Stroke(width = width, join = StrokeJoin.Round))
}

/** 河流折线：液态金线兜底色取水域蓝；采样数与路线同口径。 */
private fun DrawScope.drawRiver(proj: GlobeProjection, river: GlobeRiver) {
    if (!river.isValid()) return
    val pts = river.sampledPoints(GlobeConfig.RADIUS.toDouble(), RIVER_SAMPLES_PER_SEG)
    drawGeoPolyline(proj, pts, Color(GlobeSpecSurface.WATER).copy(alpha = RIVER_ALPHA), RIVER_WIDTH)
}

/** 等高线折线：低饱和细线；高程带颜色后续随高程 PNG 插口细化。 */
private fun DrawScope.drawContour(proj: GlobeProjection, contour: GlobeContour) {
    if (!contour.isValid()) return
    val pts = contour.directions().map { it * GlobeConfig.RADIUS }
    drawGeoPolyline(proj, pts, Color(GlobeTokens.textSecondary).copy(alpha = CONTOUR_ALPHA), CONTOUR_WIDTH)
}

/** 地形兜底源文件级单例：每帧不重建，覆盖 / 高程采样复用同一套 fbm 种子。 */
private val fallbackTerrain = TerrainSource()

/** 瞬态路线路径：帧内 reset 重建；与势力色块缓存路径、河流 / 等高线折线路径分属不同实例。 */
private val routePath = Path()

/** 瞬态折线路径：河流 / 等高线逐线复用，画完即弃；不与任何缓存路径混用。 */
private val geoPolylinePath = Path()

/** 势力色块缓存：角点投影 + 持久 Path；按「势力数据 id + 姿态签名」整体失效。 */
private object PowerBlockCache {
    var key: String = ""
    var corners: List<List<ProjectedPoint>> = emptyList()
    val paths = ArrayList<Path>()
}

/** 路线采样几何缓存：路线 id / 世界半径不变时复用细分点；投影结果缓冲帧间复用，尾部多余下标不参与连线。 */
private object RouteSampleCache {
    var routeId: String = ""
    var radius: Double = 0.0
    var points: List<Vec3> = emptyList()
    val projected = ArrayList<ProjectedPoint>()
}

// ───────────────────── 昼夜 / 晨昏视觉常量（口径见 GlobeConfig，色值对齐切片 19）─────────────────────

/** 昼夜球壳栅格每边单元数；圆盘内单元 ≈ π/4 × 格数²，账本按实测计数。 */
private const val DAY_NIGHT_GRID: Int = 18

/** 夜侧偏蓝压幅 0.22；夜蓝基准分量 B=0x9E。 */
private const val NIGHT_BLUE_MIX: Float = 0.22f
private const val NIGHT_BLUE_B: Float = 0x9E.toFloat()

/** 晨昏带侧色混合上限 0.35：微光压面，不盖过底色。 */
private const val TERMINATOR_TINT_ALPHA: Float = 0.35f

/** 日出侧暖橙（切片 19：东侧日出橙光）。 */
private val WARM_ORANGE = Triple(0xE8, 0x9A, 0x55)

/** 日落侧蓝紫（切片 19：西侧日落蓝紫）。 */
private val BLUE_VIOLET = Triple(0x6B, 0x5C, 0xA8)

/** 河流每段大圆采样数，与路线 ARC_SAMPLES_PER_SEG 同量级。 */
private const val RIVER_SAMPLES_PER_SEG: Int = 10
private const val RIVER_WIDTH: Float = 2f
private const val RIVER_ALPHA: Float = 0.85f

private const val CONTOUR_WIDTH: Float = 1f
private const val CONTOUR_ALPHA: Float = 0.5f

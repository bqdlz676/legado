package io.legado.app.ui.map.globe.host

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.GlobeSpecSurface
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.DayNightLighting
import io.legado.app.ui.map.globe.astro.Sun
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import io.legado.app.ui.map.globe.replay.FactionPalette
import io.legado.app.ui.map.globe.replay.power.PowerPolygon
import io.legado.app.ui.map.globe.render.FieldGlowOverlay
import io.legado.app.ui.map.globe.replay.route.GlobeRoute
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.globe.terrain.LandCoverSampler
import io.legado.app.ui.map.terrain.contract.terrainCoverAlpha
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 地球仪态 pass（D45 从 [GlobeScreenHost] 下沉）：散点星场、大气辉光、海洋球壳、
 * 势力色块、大圆路线、城池光针、地名标签、云层壳、日盘、分野脉冲 overlay。
 *
 * 绘制发生在宿主 [GlobeCanvas] 既有 Canvas 的 [DrawScope] 内；画笔 [labelPaint]
 * 所有权留宿主传入，本 pass 不重建 Paint，避免标签字号 / 颜色串台。
 * 星空 pass 仍由 [SkyCanvasRenderer] 在本 pass 之前绘制，不在本文件内。
 */
internal fun EarthGlobePass(
    scope: DrawScope,
    host: GlobeHostController,
    snapshot: FrameSnapshot,
    viewport: Pair<Float, Float>,
    labelPaint: Paint,
    density: Float,
) = with(scope) {
    val (w, h) = viewport
    val radiusPx = min(w, h) * 0.32f
    val proj = projOf(host, w, h)
    // 性能：每帧只分配一个 4 float 复用缓冲，供覆盖叠层 / 势力边界 / 路线采样做零对象投影。
    val projOut = FloatArray(4)

    // 绢帛暗底（墨色 token 压底 + 程序化经纬噪点），星空浮在其上。
    // 成员扩展：分发接收者 MapSilkWeave 隐式化（with），扩展接收者为外层 DrawScope。
    with(MapSilkWeave) {
        drawDarkSilkBase()
    }

    // 程序化星空：固定不动，地球在里面自转（切片 19）。
    // 性能：900 颗星逐颗调 GlobeProjection.project 会每帧 new 2700+ 个 Vec3/ProjectedPoint，
    // 再走 900 次 Compose drawCircle；这里改为同式零分配内联投影 + android.graphics.Paint 直绘，
    // 贴图数学与 project 逐式一致（normalize → tiltAroundX → rotateY → rotateX → 正交投影）。
    val stars = host.controller.scene.starField.stars
    if (stars.isNotEmpty()) {
        val rot = host.controller.scene.rotator
        val tiltRad = GlobeConfig.AXIAL_TILT_DEG * Geo.DEG2RAD
        val yawRad = rot.yawDeg * Geo.DEG2RAD
        val pitchRad = rot.pitchDeg * Geo.DEG2RAD
        val cTilt = cos(tiltRad)
        val sTilt = sin(tiltRad)
        val cYaw = cos(yawRad)
        val sYaw = sin(yawRad)
        val cPitch = cos(pitchRad)
        val sPitch = sin(pitchRad)
        val halfW = w / 2f
        val halfH = h / 2f
        val goldArgb = (GlobeTokens.brandGold and 0xFFFFFFFFL).toInt()
        val paperArgb = (GlobeTokens.bgPage and 0xFFFFFFFFL).toInt()
        val starCanvas = drawContext.canvas.nativeCanvas
        val starPaint = starFieldPaint
        for (star in stars) {
            val d = star.direction
            val len = sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
            val nx = if (len < 1e-12) 0.0 else d.x / len
            val ny = if (len < 1e-12) 0.0 else d.y / len
            val nz = if (len < 1e-12) 0.0 else d.z / len
            val ty = ny * cTilt - nz * sTilt
            val tz = ny * sTilt + nz * cTilt
            val yx = nx * cYaw + tz * sYaw
            val yz = -nx * sYaw + tz * cYaw
            val py = ty * cPitch - yz * sPitch
            val pz = ty * sPitch + yz * cPitch
            if (pz > 0.0) {
                starPaint.color = if (star.gold) goldArgb else paperArgb
                starPaint.alpha = (star.brightness * 255f).roundToInt().coerceIn(0, 255)
                starCanvas.drawCircle(
                    halfW + (yx * radiusPx).toFloat(),
                    halfH - (py * radiusPx).toFloat(),
                    star.sizePx,
                    starPaint,
                )
            }
        }
    }

    val center = Offset(w / 2f, h / 2f)

    // 外圈极淡辉光（大气外圈，透明度 0.08 口径）。
    drawCircle(
        color = Color(GlobeTokens.colorGlow),
        radius = radiusPx * 1.06f,
        center = center,
        alpha = GlobeConfig.ATMOS_GLOW_ALPHA,
    )
    // 海洋球壳：深蓝底色。
    drawCircle(
        color = surfaceColor(GlobeSpecSurface.OCEAN_DEEP),
        radius = radiusPx,
        center = center,
    )

    // 地表覆盖兜底叠层（切片-17 / 审计 17-3、17-5）：覆盖图栅格（缺件回退 fbm）逐格取覆盖色，
    // terrainCoverAlpha 按归一化高程 / 纬度压叠层透明度；雪线 / 冰盖 / 水体规则由分类器收口。
    // 性能：格点方向 / 颜色 / alpha 只依赖固定经纬网格与 landCoverPixels，与相机姿态无关；
    // 首次按像素数组引用预计算成单元格表缓存，此后每帧只做一次投影 + drawCircle，
    // 不再每帧重跑 225 次采样、方向三角计算、Color/Triple 分配。
    val coverPixels = host.landCoverPixels
    if (!coverCacheReady || coverCachePixels !== coverPixels) {
        val coverSampler = LandCoverSampler(coverPixels)
        val cells = ArrayList<CoverCell>()
        for (lat in -60..60 step COVER_GRID_STEP) {
            for (lng in -180..180 step COVER_GRID_STEP) {
                val coverSample = coverSampler.sample(lat.toDouble(), lng.toDouble())
                val eNorm = (coverSample.elevationMeters / 6500.0).coerceIn(0.0, 1.0).toFloat()
                val latNorm = (abs(lat) / 90.0).toFloat()
                val coverAlpha = terrainCoverAlpha(eNorm, latNorm)
                if (coverAlpha <= 0f) continue
                val (cr, cg, cb) = surfaceChannels(coverSample.colorRgb)
                cells.add(
                    CoverCell(
                        dir = Geo.direction(lat.toDouble(), lng.toDouble()),
                        color = Color(cr, cg, cb).copy(alpha = coverAlpha),
                    ),
                )
            }
        }
        coverCells = cells
        coverCachePixels = coverPixels
        coverCacheReady = true
    }
    for (i in coverCells.indices) {
        val cell = coverCells[i]
        proj.projectInto(cell.dir, projOut)
        if (projOut[3] <= 0f) continue
        // 昼夜光照（切片 19）：按法线 · 太阳方向余弦压暗半球并往冷蓝偏；
        // 纯数学在 [DayNightLighting]，每帧按当前 sunDir 现算，基准色仍走缓存栅格。
        val cosZenith = Sun.dot(cell.dir, snapshot.sunDir)
        val dim = DayNightLighting.nightDimFactor(cosZenith)
        val tint = DayNightLighting.nightTint(cosZenith)
        val litColor = Color(
            red = (cell.color.red * dim * tint.first).coerceIn(0f, 1f),
            green = (cell.color.green * dim * tint.second).coerceIn(0f, 1f),
            blue = (cell.color.blue * dim * tint.third).coerceIn(0f, 1f),
            alpha = cell.color.alpha,
        )
        drawCircle(
            litColor,
            radius = radiusPx * COVER_DOT_RADIUS,
            center = Offset(projOut[0], projOut[1]),
        )
    }

    // 势力色块：贴球壳半透明多边形（己方金 / 敌方石青 / 盟友铜 / 中立灰褐）。
    // 性能：多边形顶点经纬度固定，方向向量按 powers 列表实例同一性缓存；
    // 每帧边投影边填 Path，遇背面角点即止（放弃该多边形，与原 all{visible} 判定等价），
    // 不再每帧为每个角点 new Geo.direction Vec3 并先落一张 corners 中间表。
    val powers = snapshot.powerLayer.powers
    if (cachedPowerList !== powers) {
        cachedPowerList = powers
        cachedPowerDirs = powers.map { p -> p.pts.map { (lat, lng) -> Geo.direction(lat, lng) } }
        // 色块填充色只由 colorHex / relation 决定：随顶点方向一起按列表实例缓存，免每帧 Triple/Color 分配。
        cachedPowerColors = powers.map { p ->
            val (r, g, b) = FactionPalette.channels(p.colorHex)
            Color(r, g, b).copy(alpha = p.alpha())
        }
    }
    for (pi in powers.indices) {
        val dirs = cachedPowerDirs[pi]
        if (dirs.isEmpty()) continue
        val path = Path()
        var allVisible = true
        for (i in dirs.indices) {
            proj.projectInto(dirs[i], projOut)
            if (projOut[3] <= 0f) { allVisible = false; break }
            if (i == 0) path.moveTo(projOut[0], projOut[1]) else path.lineTo(projOut[0], projOut[1])
        }
        if (allVisible) {
            path.close()
            drawPath(path, cachedPowerColors[pi])
        }
    }

    // 大圆行军路线：高圆弧采样连线 + 锋芒 + 流动金粒子。
    // 性能：采样点 / 粒子只跟 route 实例与球半径有关，跨帧缓存（同一实例不重算大圆插值）；
    // 连线改为边投影边填 Path，不再先 map 出一张 ProjectedPoint 中间表。
    val route = snapshot.route
    if (route != null) {
        val worldRadius = GlobeConfig.RADIUS.toDouble()
        if (cachedRoute !== route || cachedRouteRadius != worldRadius) {
            cachedRoute = route
            cachedRouteRadius = worldRadius
            cachedRouteSamples = route.sampledPoints(worldRadius)
            cachedRouteParticles = route.particles(worldRadius)
            val (rr, gg, bb) = FactionPalette.channels(route.colorHex)
            cachedRouteColor = Color(rr, gg, bb)
        }
        val sampled = cachedRouteSamples
        val routeColor = cachedRouteColor
        if (sampled.size >= 2) {
            val path = Path()
            sampled.forEachIndexed { i, dir ->
                proj.projectInto(dir, projOut)
                if (i == 0) path.moveTo(projOut[0], projOut[1]) else path.lineTo(projOut[0], projOut[1])
            }
            drawPath(
                path,
                routeColor.copy(alpha = 0.85f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 2.5f,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
        }
        // 箭头锋芒：落在当前进度处。
        val head = route.arrowHead(snapshot.routeProgress, worldRadius)
        val headP = proj.project(head.position)
        if (headP.visible) {
            drawCircle(routeColor, radius = 4.5f, center = Offset(headP.x, headP.y))
        }
        // 路线流动粒子（缓存的同一份位置表）。
        cachedRouteParticles.forEach { particle ->
            proj.projectInto(particle, projOut)
            if (projOut[3] > 0f) {
                drawCircle(
                    Color(GlobeTokens.brandGold).copy(alpha = 0.7f),
                    radius = 2f,
                    center = Offset(projOut[0], projOut[1]),
                )
            }
        }
    }

    // 城池光针：沿法线穿出球面 + 顶部金点（切片 18）。
    snapshot.markers.forEach { marker ->
        val base = proj.project(marker.needleBase(GlobeConfig.RADIUS.toDouble()))
        val tip = proj.project(
            marker.needleTip(GlobeConfig.RADIUS.toDouble()),
        )
        if (base.visible && tip.visible) {
            drawLine(
                Color(GlobeTokens.brandGold).copy(alpha = 0.9f),
                start = Offset(base.x, base.y),
                end = Offset(tip.x, tip.y),
                strokeWidth = 1.6f,
            )
            drawCircle(
                Color(GlobeTokens.brandGold),
                radius = GlobeConfig.NEEDLE_TOP_DOT_RADIUS,
                center = Offset(tip.x, tip.y),
            )
        }
    }

    // 道相图元（N-020）：回归线 / 直射点 / 五方锚点 / 物候线并入本 pass 既有画线通道。
    // 放在地名标签之前、城池光针之后：线压在球面上，标签仍压在最上层，不打乱既有层级。
    // cosmo 为 null 时内部直接 return，一行不画（零残留，切回地相一像素不差）。
    // 档位随帧传入：L1 隐锚点、L2 隐物候线、L4 光晕单层，降级必须在像素上可见。
    CosmoLayerMount.draw(this, proj, snapshot, host.cosmoDegrade.level)

    // 地名标签：分级淡出，都城恒显（切片 19）。20-8：全部地名合并进一张 atlas 纹理，
    // 每帧只做 drawBitmap 贴图，不再逐条 drawText；标签位置 / 锚点 / 透明度口径与原来逐条一致。
    snapshot.visibleLabels.forEach { (place, fade) ->
        val p = proj.project(Geo.direction(place.lat, place.lng))
        if (p.visible && fade > 0f) {
            labelPaint.color = (GlobeTokens.bgPage and 0xFFFFFFFFL).toInt()
            GlobeLabelAtlas.draw(
                drawContext.canvas.nativeCanvas,
                place.name,
                p.x,
                p.y - 8f,
                labelPaint,
                (fade * 235).toInt(),
            )
        }
    }

    // 云层壳：极淡白环，独立 0.9 倍速旋转由门面状态推进，这里只画兜底薄壳。
    drawCircle(
        Color(GlobeTokens.bgPage).copy(alpha = GlobeConfig.CLOUD_OPACITY * 0.25f),
        radius = radiusPx * 1.012f,
        center = center,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f),
    )

    // 太阳方向指示：金盘方位随 UTC 走，画在投影方向边缘。
    val sunP = proj.project(snapshot.sunDir)
    if (sunP.depth > 0f) {
        drawCircle(
            Color(GlobeTokens.brandGold).copy(alpha = 0.55f),
            radius = GlobeConfig.SUN_DISC_DIAMETER,
            center = Offset(sunP.x, sunP.y),
        )
    }

    // 地球侧分野脉冲 overlay（§十一.1）：一行调用，几何 / 呼吸全在覆盖层内。
    FieldGlowOverlay.draw(
        drawContext.canvas.nativeCanvas,
        SkyCanvasRenderer.fieldRegion(),
        SkyCanvasRenderer.fieldPulseStartMs(),
        System.currentTimeMillis(),
        w,
        h,
        density,
        labelPaint,
    )
}

/** 按门面当前姿态构造投影；独立成函数便于单测与双击飞行复用。 */
private fun projOf(host: GlobeHostController, w: Float, h: Float): GlobeProjection {
    val rotator = host.controller.scene.rotator
    return GlobeProjection(
        viewportWidth = w,
        viewportHeight = h,
        radiusPx = min(w, h) * 0.32f,
        yawDeg = rotator.yawDeg,
        pitchDeg = rotator.pitchDeg,
    )
}

/** 势力多边形顶点方向缓存：按 powers 列表实例同一性，列表换了即重建；只在 UI 线程本 pass 内用。 */
private var cachedPowerList: List<PowerPolygon>? = null
private var cachedPowerDirs: List<List<Vec3>> = emptyList()
private var cachedPowerColors: List<Color> = emptyList()

/** 覆盖叠层单元格：固定经纬格点的球面方向 + 预混好 alpha 的填充色（只由像素数组决定）。 */
private class CoverCell(val dir: Vec3, val color: Color)

/** 覆盖叠层单元格表缓存：landCoverPixels 数组引用变化或首次绘制时重建；只在 UI 线程本 pass 内用。 */
private var coverCacheReady: Boolean = false
private var coverCachePixels: IntArray? = null
private var coverCells: List<CoverCell> = emptyList()

/** 路线采样点 / 粒子跨帧缓存：按 route 实例同一性 + 半径校验，变化即重算；只在 UI 线程本 pass 内用。 */
private var cachedRoute: GlobeRoute? = null
private var cachedRouteRadius: Double = 0.0
private var cachedRouteSamples: List<Vec3> = emptyList()
private var cachedRouteParticles: List<Vec3> = emptyList()
private var cachedRouteColor: Color = Color.Unspecified

/** 星空直绘画笔：单例复用，避免每帧 new Paint；只在 UI 线程的本 pass 内使用。 */
private val starFieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
}

/** 覆盖叠层格距（度）：15° 一行 / 列，控制每帧覆盖点数量，避免五槽同驻时抢帧。 */
private const val COVER_GRID_STEP = 15

/** 覆盖点相对球半径的半径系数。 */
private const val COVER_DOT_RADIUS = 0.042f

/** 地貌数据色 → RGB 三通道（0..255），供覆盖叠层按通道组 Compose Color。 */
private fun surfaceChannels(rgb: Int): Triple<Int, Int, Int> =
    Triple((rgb ushr 16) and 0xFF, (rgb ushr 8) and 0xFF, rgb and 0xFF)

/** 地貌数据色（Int RGB）→ Compose Color；12 色 token 之外的地貌色只走门面 spec 派生。 */
private fun surfaceColor(rgb: Int, alpha: Float = 1f): Color {
    val r = (rgb ushr 16) and 0xFF
    val g = (rgb ushr 8) and 0xFF
    val b = rgb and 0xFF
    return Color(r, g, b).copy(alpha = alpha)
}

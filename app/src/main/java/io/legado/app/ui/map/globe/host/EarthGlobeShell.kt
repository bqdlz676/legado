package io.legado.app.ui.map.globe.host

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import io.legado.app.ui.map.globe.GlobeConfig
import io.legado.app.ui.map.globe.GlobeSpecSurface
import io.legado.app.ui.map.globe.astro.Sun
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3
import io.legado.app.ui.map.globe.mesh.LodLevel
import io.legado.app.ui.map.globe.render.FrameSnapshot
import io.legado.app.ui.map.globe.terrain.TerrainSource
import kotlin.math.abs

/*
 * 地球昼夜球壳 / 晨昏带栅格（从 EarthGlobePass 按 400 行上限拆出）。
 * 位门仍由调用方按 FrameSnapshot.layerMask 的 SATELLITE 位传入，本文件不另存可见性状态。
 */
/**
 * 昼夜球壳栅格：圆盘内接 steps×steps 单元，每格反投影取模型法线，交 [Sun] 内核算日照系数 / 夜侧亮度 / 晨昏侧别。
 * 不在底色上叠半透明黑圆（那是画透明，关不掉也压不住昼夜分界），逐格着色才是真上屏。
 *
 * 格密随距离档 / LOD 走（远距粗格保帧率，近距密格补细节）；底色走程序化 fbm 海陆明暗带兜底，
 * 真实 landcover / 高程 PNG 插口就位后替换 coverRgb 取数。每帧不新建列表 / 位图：格心坐标与法线都是局部标量，
 * Color 为值类；地形兜底源持文件级单例。
 */
internal fun DrawScope.drawDayNightShell(
    proj: GlobeProjection, snapshot: FrameSnapshot, center: Offset, radiusPx: Float, satelliteOn: Boolean,
    poseKey: Long,
) {
    val sunDir = snapshot.sunDir
    val steps = shellGridSteps(snapshot.distanceRatio, snapshot.lod)
    val cell = radiusPx * 2f / steps
    val cellCount = steps * steps
    // 静态帧复用：姿态 / 太阳方位 / 卫星门 / 格档任一不变，逐格着色结果整份复用，
    // 不再每格反投影、历算日照与 fbm 取色；上屏仍逐格 drawRect，画布原语数不变。
    val signature = dayNightSignature(poseKey, satelliteOn, steps, sunDir)
    val cache = DayNightCache
    if (cache.key != signature || cache.colors.size != cellCount) {
        if (cache.colors.size < cellCount) cache.colors = IntArray(cellCount)
        var idx = 0
        val cullRadius = radiusPx + cell * 0.5f
        val cullR2 = cullRadius * cullRadius
        for (gy in 0 until steps) {
            for (gx in 0 until steps) {
                val px = center.x - radiusPx + cell * (gx + 0.5f)
                val py = center.y - radiusPx + cell * (gy + 0.5f)
                // 可见区域剔除：格心落在圆盘外（留半格余量）先记空，省掉反投影与日照采样；
                // 余量环内仍交 unproject 按真边界判空，剔除口径与原 null 跳过一致。
                val dx = px - center.x
                val dy = py - center.y
                val normal = if (dx * dx + dy * dy <= cullR2) proj.unproject(px, py) else null
                cache.colors[idx] = if (normal == null) 0 else {
                    val day = Sun.dayFactor(normal, sunDir)
                    val bright = Sun.nightBrightness(day)
                    val side = Sun.terminatorSide(normal, sunDir)
                    // 卫星层关闭时退回海面深蓝；开启时走程序化 fbm 海陆覆盖（真实卫星纹理插口就位后替换取数）。
                    val baseRgb = if (satelliteOn) fallbackTerrain.coverRgb(normal) else GlobeSpecSurface.OCEAN_DEEP
                    shadeTerminator(baseRgb, bright, side, day).toArgb()
                }
                idx++
            }
        }
        cache.key = signature
    }
    var idx = 0
    for (gy in 0 until steps) {
        for (gx in 0 until steps) {
            val packed = cache.colors[idx]
            idx++
            if (packed == 0) continue
            val px = center.x - radiusPx + cell * (gx + 0.5f)
            val py = center.y - radiusPx + cell * (gy + 0.5f)
            drawRect(
                color = Color(packed),
                topLeft = Offset(px - cell / 2f, py - cell / 2f),
                size = Size(cell * 1.02f, cell * 1.02f),
            )
        }
    }
}

/** 栅格着色签名：姿态键 + 卫星门 + 格档 + 太阳方向位模式；任一变化整份缓存失效。 */
private fun dayNightSignature(poseKey: Long, satelliteOn: Boolean, steps: Int, sunDir: Vec3): Long {
    var sig = poseKey
    sig = sig * 31 + satelliteOn.hashCode()
    sig = sig * 31 + steps
    sig = sig * 31 + sunDir.x.toRawBits()
    sig = sig * 31 + sunDir.y.toRawBits()
    sig = sig * 31 + sunDir.z.toRawBits()
    return sig
}

/** 昼夜栅格着色缓存：键为姿态 / 太阳 / 档位签名；色值 0 占位表示格心在圆盘外、不画。 */
private object DayNightCache {
    var key: Long = 0L
    var colors: IntArray = IntArray(0)
}

/** 球壳栅格每边单元数：距离越近 / LOD 越密，格数越多；与 LOD 档位互为备份，单档失效不退化纯色面。 */
private fun shellGridSteps(distanceRatio: Float, lod: LodLevel): Int = when {
    distanceRatio < GlobeConfig.LOD_NEAR_RATIO || lod == LodLevel.LOD2 -> SHELL_GRID_NEAR
    distanceRatio < GlobeConfig.LOD_FAR_RATIO || lod == LodLevel.LOD1 -> SHELL_GRID_MID
    else -> SHELL_GRID_FAR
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

/** 地形兜底源文件级单例：每帧不重建，覆盖 / 高程采样复用同一套 fbm 种子。 */
private val fallbackTerrain = TerrainSource()

// ───────────────────── 昼夜 / 晨昏视觉常量（口径见 GlobeConfig，色值对齐切片 19）─────────────────────

/** 昼夜球壳栅格每边单元数：远 / 中 / 近三档，随距离比与 LOD 选取。 */
private const val SHELL_GRID_FAR: Int = 18
private const val SHELL_GRID_MID: Int = 24
private const val SHELL_GRID_NEAR: Int = 32

/** 夜侧偏蓝压幅 0.22；夜蓝基准分量 B=0x9E。 */
private const val NIGHT_BLUE_MIX: Float = 0.22f
private const val NIGHT_BLUE_B: Float = 0x9E.toFloat()

/** 晨昏带侧色混合上限 0.35：微光压面，不盖过底色。 */
private const val TERMINATOR_TINT_ALPHA: Float = 0.35f

/** 日出侧暖橙（切片 19：东侧日出橙光）。 */
private val WARM_ORANGE = Triple(0xE8, 0x9A, 0x55)

/** 日落侧蓝紫（切片 19：西侧日落蓝紫）。 */
private val BLUE_VIOLET = Triple(0x6B, 0x5C, 0xA8)

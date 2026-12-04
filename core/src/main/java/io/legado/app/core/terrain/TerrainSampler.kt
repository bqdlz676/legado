package io.legado.app.core.terrain

import io.legado.app.core.globe.GlobeVec3
import kotlin.math.cos
import kotlin.math.floor

/** 经纬单点（不可变；纬度北正南负，经度东经正西经负）。 */
data class TerrainLatLng(val lat: Double, val lng: Double)

/**
 * 高程采样内核：同一份高程服务三条消费路径——2D 晕渲 / 等高线、3D 沙盘隆起、3D 球面位移。
 *
 * 归属理由：经纬度 → 瓦片格点、双线性内插、有限差分法线、沿线剖面，全是只吃标量与
 * 不可变瓦片快照的纯数学；瓦片字节读取由 [loader] 注入，本件不读盘、不联网、不持平台上下文。
 *
 * 三条路径同函数口径（验收硬线③）：2D 采样直接调 [elevationAt]；3D 球面位移走
 * [displacementElevation]，内部直调同一个 [elevationAt]；剖面 [profileAlong] 逐点也调
 * [elevationAt]。测试断言同一点三处取到同一个 float（严格 ==）。
 *
 * 坐标约定（逐字对齐 `GlobeTileContract`）：z 级整球切 2^z × 2^z 格，x 东向递增、
 * y 南向递增；经度 (-180, 180]，纬度 [-90, 90]。
 *
 * 边界口径：缺瓦先逐级回父级顶片顶替，父级仍缺记缺失计数并返回 0f；层级越界 / 非有限
 * 坐标返回 0f 并计数，全程不抛异常穿透、不返 null。
 */
class TerrainSampler(
    /** 瓦片装载端口：按 (z, x, y) 取解码瓦片；null 表示缺瓦 / 不可解，由上层数据源实现。 */
    private val loader: (z: Int, x: Int, y: Int) -> TerrariumTile?,
) {

    /** 缺瓦计数：目标级与全部父级都无瓦片的次数（返回 0f 的采样点）。 */
    var missingTileCount: Int = 0
        private set

    /** 降级计数：目标级缺瓦、由低一级父片顶替的次数。 */
    var fallbackLevelCount: Int = 0
        private set

    /** 清空计数；测试用例间隔离，保证计数断言互不污染。 */
    fun resetCounters() {
        missingTileCount = 0
        fallbackLevelCount = 0
    }

    /**
     * 经纬度高程采样（米）；双线性内插。
     * @param lng 经度（度，东经正）
     * @param lat 纬度（度，北正南负）
     * @param zoom 采样层级；越界落 [MIN_ZOOM, MAX_ZOOM] 口径并记缺失
     */
    fun elevationAt(lng: Double, lat: Double, zoom: Int): Float {
        if (!lng.isFinite() || !lat.isFinite()) return 0f
        val z = normalizeZoom(zoom) ?: run {
            missingTileCount++
            return 0f
        }
        val cols = 1 shl z
        val lngWrapped = wrapLng(lng)
        val latClamped = lat.coerceIn(-90.0, 90.0)

        val rawX = (lngWrapped + 180.0) / 360.0 * cols
        val x = (((floor(rawX).toInt() % cols) + cols) % cols)
        val fx = rawX - floor(rawX)

        val rawY = (90.0 - latClamped) / 180.0 * cols
        val y = floor(rawY).toInt().coerceIn(0, cols - 1)
        val fy = rawY - floor(rawY)

        val tile = loadWithFallback(z, x, y) ?: return 0f
        return sampleTile(tile, fx, fy)
    }

    /**
     * 局部切面法线（单位化，局部帧：东向 X / 南向 Y / 上向 Z），供 3D 光照层使用。
     * 梯度由 [elevationAt] 中心差分估算；退化平地返回竖直上向，不产零向量 / NaN。
     */
    fun normalAt(lng: Double, lat: Double, zoom: Int): GlobeVec3 {
        if (!lng.isFinite() || !lat.isFinite()) return GlobeVec3.UNIT_Y
        val z = normalizeZoom(zoom) ?: return GlobeVec3.UNIT_Y
        val latRad = lat.coerceIn(-90.0, 90.0) * Math.PI / 180.0
        val eastMeters = METERS_PER_DEG * cos(latRad).coerceAtLeast(1e-6)
        val northMeters = METERS_PER_DEG

        val hE = elevationAt(lng + NORMAL_STEP_DEG, lat, z)
        val hW = elevationAt(lng - NORMAL_STEP_DEG, lat, z)
        val hN = elevationAt(lng, lat + NORMAL_STEP_DEG, z)
        val hS = elevationAt(lng, lat - NORMAL_STEP_DEG, z)

        val gx = (hE - hW) / (2.0 * NORMAL_STEP_DEG * eastMeters)
        val gy = (hN - hS) / (2.0 * NORMAL_STEP_DEG * northMeters)
        val normal = GlobeVec3(-gx, -gy, 1.0).normalize()
        return if (normal.lengthSquared() < 1e-18) GlobeVec3.UNIT_Y else normal
    }

    /**
     * 沿线剖面高程序列（米）：从 a 到 b 线性插值 [samples] 个点，逐点走 [elevationAt]。
     * 供等高线 / 沙盘隆起 / 球面位移共用；samples ≤ 0 返回空序列，不抛。
     */
    fun profileAlong(a: TerrainLatLng, b: TerrainLatLng, samples: Int, zoom: Int): List<Float> {
        if (samples <= 0) return emptyList()
        val out = ArrayList<Float>(samples)
        if (samples == 1) {
            out += elevationAt(a.lng, a.lat, zoom)
            return out
        }
        for (i in 0 until samples) {
            val t = i.toDouble() / (samples - 1)
            val lat = a.lat + (b.lat - a.lat) * t
            val lng = a.lng + (b.lng - a.lng) * t
            out += elevationAt(lng, lat, zoom)
        }
        return out
    }

    /**
     * 3D 球面位移输入高程：与 2D 采样同一个 [elevationAt]，不另建读数通路。
     * 验收硬线③：测试在同一点断言 `elevationAt(...) == displacementElevation(...)`（严格 ==）。
     */
    fun displacementElevation(lng: Double, lat: Double, zoom: Int): Float =
        elevationAt(lng, lat, zoom)

    // ─────────────────────────── 内部装载与内插 ───────────────────────────

    /** 层级越界归一到合法带；无法归一（负 / 超大位运算溢出）返回 null。 */
    private fun normalizeZoom(zoom: Int): Int? = when {
        zoom < MIN_ZOOM -> null
        zoom > MAX_ZOOM -> null
        else -> zoom
    }

    /**
     * 缺瓦降级链：先取目标级瓦片；缺失则逐级回父级（x >> 1, y >> 1）顶替，
     * 父级命中记 [fallbackLevelCount]；全链缺失记 [missingTileCount] 返回 null。
     */
    private fun loadWithFallback(z: Int, x: Int, y: Int): TerrariumTile? {
        loader(z, x, y)?.let { return it }
        var pz = z
        var px = x
        var py = y
        while (pz > MIN_ZOOM) {
            pz--
            px = px shr 1
            py = py shr 1
            loader(pz, px, py)?.let {
                fallbackLevelCount++
                return it
            }
        }
        missingTileCount++
        return null
    }

    /** 瓦片内双线性内插；u 西→东、v 北→南 ∈ [0,1]；单行单列退化取格点值。 */
    private fun sampleTile(tile: TerrariumTile, u: Double, v: Double): Float {
        val w = tile.width
        val h = tile.height
        if (w == 1 || h == 1) return tile.at(0, 0)

        val fx = (u * (w - 1)).coerceIn(0.0, (w - 1).toDouble())
        val fy = (v * (h - 1)).coerceIn(0.0, (h - 1).toDouble())
        val x0 = floor(fx).toInt().coerceIn(0, w - 2)
        val x1 = x0 + 1
        val y0 = floor(fy).toInt().coerceIn(0, h - 2)
        val y1 = y0 + 1
        val tx = fx - x0
        val ty = fy - y0

        val h00 = tile.at(x0, y0)
        val h01 = tile.at(x1, y0)
        val h10 = tile.at(x0, y1)
        val h11 = tile.at(x1, y1)
        val top = h00 + (h01 - h00) * tx
        val bottom = h10 + (h11 - h10) * tx
        return (top + (bottom - top) * ty).toFloat()
    }

    /** 经度回绕到 (-180, 180]；非有限按 0 处理（对齐 GlobeProjection.wrapLng 口径）。 */
    private fun wrapLng(lng: Double): Double {
        if (!lng.isFinite()) return 0.0
        var l = lng % 360.0
        if (l > 180.0) l -= 360.0
        if (l <= -180.0) l += 360.0
        return l
    }

    companion object {
        /** 合法层级下限：对齐仓内 world 金字塔起始 z2。 */
        const val MIN_ZOOM: Int = 2

        /** 合法层级上限：对齐仓内 battle 局部 z10。 */
        const val MAX_ZOOM: Int = 10

        /** 法线有限差分步长（度）：0.01° 约 1.1km，足够压住格点噪声又不抹掉局部坡度。 */
        private const val NORMAL_STEP_DEG: Double = 0.01

        /** 一纬度弧长（米）：111.32km，法线梯度换算用。 */
        private const val METERS_PER_DEG: Double = 111_320.0
    }
}

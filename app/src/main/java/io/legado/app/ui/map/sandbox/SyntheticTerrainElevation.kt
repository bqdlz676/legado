package io.legado.app.ui.map.sandbox

import kotlin.math.floor

/**
 * 局部灰度高程补丁 → TerrainElevation 适配器（纯 JVM）。
 *
 * 为什么需要它：既有 DemTerrainElevation 解码的是 `assets/map/china_height.png`（全球/全国 DEM，
 * 0–255 映射 0–7000m，×0.009 世界单位），量程与视角都是「看一个中国」。名著场景是一个园子、
 * 一座山，同一套量程套上去会得到 7000m 的假山——所以走高差只有 140m 的局部补丁，
 * 且**不动** DemTerrainLoader / DemTerrainElevation 一行代码（契约索引 U10 要求 DEM 走原解码器，
 * 本类是它的平级实现，只服务名著域）。
 *
 * 垂直夸张为什么不用 0.009：0.009 是 7000m → 63 世界单位的口径；140m 用 0.009 只有 1.26 世界单位，
 * 在园林相机距离（数十单位）下肉眼不可见，等于没隆起。默认 0.0857 让 140m → 12 世界单位，
 * 假山、坡地有体积感又不失真。该值可注入，性能档位或场景可另行指定。
 *
 * 兜底约定：patch 为 null / 尺寸非法 / bbox 退化时 heightAt 一律 0.0（等价 Flat），不抛、不返 NaN。
 */
class SyntheticTerrainElevation(
    private val patch: FloatArray?,
    private val w: Int,
    private val h: Int,
    private val minX: Double,
    private val maxX: Double,
    private val minY: Double,
    private val maxY: Double,
    private val minMeters: Double = DEFAULT_MIN_METERS,
    private val maxMeters: Double = DEFAULT_MAX_METERS,
    private val metersToWorld: Double = DEFAULT_METERS_TO_WORLD,
) : TerrainElevation {

    /** 构造后就不再变：预判一次可用性，避免每帧在 heightAt 里重复判空。 */
    private val usable: Boolean =
        patch != null && patch.isNotEmpty() && w > 1 && h > 1 &&
            maxX > minX && maxY > minY && patch.size >= w * h

    override fun heightAt(lat: Double, lng: Double): Double {
        if (!usable) return 0.0
        val p = patch ?: return 0.0

        // 接口签名固定为 (lat, lng)，名著域实际传的是局部平面 (y, x)；参数名沿用接口以免破契约。
        val u = (lng - minX) / (maxX - minX) * (w - 1)
        val v = (lat - minY) / (maxY - minY) * (h - 1)

        // 出界采样归零：比 clamp 到边缘更诚实——边缘像素被无限拉伸会出现「悬崖墙」
        if (u < 0.0 || v < 0.0 || u > w - 1 || v > h - 1) return 0.0

        val x0 = floor(u).toInt().coerceIn(0, w - 2)
        val y0 = floor(v).toInt().coerceIn(0, h - 2)
        val fx = u - x0
        val fy = v - y0

        val v00 = p[y0 * w + x0]
        val v10 = p[y0 * w + x0 + 1]
        val v01 = p[(y0 + 1) * w + x0]
        val v11 = p[(y0 + 1) * w + x0 + 1]

        val top = v00 + (v10 - v00) * fx
        val bottom = v01 + (v11 - v01) * fx
        val gray = top + (bottom - top) * fy

        val meters = minMeters + (gray / 255.0) * (maxMeters - minMeters)
        return meters * metersToWorld
    }

    companion object {
        /** 园林/山冈高差下限（米）：取负值让水面低于基准面，水榭、桥才能「架」起来。 */
        const val DEFAULT_MIN_METERS: Double = -20.0

        /** 园林/山冈高差上限（米）：假山与山门抬升到 120m 已经足够夸张，再高失真。 */
        const val DEFAULT_MAX_METERS: Double = 120.0

        /** 米 → 世界单位（见类注释：140m 应映射约 12 世界单位）。 */
        const val DEFAULT_METERS_TO_WORLD: Double = 0.0857

        /** 单场景补丁边长上限：256 是资产与显存的实用上限，超过按 256 采样。 */
        const val MAX_PATCH_SIDE: Int = 256

        /**
         * 由 8 位灰度数组（0–255）构造。用于读取 PNG 后已经解出的灰度缓冲，
         * 避免本类依赖 Android Bitmap，从而保住纯 JVM 可测。
         */
        fun fromGray8(
            gray: IntArray,
            w: Int,
            h: Int,
            minX: Double,
            maxX: Double,
            minY: Double,
            maxY: Double,
            minMeters: Double = DEFAULT_MIN_METERS,
            maxMeters: Double = DEFAULT_MAX_METERS,
            metersToWorld: Double = DEFAULT_METERS_TO_WORLD,
        ): SyntheticTerrainElevation {
            if (w <= 0 || h <= 0 || gray.size < w * h) {
                return flat()
            }
            val buf = FloatArray(w * h)
            for (i in 0 until w * h) buf[i] = gray[i].coerceIn(0, 255).toFloat()
            return SyntheticTerrainElevation(
                buf, w, h, minX, maxX, minY, maxY, minMeters, maxMeters, metersToWorld,
            )
        }

        /** 无补丁兜底：语义等同 TerrainElevation.Flat，但保留类型以便调用方统一处理。 */
        fun flat(): SyntheticTerrainElevation =
            SyntheticTerrainElevation(null, 0, 0, 0.0, 0.0, 0.0, 0.0)
    }
}

package io.legado.app.core.terrain

/**
 * 地形瓦片 LOD 分级内核：按观测距离选层级、相邻层级过渡权重、断级插值补齐。
 *
 * 归属理由：距离 → 层级档位、跨级混合权重、相邻层级枚举，全是纯函数纯标量；
 * 瓦片加载 / 缓存 / 预取归上层，本件不持数据源、不读相机上下文。
 *
 * 档位口径（对齐仓内资产金字塔：world z2–z8、battle z9–z10）：
 *  - > [FAR_KM]（200km）→ z2 全球概览；
 *  - [MID_KM, FAR_KM]（50–200km）→ z4 大洲级；
 *  - [NEAR_KM, MID_KM]（10–50km）→ z6 区域级；
 *  - < [NEAR_KM]（10km）→ z8 近景；战役局部 z10 由上层显式层级覆盖。
 */
object TerrainLod {

    /** 层级下限：对齐 [TerrainSampler.MIN_ZOOM]。 */
    const val MIN_ZOOM: Int = TerrainSampler.MIN_ZOOM

    /** 层级上限：对齐 [TerrainSampler.MAX_ZOOM]。 */
    const val MAX_ZOOM: Int = TerrainSampler.MAX_ZOOM

    /** 远距档位边界（km）：超过此距离取 z2。 */
    const val FAR_KM: Double = 200.0

    /** 中距档位边界（km）：50–200km 取 z4。 */
    const val MID_KM: Double = 50.0

    /** 近距档位边界（km）：10–50km 取 z6；小于 10km 取 z8。 */
    const val NEAR_KM: Double = 10.0

    /**
     * 按距离选层级；永不返回 null。
     * 非有限 / 负距离回落 [MIN_ZOOM]，不抛异常、不静默换默认档以外的值。
     */
    fun pickZoom(distanceKm: Double): Int = when {
        !distanceKm.isFinite() || distanceKm < 0.0 -> MIN_ZOOM
        distanceKm > FAR_KM -> MIN_ZOOM
        distanceKm >= MID_KM -> 4
        distanceKm >= NEAR_KM -> 6
        else -> 8
    }

    /** 相邻层级枚举：(上一级, 下一级)；越界夹回 [MIN_ZOOM, MAX_ZOOM]，供断级插值补齐。 */
    fun neighbors(zoom: Int): Pair<Int, Int> {
        val z = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val lower = (z - 1).coerceAtLeast(MIN_ZOOM)
        val upper = (z + 1).coerceAtMost(MAX_ZOOM)
        return lower to upper
    }

    /**
     * 跨级混合权重：0 = 远档（z2），1 = 近档（z8），在 [NEAR_KM, FAR_KM] 间线性过渡。
     * 断级时上层按此权重在相邻两级高程间插值，避免换级瞬间高程跳变。
     */
    fun blendWeight(distanceKm: Double): Float {
        if (!distanceKm.isFinite() || distanceKm <= 0.0) return 0f
        val t = (FAR_KM - distanceKm) / (FAR_KM - NEAR_KM)
        return t.coerceIn(0.0, 1.0).toFloat()
    }
}

/**
 * LOD 接线采样器：距离 → 层级 → 高程，内部直调 [TerrainSampler]。
 *
 * 接线自证（事故七口径）：LOD 层不另建读数通路，高程一律走注入的 [TerrainSampler]；
 * 与地平线 [FirstPersonHorizon] 同为采样器的消费方，三条路径同一份高程服务。
 */
class TerrainLodSampler(
    private val sampler: TerrainSampler,
) {

    /** 按距离选层级后采样高程（米）；委托 [TerrainSampler.elevationAt]。 */
    fun elevationAt(lng: Double, lat: Double, distanceKm: Double): Float =
        sampler.elevationAt(lng, lat, TerrainLod.pickZoom(distanceKm))

    /** 按距离选层级后取沿线剖面；委托 [TerrainSampler.profileAlong]。 */
    fun profileAlong(a: TerrainLatLng, b: TerrainLatLng, samples: Int, distanceKm: Double): List<Float> =
        sampler.profileAlong(a, b, samples, TerrainLod.pickZoom(distanceKm))

    /** 断级插值：相邻两级高程按 [TerrainLod.blendWeight] 加权补齐，权重 0/1 退化为单级。 */
    fun interpolatedElevation(lng: Double, lat: Double, distanceKm: Double): Float {
        val zoom = TerrainLod.pickZoom(distanceKm)
        val (lower, upper) = TerrainLod.neighbors(zoom)
        val w = TerrainLod.blendWeight(distanceKm)
        val low = sampler.elevationAt(lng, lat, lower)
        val high = sampler.elevationAt(lng, lat, upper)
        return low + (high - low) * w
    }
}

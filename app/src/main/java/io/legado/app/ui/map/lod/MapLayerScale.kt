package io.legado.app.ui.map.lod

/**
 * 地图战术层级（MAP-LOD-01）：四层独立场景包的标识。
 *
 * 排序由近及远：长安城坊近景、中国版图、地球球面、星空天球。
 * 本枚举只承担标识与层内本地缩放区间口径，不持有任何渲染状态。
 * 纯 JVM：不引用 Android / Compose 类型，JVM 单测可直接断言。
 */
enum class MapSceneLayer(
    /** 场景包中文名，供 HUD 与调试回显。 */
    val label: String,
    /** 本地缩放下限（层内归一化，0 表示层内最远视角）。 */
    val localMin: Double,
    /** 本地缩放上限（层内归一化，1 表示层内最近视角）。 */
    val localMax: Double,
) {
    CHANGAN("长安", 0.0, 1.0),
    CHINA("中国", 0.0, 1.0),
    EARTH("地球", 0.0, 1.0),
    SKY("星空", 0.0, 1.0),
}

/**
 * 统一缩放尺度（MAP-LOD-01）：把四层各自的本地缩放映射到一条全局连续尺度上。
 *
 * 全局尺度区间 [SCALE_MIN, SCALE_MAX) 切成四个半开区间，每层占一个单位：
 *  - CHANGAN 对应 [0, 1)
 *  - CHINA   对应 [1, 2)
 *  - EARTH   对应 [2, 3)
 *  - SKY     对应 [3, 4)
 *
 * 为什么用半开区间：边界点（如 1.0）只能归属一个层，统一尺度反查所属层唯一；
 * 相邻层上下界相等，区间首尾相接，连续无重叠、无空洞。切换阈值写成常量而不是
 * 散落在比较式里，将来调层序或改层内跨度时只改这一处。
 *
 * 统一尺度只做层序排序与切换判定，不改变各层本地镜头距离；各层本地语义
 * （城坊寸步、州郡百里、地球球面、星空天球）仍由各场景包自己解释。
 */
object MapLayerScale {

    /** 全局尺度下限（含）。 */
    const val SCALE_MIN: Double = 0.0

    /** 全局尺度上限（不含）。 */
    const val SCALE_MAX: Double = 4.0

    /** 长安到中国的切换阈值（全局尺度）。近景城坊收起后进入版图层。 */
    const val BOUNDARY_CHANGAN_CHINA: Double = 1.0

    /** 中国到地球的切换阈值（全局尺度）。版图骨架收起后进入球面层。 */
    const val BOUNDARY_CHINA_EARTH: Double = 2.0

    /** 地球到星空的切换阈值（全局尺度）。球面层收起后进入天球层。 */
    const val BOUNDARY_EARTH_SKY: Double = 3.0

    /**
     * 某层在全局尺度上的区间。
     * @return 下界（含）与上界（不含），按层序连续相接。
     */
    fun rangeOf(layer: MapSceneLayer): Pair<Double, Double> {
        val lower = layer.ordinal.toDouble()
        return lower to lower + 1.0
    }

    /**
     * 把层内本地缩放映射到全局尺度。
     * 本地值越界先夹到 [layer.localMin, layer.localMax]；NaN 按下限兜底，不抛出。
     */
    fun toGlobal(layer: MapSceneLayer, localZoom: Double): Double {
        val safeLocal = when {
            localZoom.isNaN() -> layer.localMin
            else -> localZoom.coerceIn(layer.localMin, layer.localMax)
        }
        val span = layer.localMax - layer.localMin
        val t = if (span <= 0.0) 0.0 else (safeLocal - layer.localMin) / span
        val (lower, _) = rangeOf(layer)
        return lower + t.coerceIn(0.0, 1.0)
    }

    /**
     * 按全局尺度反查所属层，结果唯一。
     * 低于下限归长安，高于等于上限归星空；NaN 按长安兜底，保证调用方拿到确定层。
     */
    fun layerAt(globalScale: Double): MapSceneLayer {
        if (globalScale.isNaN()) return MapSceneLayer.CHANGAN
        return when {
            globalScale < BOUNDARY_CHANGAN_CHINA -> MapSceneLayer.CHANGAN
            globalScale < BOUNDARY_CHINA_EARTH -> MapSceneLayer.CHINA
            globalScale < BOUNDARY_EARTH_SKY -> MapSceneLayer.EARTH
            else -> MapSceneLayer.SKY
        }
    }

    /**
     * 把全局尺度反算回某层的本地缩放。全局值先夹到该层区间，再线性映射回本地口径。
     */
    fun localZoom(layer: MapSceneLayer, globalScale: Double): Double {
        val (lower, upper) = rangeOf(layer)
        val span = upper - lower
        val t = if (span <= 0.0) 0.0 else
            (globalScale.coerceIn(lower, upper) - lower) / span
        return layer.localMin + t * (layer.localMax - layer.localMin)
    }

    /** 判断全局尺度是否落在某层区间内（半开判定，边界点只归一层）。 */
    fun contains(layer: MapSceneLayer, globalScale: Double): Boolean {
        val (lower, upper) = rangeOf(layer)
        return !globalScale.isNaN() && globalScale >= lower && globalScale < upper
    }
}

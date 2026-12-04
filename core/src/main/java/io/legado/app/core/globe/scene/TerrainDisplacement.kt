package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeVec3
import io.legado.app.core.terrain.TerrainSampler

/**
 * 球面地形位移内核（纯 JVM，不画图、不读盘）。
 *
 * ## 定位
 *
 * 把高程采样结果抬到地球球面径向方向上，供 3D 沙盘 / 球面隆起消费。高程同源走注入的
 * [TerrainSampler.displacementElevation]，本件不另建瓦片解码通路，不存第二份高程数表。
 *
 * ## 洋盆负高程裁剪口径（已落定：压平到 0，不保留内陷）
 *
 * 决策：高程 < 0 的洋盆像素在位移层压平到 0，径向不向内凹陷。
 * 理由：球面位移只表达陆地隆起；洋盆负高程径向内陷会让球壳出现孔洞感，而海面本应由
 * 水层平面覆盖，内陷在展示层没有对应语义。原始负高程不被吞掉——[rawElevationM] 原样
 * 回传，供上层配色 / 岸线判定读取；裁剪只发生在送进径向抬升的那一步。
 *
 * ## exaggeration 口径
 *
 * 放大系数乘在裁剪后的非负高程上：1.0 = 地形原高；0 = 不隆起（贴参考球面）；2.0 = 双
 * 倍隆起。该系数留给 3D 隆起 spring 动画参数调节，本件只做乘法，不做动画插值。
 */
class TerrainDisplacement(
    /** 高程采样器注入端口；与 2D 晕渲 / 剖面 / 第一人称地平线同一份服务。 */
    private val sampler: TerrainSampler,
) {

    companion object {
        /** 默认放大系数：地形原高，不拉伸也不压平。 */
        const val DEFAULT_EXAGGERATION: Double = 1.0

        /** 放大系数下限：小于 0 按 0 处理，负 exaggeration 不把陆地翻成内陷坑。 */
        private const val EXAGGERATION_FLOOR: Double = 0.0
    }

    /**
     * 原始高程（米）直取采样器，不裁剪、不放大；供网格摘要 min/max 与上层配色读取。
     * 口径与 [TerrainSampler.displacementElevation] 逐位一致（验收硬线①）。
     */
    fun rawElevationM(lon: Double, lat: Double, zoom: Int): Float =
        sampler.displacementElevation(lng = lon, lat = lat, zoom = zoom)

    /**
     * 位移后球面点（地心笛卡尔向量，km）。
     *
     * 流程：取原始高程 → 负高程压平到 0 → 乘 exaggeration → 交 [GlobeSpheroid] 按
     * 径向抬升。exaggeration ≤ 0 时落点贴参考球面；采样缺瓦回 0f 时同样贴球面，不崩、
     * 不留空白态。
     */
    fun displacedPoint(
        lon: Double,
        lat: Double,
        zoom: Int,
        exaggeration: Double = DEFAULT_EXAGGERATION,
    ): GlobeVec3 {
        val raw = rawElevationM(lon, lat, zoom)
        val safeExaggeration = if (exaggeration.isFinite()) {
            exaggeration.coerceAtLeast(EXAGGERATION_FLOOR)
        } else {
            DEFAULT_EXAGGERATION
        }
        val liftM = if (raw > 0f) raw.toDouble() * safeExaggeration else 0.0
        return GlobeSpheroid.toCartesian(lon, lat, liftM)
    }
}

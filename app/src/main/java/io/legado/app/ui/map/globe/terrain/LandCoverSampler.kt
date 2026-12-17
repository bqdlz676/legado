package io.legado.app.ui.map.globe.terrain

/**
 * 切片-17 覆盖图采样器（纯 JVM，可单测）：解码栅格（packed ARGB 512×512）→ 最近邻 [CoverType]，
 * 并做经纬度 ↔ UV ↔ 像元映射；缺件 / 尺寸不符回退 [TerrainSource] fbm 波段，不空白、不崩。
 * 雪线 / 冰盖 / 水体规则仍由 [TerrainClassifier] 收口，不在本层重复判定。
 */
class LandCoverSampler(
    private val pixels: IntArray? = null,
    private val fallback: TerrainSource = TerrainSource(),
) {
    init {
        require(pixels == null || pixels.size == SIZE * SIZE) {
            "landcover pixels must be ${SIZE * SIZE} packed ARGB, got ${pixels?.size}"
        }
    }

    private val classifier = TerrainClassifier()

    /** 覆盖类型：栅格命中走最近邻归类；缺件回退兜底源 fbm 波段。 */
    fun coverType(lat: Double, lng: Double): CoverType {
        val px = pixels ?: return fallback.coverType(lat, lng)
        val (u, v) = uvOf(lat, lng)
        val color = px[pixelYOfV(v) * SIZE + pixelXOfU(u)]
        return CoverType.nearest(redOf(color), greenOf(color), blueOf(color))
    }

    /** 单顶点采样：覆盖图命中后过 [TerrainClassifier] 收口雪线 / 冰盖 / 水体；缺件回退 source.sample。 */
    fun sample(lat: Double, lng: Double): TerrainSample {
        val px = pixels ?: return fallback.sample(lat, lng)
        val cover = coverType(lat, lng)
        return classifier.classify(
            elevationMeters = fallback.elevationMeters(lat, lng),
            coverRgb = cover.hex,
            lat = lat,
            lng = lng,
        )
    }

    companion object {
        /** 覆盖图分辨率（与 PNG 资产 512×512 绑定）。 */
        const val SIZE: Int = 512

        /** 经纬度 → UV：u ∈ [0,1) 经度，v ∈ [0,1) 纬度（v=0 北极）。 */
        fun uvOf(lat: Double, lng: Double): Pair<Double, Double> {
            val u = (lng + 180.0) / 360.0
            val v = ((90.0 - lat) / 180.0).coerceIn(0.0, 1.0)
            return u to v
        }

        /** U → 像元列（边界钳制）。 */
        fun pixelXOfU(u: Double): Int = (u * SIZE).toInt().coerceIn(0, SIZE - 1)

        /** V → 像元行（边界钳制）。 */
        fun pixelYOfV(v: Double): Int = (v * SIZE).toInt().coerceIn(0, SIZE - 1)

        /** 像元中心 → 经纬度（与生成脚本反算一致）。 */
        fun latLngOfPixel(x: Int, y: Int): Pair<Double, Double> {
            val lng = (x.toDouble() + 0.5) / SIZE * 360.0 - 180.0
            val lat = 90.0 - (y.toDouble() + 0.5) / SIZE * 180.0
            return lat to lng
        }

        private fun redOf(color: Int): Int = (color ushr 16) and 0xFF
        private fun greenOf(color: Int): Int = (color ushr 8) and 0xFF
        private fun blueOf(color: Int): Int = color and 0xFF
    }
}

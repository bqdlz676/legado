package io.legado.app.core.text.layout.terrain

/** 坡度分档：平原 / 丘陵 / 山地 / 雪线。 */
enum class SlopeBand {
    PLAIN,
    HILL,
    MOUNTAIN,
    SNOW,
}

/**
 * 单格分档结果。
 *
 * @property invalid 注入阈值不满足严格升序，本次已回落默认阈值。
 * @property clamped 坡度超过 [SlopeClassifier.maxSlopeDeg]，已按上限截顶再分档。
 */
data class BandResult(
    val band: SlopeBand,
    val invalid: Boolean,
    val clamped: Boolean,
)

/**
 * 坡度分档器：三段可注入阈值把坡度角（度）划入四档。
 *
 * 〔阈值口径〕[thresholds] 三段依次为 plain/hill、hill/mountain、mountain/snow 分界，
 * 必须严格升序；任一逆序即 [invalid]，本次分档回落默认阈值，不拿错阈值上色。
 * 〔截顶口径〕坡度大于 [maxSlopeDeg] 标 [BandResult.clamped] 并按上限参与分档，
 * 避免极端陡坡把雪线档位刷得过大。
 */
class SlopeClassifier(
    val thresholds: DoubleArray = DEFAULT_THRESHOLDS,
    val maxSlopeDeg: Double = DEFAULT_MAX_SLOPE,
) {
    /** 三段阈值严格升序才合法；长度不足或逆序均判 invalid。 */
    val invalid: Boolean =
        thresholds.size != 3 || thresholds[0] >= thresholds[1] || thresholds[1] >= thresholds[2]

    /** 对坡度角（度）分档；非法阈值回落默认，超上限截顶并标 clamped。 */
    fun band(slopeDeg: Double): BandResult {
        if (invalid) return classify(slopeDeg, DEFAULT_THRESHOLDS, DEFAULT_MAX_SLOPE, invalid = true)
        return classify(slopeDeg, thresholds, maxSlopeDeg, invalid = false)
    }

    private fun classify(
        slopeDeg: Double,
        cuts: DoubleArray,
        cap: Double,
        invalid: Boolean,
    ): BandResult {
        val clamped = slopeDeg > cap
        val capped = slopeDeg.coerceAtMost(cap)
        val band = when {
            capped < cuts[0] -> SlopeBand.PLAIN
            capped < cuts[1] -> SlopeBand.HILL
            capped < cuts[2] -> SlopeBand.MOUNTAIN
            else -> SlopeBand.SNOW
        }
        return BandResult(band, invalid = invalid, clamped = clamped)
    }

    companion object {
        /** 默认阈值（度）：<15 平原、<30 丘陵、<45 山地、其余雪线。 */
        val DEFAULT_THRESHOLDS: DoubleArray = doubleArrayOf(15.0, 30.0, 45.0)

        /** 默认坡度上限（度）；超过即截顶标 clamped。 */
        const val DEFAULT_MAX_SLOPE: Double = 75.0
    }
}

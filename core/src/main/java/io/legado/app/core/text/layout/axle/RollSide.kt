package io.legado.app.core.text.layout.axle

/**
 * 卷边侧带类型：页码、批注、题签。
 *
 * 〔为什么分列三类〕三类带的字号与行位不同，但落槽侧的裁决口径一致，故共用一套翻转 /
 * 过近判定，类型只做回源标记，不在本层排版。
 */
enum class BandKind {

    /** 页码带。 */
    PAGE_NUMBER,

    /** 批注带。 */
    ANNOTATION,

    /** 题签带。 */
    LABEL,
}

/**
 * 待落槽侧带：常规侧与距该侧页边的距离（px）。
 *
 * @property kind 带类型。
 * @property preferredSide 常规落槽侧（无卷边时的默认侧）。
 * @property distanceFromEdgePx 距常规侧页边的距离；越近越容易被卷边吃掉。
 */
data class SideBand(
    val kind: BandKind,
    val preferredSide: AxleSide,
    val distanceFromEdgePx: Float,
)

/**
 * 落槽后的侧带回执：实际侧、距边距离与互换 / 过近 / 无卷边留痕。
 *
 * @property kind 带类型。
 * @property placedSide 实际落槽侧；靠卷边的带已翻到对面。
 * @property distanceFromEdgePx 距实际落槽侧页边的距离（px）。
 * @property flipped 与常规侧左右互换过。
 * @property tooClose 原本贴卷边且距边 ≤ [AxleSpec.rollGapPx]，会被卷进去。
 * @property noRoll 规格无卷边，所有带保持常规侧。
 */
data class RolledBand(
    val kind: BandKind,
    val placedSide: AxleSide,
    val distanceFromEdgePx: Float,
    val flipped: Boolean,
    val tooClose: Boolean,
    val noRoll: Boolean,
) {

    companion object {

        /**
         * 裁一条侧带的落槽侧：卷边侧的带翻到对面；过近与无卷边分别留痕。
         *
         * @param spec 轴头规格（卷边侧与横向留白）。
         * @param band 待落槽侧带。
         */
        fun rollSide(spec: AxleSpec, band: SideBand): RolledBand {
            // 无卷边：两侧都看得见，保持常规侧，标 noRoll，不做左右互换。
            if (spec.side == AxleSide.NONE) {
                return RolledBand(
                    kind = band.kind,
                    placedSide = band.preferredSide,
                    distanceFromEdgePx = band.distanceFromEdgePx,
                    flipped = false,
                    tooClose = false,
                    noRoll = true,
                )
            }

            val onRollSide = band.preferredSide == spec.side
            // 靠卷边的带必须反过来放：卷起那一侧看不见，留在原地会被遮住。
            val flipped = onRollSide
            val placed = if (flipped) opposite(band.preferredSide) else band.preferredSide

            // 距卷边不大于横向留白即判 tooClose：再窄一点就被卷进卷边里；过近只留痕，
            // 是否加宽留白归上层裁决，本层不擅自改规格。
            val tooClose = onRollSide &&
                band.distanceFromEdgePx.isFinite() &&
                band.distanceFromEdgePx <= spec.rollGapPx

            return RolledBand(
                kind = band.kind,
                placedSide = placed,
                distanceFromEdgePx = band.distanceFromEdgePx,
                flipped = flipped,
                tooClose = tooClose,
                noRoll = false,
            )
        }

        /** 批量裁决：逐条过 [rollSide]，顺序与入参一致。 */
        fun rollSide(spec: AxleSpec, bands: List<SideBand>): List<RolledBand> =
            bands.map { rollSide(spec, it) }

        /** 左右互反；NONE 无对面可翻，保持自身。 */
        private fun opposite(side: AxleSide): AxleSide = when (side) {
            AxleSide.RIGHT -> AxleSide.LEFT
            AxleSide.LEFT -> AxleSide.RIGHT
            AxleSide.NONE -> AxleSide.NONE
        }
    }
}

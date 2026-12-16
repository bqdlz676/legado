package io.legado.app.core.text.layout.headmargin

/**
 * 翻页书眉稳定性三态：[SAME] 同卷同文、[DRIFT] 同卷漂移、[VOLUME_SWITCH] 换卷正常切换。
 */
enum class StableState { SAME, DRIFT, VOLUME_SWITCH }

/**
 * 相邻两页书眉稳定性裁决：同卷内题名不许变，换卷才允许变。
 *
 * 〔裁决口径〕
 *  - [volumeChanged] = true：判 [StableState.VOLUME_SWITCH]，书眉变化属正常切换，不告警。
 *  - 卷未变且两条带文字逐字相同：判 [StableState.SAME]。
 *  - 卷未变但文字变了：判 [StableState.DRIFT]。同卷书眉漂移属异常——读者会以为翻到了
 *    另一章；本件只裁决留痕，告警与回改归上层。
 */
data class Stable(
    /** 裁决状态。 */
    val state: StableState,
    /** 上一页书眉原文，供回执回源比对。 */
    val prevText: String,
    /** 本页书眉原文，供回执回源比对。 */
    val nextText: String,
) {

    companion object {

        /**
         * 比对相邻两页书眉。
         *
         * @param prevBand 上一页书眉带。
         * @param nextBand 本页书眉带。
         * @param volumeChanged 两页之间是否换卷；true 时变化一律按正常切换放行。
         */
        fun stable(prevBand: Band, nextBand: Band, volumeChanged: Boolean): Stable {
            val state = when {
                volumeChanged -> StableState.VOLUME_SWITCH
                prevBand.text == nextBand.text -> StableState.SAME
                else -> StableState.DRIFT
            }
            return Stable(
                state = state,
                prevText = prevBand.text,
                nextText = nextBand.text,
            )
        }
    }
}

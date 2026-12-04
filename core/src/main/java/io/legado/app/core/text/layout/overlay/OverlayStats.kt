package io.legado.app.core.text.layout.overlay

/**
 * 叠层 / 让位统计快照：盒数、分层计数、各类标记次数、交叠面积与让位成败。
 *
 * 〔口径〕只读汇总，不回写裁决；计数与输入逐条对账，供验收与看板核对「坏盒 / 冲突 /
 * 被压 / 裁丢 / 让位失败」规模。空输入给全零，不抛空指针。
 *
 * @property boxCount 输入盒总数（含空盒 / 坏盒）。
 * @property byLayer 五层各自盒数；未出现的层记 0。
 * @property invalidCount 空盒 / 坏盒数。
 * @property assumedCount 层位兜底推定盒数。
 * @property clampedCount 宽高被钳到 0 的盒数。
 * @property sameLayerClashCount 同层交叠关系条数。
 * @property occludedCount 跨层被压关系条数。
 * @property containedCount 被完整包含的盒数。
 * @property denseCount 交叠总面积超上限的批次（超上限记 1，未超记 0）。
 * @property clippedCount CLIP 裁切留痕条数。
 * @property failedCount 让位失败条数（含无留存裁切）。
 * @property maxOverlapArea 单对盒最大交叠面积。
 * @property occludedBoxCount 至少被压过一次的去重盒数。
 * @property commentYieldSuccessCount 批语让位成功条数。
 */
data class OverlayStats(
    val boxCount: Int,
    val byLayer: Map<Layer, Int>,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val sameLayerClashCount: Int,
    val occludedCount: Int,
    val containedCount: Int,
    val denseCount: Int,
    val clippedCount: Int,
    val failedCount: Int,
    val maxOverlapArea: Float,
    val occludedBoxCount: Int,
    val commentYieldSuccessCount: Int,
) {

    companion object {

        /** 空统计：全零、各层归零；空输入直返。 */
        val Empty: OverlayStats = OverlayStats(
            boxCount = 0,
            byLayer = emptyMap(),
            invalidCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            sameLayerClashCount = 0,
            occludedCount = 0,
            containedCount = 0,
            denseCount = 0,
            clippedCount = 0,
            failedCount = 0,
            maxOverlapArea = 0f,
            occludedBoxCount = 0,
            commentYieldSuccessCount = 0,
        )

        /**
         * 汇总一批叠放与让位结果。
         *
         * @param boxes 原始输入盒（含空盒）。
         * @param stack 叠放裁决结果。
         * @param yields 让位结果序列。
         */
        fun summarize(boxes: List<Box>, stack: StackResult, yields: List<YieldResult>): OverlayStats {
            if (boxes.isEmpty() && stack.ordered.isEmpty() && yields.isEmpty()) return Empty

            val byLayer = enumValues<Layer>().associateWith { layer -> boxes.count { it.layer == layer } }
            return OverlayStats(
                boxCount = boxes.size,
                byLayer = byLayer,
                invalidCount = boxes.count { it.invalid },
                assumedCount = boxes.count { it.assumed },
                clampedCount = boxes.count { it.clamped },
                sameLayerClashCount = stack.clashCount,
                occludedCount = stack.occludedCount,
                containedCount = stack.containedCount,
                denseCount = if (stack.dense) 1 else 0,
                clippedCount = yields.count { it.clipped },
                failedCount = yields.count { it.failed },
                maxOverlapArea = stack.maxOverlapArea,
                occludedBoxCount = stack.occludedBoxCount,
                commentYieldSuccessCount = yields.count { it.succeeded },
            )
        }
    }
}

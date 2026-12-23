package io.legado.app.core.text.layout.sharecard

/**
 * 单张分享卡留痕采样（不可变；由接线层把 [Card] / [Line] / [Trim] / [Layout] 四段标记汇总传入）。
 *
 * @param invalid 规格非法（回落默认或过窄）次数标记。
 * @param assumed 五项非正、整体回落默认的标记。
 * @param tooNarrow 卡宽摆不下一列字的标记。
 * @param punctLead 折行出现行首禁则标点的标记。
 * @param widow 末行孤字标记。
 * @param trimMode 截断档位，见 [TrimMode]；与三档截断 / 未截断计数一一对应。
 * @param minHeight 正文不足三行、按三行撑高的标记。
 * @param clear 落款 / 码位未侵入正文区标记。
 * @param overlap 落款 / 码位侵入、已抬卡高的标记。
 * @param bodyLineCount 正文计高行数（含不足三行被撑到三行的口径）。
 * @param cardHeightPx 整卡高度。
 */
data class ShareCardRecord(
    val invalid: Boolean,
    val assumed: Boolean,
    val tooNarrow: Boolean,
    val punctLead: Boolean,
    val widow: Boolean,
    val trimMode: TrimMode,
    val minHeight: Boolean,
    val clear: Boolean,
    val overlap: Boolean,
    val bodyLineCount: Int,
    val cardHeightPx: Int,
)

/**
 * 一批分享卡的对账统计快照（只读；均值在本批采样上算，空批记 0.0，不除零、不外推历史）。
 *
 * 标记次数由各段留痕汇总，本类不扫全量历史、不读渲染状态。
 */
data class ShareStats(
    val cardCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val tooNarrowCount: Int,
    val punctLeadCount: Int,
    val widowCount: Int,
    val sentenceCutCount: Int,
    val commaCutCount: Int,
    val hardCutCount: Int,
    val wholeCount: Int,
    val minHeightCount: Int,
    val clearCount: Int,
    val overlapCount: Int,
    val averageLines: Double,
    val averageCardHeightPx: Double,
    val maxCardHeightPx: Int,
) {
    companion object {
        /** 空统计：全归零，避免 0 被误读成「跑过一趟但无残余」。 */
        val Empty: ShareStats = ShareStats(
            cardCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            tooNarrowCount = 0,
            punctLeadCount = 0,
            widowCount = 0,
            sentenceCutCount = 0,
            commaCutCount = 0,
            hardCutCount = 0,
            wholeCount = 0,
            minHeightCount = 0,
            clearCount = 0,
            overlapCount = 0,
            averageLines = 0.0,
            averageCardHeightPx = 0.0,
            maxCardHeightPx = 0,
        )

        /**
         * 由本批采样汇总统计；空批返回 [Empty] 口径的零值，均值 / 最大值不做历史外推。
         */
        fun of(records: List<ShareCardRecord>): ShareStats {
            if (records.isEmpty()) return Empty

            val averageLines = records.sumOf { it.bodyLineCount }.toDouble() / records.size
            val averageHeight = records.sumOf { it.cardHeightPx }.toDouble() / records.size
            val maxHeight = records.maxOf { it.cardHeightPx }

            return ShareStats(
                cardCount = records.size,
                invalidCount = records.count { it.invalid },
                assumedCount = records.count { it.assumed },
                tooNarrowCount = records.count { it.tooNarrow },
                punctLeadCount = records.count { it.punctLead },
                widowCount = records.count { it.widow },
                sentenceCutCount = records.count { it.trimMode == TrimMode.SENTENCE_CUT },
                commaCutCount = records.count { it.trimMode == TrimMode.COMMA_CUT },
                hardCutCount = records.count { it.trimMode == TrimMode.HARD_CUT },
                wholeCount = records.count { it.trimMode == TrimMode.WHOLE },
                minHeightCount = records.count { it.minHeight },
                clearCount = records.count { it.clear },
                overlapCount = records.count { it.overlap },
                averageLines = averageLines,
                averageCardHeightPx = averageHeight,
                maxCardHeightPx = maxHeight,
            )
        }
    }
}

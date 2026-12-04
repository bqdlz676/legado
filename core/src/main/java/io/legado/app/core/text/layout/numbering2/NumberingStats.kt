package io.legado.app.core.text.layout.numbering2

/**
 * 编号编排统计快照：项数 / 四类项数 / 各标记次数 / 最大编号 / 缺号总数 / 悬空引用数。
 *
 * 〔口径〕计数只累加不回写编排与核对裁决；空输入全零。快照只读，供版式复盘与
 * 编号对账；标记口径与 [NumberingAssign] / [NumberingAudit] 同系。
 *
 * @property itemCount 入参条目数。
 * @property figureCount 图类项数。
 * @property tableCount 表类项数。
 * @property noteCount 注类项数。
 * @property itemKindCount 分项类项数。
 * @property invalidCount 种类或体制回落留痕次数。
 * @property assumedCount 未识别按默认假设采用次数。
 * @property perChapterCount 章内重起体制条目数。
 * @property globalCount 全书连号体制条目数。
 * @property styledCount 字形套式条目数。
 * @property orphanChapterCount 缺章号归章 0 的条目数。
 * @property overCapCount 超可注入上限仍给号的条目数。
 * @property emptyCount 空集留痕次数（0 / 1）。
 * @property gapCount 缺号事件组数。
 * @property duplicateCount 重复号事件数。
 * @property outOfOrderCount 章内乱序事件数。
 * @property danglingRefCount 悬空引用事件数。
 * @property cleanCount 全通过留痕（0 / 1）。
 * @property maxNumber 条目最大编号；无条目为 0。
 * @property missingTotal 缺号总数（缺失号码个数）。
 * @property danglingTotal 悬空引用总数。
 */
data class NumberingStats(
    val itemCount: Int,
    val figureCount: Int,
    val tableCount: Int,
    val noteCount: Int,
    val itemKindCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val perChapterCount: Int,
    val globalCount: Int,
    val styledCount: Int,
    val orphanChapterCount: Int,
    val overCapCount: Int,
    val emptyCount: Int,
    val gapCount: Int,
    val duplicateCount: Int,
    val outOfOrderCount: Int,
    val danglingRefCount: Int,
    val cleanCount: Int,
    val maxNumber: Int,
    val missingTotal: Int,
    val danglingTotal: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无条目」。 */
        val Empty: NumberingStats = NumberingStats(
            itemCount = 0, figureCount = 0, tableCount = 0, noteCount = 0, itemKindCount = 0,
            invalidCount = 0, assumedCount = 0,
            perChapterCount = 0, globalCount = 0, styledCount = 0,
            orphanChapterCount = 0, overCapCount = 0, emptyCount = 0,
            gapCount = 0, duplicateCount = 0, outOfOrderCount = 0,
            danglingRefCount = 0, cleanCount = 0,
            maxNumber = 0, missingTotal = 0, danglingTotal = 0,
        )

        /**
         * 汇总一趟入参、分配结果与核对报告。
         *
         * @param items 入参条目表。
         * @param assignment 编号分配结果。
         * @param report 核对报告。
         */
        fun summarize(
            items: List<NumberItem>,
            assignment: Assignment,
            report: AuditReport,
        ): NumberingStats {
            if (items.isEmpty() && assignment.empty) return Empty

            val entries = assignment.entries
            return NumberingStats(
                itemCount = items.size,
                figureCount = entries.count { it.kind == Kind.FIGURE },
                tableCount = entries.count { it.kind == Kind.TABLE },
                noteCount = entries.count { it.kind == Kind.NOTE },
                itemKindCount = entries.count { it.kind == Kind.ITEM },
                invalidCount = entries.count { it.invalid },
                assumedCount = entries.count { it.assumed },
                perChapterCount = entries.count { it.schemeTag == "perChapter" },
                globalCount = entries.count { it.schemeTag == "global" },
                styledCount = entries.count { it.schemeTag == "styled" },
                orphanChapterCount = entries.count { it.orphanChapter },
                overCapCount = entries.count { it.overCap },
                emptyCount = if (assignment.empty) 1 else 0,
                gapCount = report.gaps.size,
                duplicateCount = report.duplicates.size,
                outOfOrderCount = report.outOfOrder.size,
                danglingRefCount = report.danglingRefs.size,
                cleanCount = if (report.clean) 1 else 0,
                maxNumber = entries.maxOfOrNull { it.number } ?: 0,
                missingTotal = report.gaps.sumOf { it.missing.size },
                danglingTotal = report.danglingRefs.size,
            )
        }
    }
}

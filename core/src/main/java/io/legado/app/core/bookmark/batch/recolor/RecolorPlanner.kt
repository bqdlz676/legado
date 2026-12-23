package io.legado.app.core.bookmark.batch.recolor

/**
 * 批量改色规划：把归类后的有效项装配成稳定排序的改色明细与跳过清单。
 *
 * 为什么独立成件：排序与装配是纯变换，不碰准入口径；规划件可单独断言
 * 「同输入两次顺序一致」，归类件改坏不会波及这里的排序规则。
 */
internal object RecolorPlanner {

    /** 跳过清单稳定排序：原因权重 → id；同输入两次顺序一致，不随选择序裸排。 */
    private val SKIP_ORDER: Comparator<RecolorSkipped> = compareBy(
        { it.reason.rank },
        { it.id },
    )

    /**
     * 装配改色汇总字段（不含时间戳，时间戳由门面件注入，保持本件无时钟依赖）。
     *
     * @param validation 准入归类结果。
     * @param targetColor 批量目标色；明细 toColor 统一取此值。
     */
    fun plan(validation: RecolorValidator.Validation, targetColor: Int): Planned {
        val changes = validation.valid
            .map { hit ->
                RecolorChange(
                    id = hit.id,
                    bookId = hit.bookId,
                    chapterIndex = hit.chapterIndex,
                    fromColor = hit.color,
                    toColor = targetColor,
                )
            }
            .sortedBy { it.id }
        val skipped = validation.skipped.sortedWith(SKIP_ORDER)
        return Planned(
            changedCount = changes.size,
            unchangedCount = validation.unchanged,
            changes = changes,
            skipped = skipped,
        )
    }

    /** 规划中间产物：计数与清单；不对外暴露。 */
    internal data class Planned(
        val changedCount: Int,
        val unchangedCount: Int,
        val changes: List<RecolorChange>,
        val skipped: List<RecolorSkipped>,
    )
}

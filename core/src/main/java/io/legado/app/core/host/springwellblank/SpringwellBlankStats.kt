package io.legado.app.core.host.springwellblank

/**
 * 空态兜底汇总：统计一批兜底模型的修复率、可用率、极端情形分布与原始残缺构成。
 * 适用条件：只汇总 host 已产出的兜底模型；空列表各项记 0，不抛异常。
 */
data class SpringwellBlankStats(
    // 样本总条数：送入汇总的全部兜底模型
    val totalCount: Int,
    // 经过兜底修复的条数：recovered 为 true 的样本
    val recoveredCount: Int,
    // 三项可用值齐备的条数：可用值均为正有限数
    val usableCount: Int,
    // 极巨情形条数：按情形归类为 HUGE 的样本
    val hugeCount: Int,
    // 极微情形条数：按情形归类为 TINY 的样本
    val tinyCount: Int,
    // 原始字段中极巨取值次数：逐项扫描面阔、进深、檐高原始值
    val rawHugeCount: Int,
    // 原始字段中极微取值次数：逐项扫描低于极微阈值的正值
    val rawTinyCount: Int,
    // 原始字段中非正取值次数：零与负值合计
    val rawNonPositiveCount: Int,
    // 原始字段中非数值取值次数：NaN 与无穷合计
    val rawNonNumericCount: Int,
    // 各情形修复标记：键为情形，值为该情形首条模型是否经过修复
    val perCaseRecovered: Map<BlankCase, Boolean>,
    // 注记平均长度（字符）；无样本记 0.0
    val averageNoteLength: Double,
    // 按情形分组的模型：键为六类情形，值为该情形首条模型
    val byCase: Map<BlankCase, SpringwellBlankModel>
) {

    /** 修复率：修复条数占总条数，空列表记 0.0。 */
    fun recoveredRate(): Double {
        return if (totalCount == 0) 0.0 else recoveredCount.toDouble() / totalCount
    }

    /** 某情形是否有样本：供空态卡片逐类点亮判断。 */
    fun hasCase(case: BlankCase): Boolean = byCase.containsKey(case)

    /** 某情形修复标记直引：未收录记 false，避免上层判空。 */
    fun recoveredOf(case: BlankCase): Boolean = perCaseRecovered[case] ?: false

    companion object {

        /** 汇总入口：一次遍历完成修复、可用、极端计数、原始残缺扫描与分组留档。 */
        fun summarize(models: List<SpringwellBlankModel>): SpringwellBlankStats {
            val host = SpringwellBlankHost()
            var recovered = 0
            var usable = 0
            var huge = 0
            var tiny = 0
            var rawHuge = 0
            var rawTiny = 0
            var rawNonPositive = 0
            var rawNonNumeric = 0
            var noteLengthSum = 0
            val grouped = HashMap<BlankCase, SpringwellBlankModel>()
            val recoveredMap = HashMap<BlankCase, Boolean>()
            for (model in models) {
                if (model.recovered) recovered += 1
                if (model.isUsable()) usable += 1
                if (model.case == BlankCase.HUGE) huge += 1
                if (model.case == BlankCase.TINY) tiny += 1
                noteLengthSum += model.note.length
                val raws = listOf(model.rawWidth, model.rawDepth, model.rawHeight)
                for (raw in raws) {
                    when {
                        host.rawIsNonNumeric(raw) -> rawNonNumeric += 1
                        host.rawIsNonPositive(raw) -> rawNonPositive += 1
                        host.rawIsHuge(raw) -> rawHuge += 1
                        host.rawIsTiny(raw) -> rawTiny += 1
                    }
                }
                if (!grouped.containsKey(model.case)) {
                    grouped[model.case] = model
                    recoveredMap[model.case] = model.recovered
                }
            }
            val averageNote = if (models.isEmpty()) 0.0 else noteLengthSum.toDouble() / models.size
            return SpringwellBlankStats(
                totalCount = models.size,
                recoveredCount = recovered,
                usableCount = usable,
                hugeCount = huge,
                tinyCount = tiny,
                rawHugeCount = rawHuge,
                rawTinyCount = rawTiny,
                rawNonPositiveCount = rawNonPositive,
                rawNonNumericCount = rawNonNumeric,
                perCaseRecovered = recoveredMap,
                averageNoteLength = averageNote,
                byCase = grouped
            )
        }
    }
}

package io.legado.app.core.host.inkingstep

/**
 * 刷印阶段统计：对一批落阶结果做工序分布快照。
 * 只消费 Host 产出的不可变结果；非法采样不计入工序分布，只在 invalidCount 留痕。
 */
data class InkingStepStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val stageBreakdown: Map<String, Int>,
    val inkBreakdown: Map<String, Int>,
    val pressureBreakdown: Map<String, Int>,
    val dominantStage: String,
    val dominantRatio: Double,
    val inkRichCount: Int,
    val pressureHeavyCount: Int,
    val adjacentTransitionCount: Int,
    val dryInkCount: Int,
    val lightPressureCount: Int,
    val totalTransitionCount: Int
) {

    /** 快照自报：统计对象不可变，返回自身即当前口径快照。 */
    fun snapshot(): InkingStepStats = this

    companion object {

        /** 空态口径：计数归零、分布为空表、主工序名留空串，避免空引用。 */
        val Empty = InkingStepStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            stageBreakdown = emptyMap(),
            inkBreakdown = emptyMap(),
            pressureBreakdown = emptyMap(),
            dominantStage = "",
            dominantRatio = 0.0,
            inkRichCount = 0,
            pressureHeavyCount = 0,
            adjacentTransitionCount = 0,
            dryInkCount = 0,
            lightPressureCount = 0,
            totalTransitionCount = 0
        )

        /** 汇总一批落阶结果；工序/墨量/压力三张分布表都只统计有效采样。 */
        fun summarize(results: List<InkingStepResult>): InkingStepStats {
            if (results.isEmpty()) {
                return Empty
            }
            val valid = results.filter { it.errorCode == InkingStepCode.OK }
            val invalid = results.size - valid.size
            val stageMap = mutableMapOf<String, Int>()
            val inkMap = mutableMapOf<String, Int>()
            val pressMap = mutableMapOf<String, Int>()
            for (item in valid) {
                stageMap[item.stage.label] = (stageMap[item.stage.label] ?: 0) + 1
                inkMap[item.inkTier.label] = (inkMap[item.inkTier.label] ?: 0) + 1
                pressMap[item.pressureTier.label] = (pressMap[item.pressureTier.label] ?: 0) + 1
            }
            val dominant = stageMap.maxByOrNull { it.value }
            val dominantLabel = dominant?.key ?: ""
            val dominantRatio = ratio(dominant?.value ?: 0, valid.size)
            return InkingStepStats(
                total = results.size,
                validCount = valid.size,
                invalidCount = invalid,
                stageBreakdown = stageMap,
                inkBreakdown = inkMap,
                pressureBreakdown = pressMap,
                dominantStage = dominantLabel,
                dominantRatio = dominantRatio,
                inkRichCount = valid.count { it.inkTier == InkTier.RICH },
                pressureHeavyCount = valid.count {
                    it.pressureTier == PressureTier.HEAVY || it.pressureTier == PressureTier.EXTREME
                },
                adjacentTransitionCount = countAdjacent(valid),
                dryInkCount = valid.count { it.inkTier == InkTier.DRY },
                lightPressureCount = valid.count { it.pressureTier == PressureTier.LIGHT },
                totalTransitionCount = valid.size - 1
            )
        }

        /** 相邻衔接计数：逐对比较有效采样的阶段序号，差 1 计一次相邻；空表与单条均为 0。 */
        private fun countAdjacent(valid: List<InkingStepResult>): Int {
            var count = 0
            for (index in 1 until valid.size) {
                val prev = valid[index - 1].stage.code
                val curr = valid[index].stage.code
                if (kotlin.math.abs(prev - curr) == 1) {
                    count += 1
                }
            }
            return count
        }

        /** 占比口径：分母为零回落 0，杜绝除零产生 NaN。 */
        private fun ratio(part: Int, whole: Int): Double {
            if (whole <= 0) return 0.0
            return part.toDouble() / whole
        }
    }
}

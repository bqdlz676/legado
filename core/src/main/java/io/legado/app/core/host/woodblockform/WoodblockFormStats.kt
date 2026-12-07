package io.legado.app.core.host.woodblockform

/**
 * 版式形制统计：对一批核算结果做汇总快照。
 * 统计口径只消费 Host 产出的不可变结果，不反向修改原值；空列表返回 Empty 常量。
 */
data class WoodblockFormStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val validRatio: Double,
    val totalCapacity: Int,
    val avgCapacity: Double,
    val maxCapacity: Int,
    val minCapacity: Int,
    val avgCellWidth: Double,
    val avgCellHeight: Double,
    val avgTopMargin: Double,
    val avgBottomMargin: Double,
    val avgBlankRatio: Double,
    val overflowCount: Int,
    val minCellWidth: Double,
    val maxCellWidth: Double,
    val avgOccupiedArea: Double,
    val errorBreakdown: Map<Int, Int>
) {

    /** 快照自报：统计对象本身不可变，直接返回自身即为当前口径快照，不另做拷贝。 */
    fun snapshot(): WoodblockFormStats = this

    companion object {

        /** 空态口径：全部计数为零、均值为零、错误分布为空表，避免调用方处理空引用。 */
        val Empty = WoodblockFormStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            validRatio = 0.0,
            totalCapacity = 0,
            avgCapacity = 0.0,
            maxCapacity = 0,
            minCapacity = 0,
            avgCellWidth = 0.0,
            avgCellHeight = 0.0,
            avgTopMargin = 0.0,
            avgBottomMargin = 0.0,
            avgBlankRatio = 0.0,
            overflowCount = 0,
            minCellWidth = 0.0,
            maxCellWidth = 0.0,
            avgOccupiedArea = 0.0,
            errorBreakdown = emptyMap()
        )

        /** 汇总一批核算结果；仅 valid 条目进入几何均值与容量统计，非法条目只进错误分布。 */
        fun summarize(results: List<WoodblockFormResult>): WoodblockFormStats {
            if (results.isEmpty()) {
                return Empty
            }
            val valid = results.filter { it.valid }
            val invalid = results.filter { !it.valid }
            val capacityList = valid.map { it.capacity }
            val breakdown = mutableMapOf<Int, Int>()
            for (item in invalid) {
                breakdown[item.errorCode] = (breakdown[item.errorCode] ?: 0) + 1
            }
            val validSize = valid.size
            return WoodblockFormStats(
                total = results.size,
                validCount = validSize,
                invalidCount = invalid.size,
                validRatio = ratio(validSize, results.size),
                totalCapacity = capacityList.sum(),
                avgCapacity = avgInt(capacityList),
                maxCapacity = capacityList.maxOrNull() ?: 0,
                minCapacity = capacityList.minOrNull() ?: 0,
                avgCellWidth = avgDouble(valid.map { it.cell.cellWidth }),
                avgCellHeight = avgDouble(valid.map { it.cell.cellHeight }),
                avgTopMargin = avgDouble(valid.map { it.topMargin }),
                avgBottomMargin = avgDouble(valid.map { it.bottomMargin }),
                avgBlankRatio = avgDouble(valid.map { it.blankRatio }),
                overflowCount = invalid.count { it.errorCode == WoodblockFormCode.HEIGHT_OVERFLOW },
                minCellWidth = valid.minOfOrNull { it.cell.cellWidth } ?: 0.0,
                maxCellWidth = valid.maxOfOrNull { it.cell.cellWidth } ?: 0.0,
                avgOccupiedArea = avgDouble(valid.map { it.occupiedArea }),
                errorBreakdown = breakdown
            )
        }

        /** 占比口径：分母为零时回落 0，杜绝除零；用于合格率等比例字段。 */
        private fun ratio(part: Int, whole: Int): Double {
            if (whole <= 0) return 0.0
            return part.toDouble() / whole
        }

        /** 整数均值：空表回落 0，避免把无样本情形算成 NaN 污染台账。 */
        private fun avgInt(values: List<Int>): Double {
            if (values.isEmpty()) return 0.0
            return values.average()
        }

        /** 浮点均值：空表回落 0；与整数均值分开是为了类型口径清晰，不互相强转。 */
        private fun avgDouble(values: List<Double>): Double {
            if (values.isEmpty()) return 0.0
            return values.average()
        }
    }
}

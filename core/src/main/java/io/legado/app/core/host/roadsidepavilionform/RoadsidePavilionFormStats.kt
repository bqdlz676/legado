package io.legado.app.core.host.roadsidepavilionform

/**
 * 路亭形制汇总：对一批测算模型做有效率、容量、面积档位、通风档位与待客档位统计。
 * 适用条件：只统计 host 已产出的模型，不再回改尺寸；空列表各项记 0，不抛异常。
 */
data class RoadsidePavilionFormStats(
    // 有效模型条数：错误码为 0 的样本
    val validCount: Int,
    // 无效模型条数：含各类越界与非数值样本
    val invalidCount: Int,
    // 有效样本可待客总数：用于一路驿站容量对照
    val totalGuests: Int,
    // 有效样本平均遮雨面积（平方米）；无有效样本记 0.0
    val averageArea: Double,
    // 有效样本平均通风比；无有效样本记 0.0
    val averageRatio: Double,
    // 有效样本人均占地均值；无有效样本记 0.0
    val averageDensity: Double,
    // 小亭档条数：遮雨面积低于低档阈值
    val bandLow: Int,
    // 中亭档条数：遮雨面积落在中档区间
    val bandMid: Int,
    // 大亭档条数：遮雨面积高于高档阈值
    val bandHigh: Int,
    // 通风闭塞条数：通风比低于闭塞线
    val ventClosed: Int,
    // 通风适中条数：通风比落在两线之间
    val ventBalanced: Int,
    // 通风通透条数：通风比高于通透线
    val ventOpen: Int,
    // 待客小亭条数：待客数低于中亭线
    val gradeSmall: Int,
    // 待看中亭条数：待客数落在两线之间
    val gradeMid: Int,
    // 待客大亭条数：待客数高于大亭线
    val gradeLarge: Int,
    // 最大有效遮雨面积；无有效样本记 0.0
    val largestArea: Double,
    // 各错误码出现次数：键为错误码，值为条数，便于定位是哪一厢量错最多
    val errorCodeCounts: Map<Int, Int>
) {

    /** 样本总条数：有效与无效之和，汇总卡片直接引用。 */
    fun totalCount(): Int = validCount + invalidCount

    /** 有效率：有效条数占总条数，空列表记 0.0，避免除零。 */
    fun validRate(): Double {
        val total = totalCount()
        return if (total == 0) 0.0 else validCount.toDouble() / total
    }

    /** 通风可用条数：适中与通透之和，闭塞档不计入可用。 */
    fun ventUsableCount(): Int = ventBalanced + ventOpen

    companion object {
        // 低档面积阈值（平方米）：低于此值视为路边小亭
        const val AREA_BAND_LOW: Double = 10.0
        // 高档面积阈值（平方米）：高于此值视为可集散的大亭
        const val AREA_BAND_HIGH: Double = 30.0

        /** 面积归档：(0,10) 小亭，[10,30] 中亭，(30,∞) 大亭；非法面积归空串。 */
        fun bandOf(area: Double): String = when {
            !area.isFinite() || area <= 0.0 -> ""
            area < AREA_BAND_LOW -> "低"
            area <= AREA_BAND_HIGH -> "中"
            else -> "高"
        }

        /** 汇总入口：遍历一次完成计数、累加与双档归档，无效样本只入错误码统计。 */
        fun summarize(models: List<RoadsidePavilionFormModel>): RoadsidePavilionFormStats {
            val host = RoadsidePavilionFormHost()
            var valid = 0
            var invalid = 0
            var guests = 0
            var areaSum = 0.0
            var ratioSum = 0.0
            var densitySum = 0.0
            var low = 0
            var mid = 0
            var high = 0
            var closed = 0
            var balanced = 0
            var open = 0
            var small = 0
            var middle = 0
            var large = 0
            var largest = 0.0
            val codeCounts = HashMap<Int, Int>()
            for (model in models) {
                if (model.isValid()) {
                    valid += 1
                    guests += model.guests
                    areaSum += model.rainArea
                    ratioSum += model.ventilationRatio
                    densitySum += host.densityPerGuest(model)
                    when (bandOf(model.rainArea)) {
                        "低" -> low += 1
                        "中" -> mid += 1
                        "高" -> high += 1
                    }
                    when (host.ratioBand(model.ventilationRatio)) {
                        "闭塞" -> closed += 1
                        "适中" -> balanced += 1
                        "通透" -> open += 1
                    }
                    when (host.capacityGrade(model.guests)) {
                        "小亭" -> small += 1
                        "中亭" -> middle += 1
                        "大亭" -> large += 1
                    }
                    if (model.rainArea > largest) largest = model.rainArea
                } else {
                    invalid += 1
                    val prior = codeCounts[model.errorCode] ?: 0
                    codeCounts[model.errorCode] = prior + 1
                }
            }
            val averageArea = if (valid == 0) 0.0 else areaSum / valid
            val averageRatio = if (valid == 0) 0.0 else ratioSum / valid
            val averageDensity = if (valid == 0) 0.0 else densitySum / valid
            return RoadsidePavilionFormStats(
                validCount = valid,
                invalidCount = invalid,
                totalGuests = guests,
                averageArea = averageArea,
                averageRatio = averageRatio,
                averageDensity = averageDensity,
                bandLow = low,
                bandMid = mid,
                bandHigh = high,
                ventClosed = closed,
                ventBalanced = balanced,
                ventOpen = open,
                gradeSmall = small,
                gradeMid = middle,
                gradeLarge = large,
                largestArea = largest,
                errorCodeCounts = codeCounts
            )
        }
    }
}

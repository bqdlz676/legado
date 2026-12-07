package io.legado.app.core.host.maskfaceform

// 面具形态汇总：对一批测算结果做聚合，供档案页与排序链路读取。
// 为什么聚合单独成文件：Host 负责单条判定，Stats 负责批量归纳，
// 两者职责分开后，单条口径调整不会牵动汇总代码。

/** 汇总结果契约。所有均值只在有效条目上计算；无效条目不参与比值平均，
 *  但计入总数与无效数，保证坏数据占比可见。 */
data class MaskfaceFormStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgCoverageRatio: Double,
    val avgEyeRatio: Double,
    val freedomMin: Int,
    val freedomMax: Int,
    val avgRodRatio: Double,
    val nuoCount: Int,
    val shadowCount: Int,
    val narrowCount: Int,
    val middleCount: Int,
    val wideCount: Int,
    val rodShortCount: Int,
    val rodBalancedCount: Int,
    val rodLongCount: Int,
    val invalidCodes: Map<Int, Int>
) {
    /** 有效占比：排序链路用它判断这批面具档案是否值得进入排练计划。 */
    val validRatio: Double
        get() = if (total <= 0) 0.0 else validCount.toDouble() / total
}

/** 汇总计算器。无状态，纯函数输入输出。 */
class MaskfaceFormStatsCalculator {

    /** 主汇总入口。空列表返回全零汇总，不抛异常；
     *  适用条件：调用方传入的是 Host.evaluateAll 的同序结果列表。 */
    fun summarize(results: List<MaskfaceFormResult>): MaskfaceFormStats {
        val total = results.size
        if (total == 0) {
            return emptyStats()
        }

        var valid = 0
        var invalid = 0
        var coverageSum = 0.0
        var eyeSum = 0.0
        var rodSum = 0.0
        var freedomMin = Int.MAX_VALUE
        var freedomMax = 0
        var nuo = 0
        var shadow = 0
        var narrow = 0
        var middle = 0
        var wide = 0
        var rodShort = 0
        var rodBalanced = 0
        var rodLong = 0
        val invalidCodes = HashMap<Int, Int>()

        for (result in results) {
            if (result.isValid) {
                valid += 1
                coverageSum += result.coverageRatio
                eyeSum += result.eyeRatio
                rodSum += result.rodRatio
                freedomMin = minOf(freedomMin, result.freedom)
                freedomMax = maxOf(freedomMax, result.freedom)
                if (result.note == MaskfaceFormAnchor.NOTE_NUO) {
                    nuo += 1
                } else {
                    shadow += 1
                }
                // 覆盖比分档与杆长分档只在有效条目上计数，失败占位零不参与分档。
                when (MaskfaceFormLevel.coverageLabel(result.coverageRatio)) {
                    "窄" -> narrow += 1
                    "宽" -> wide += 1
                    else -> middle += 1
                }
                when (MaskfaceFormLevel.rodLabel(result.rodRatio)) {
                    "短" -> rodShort += 1
                    "长" -> rodLong += 1
                    else -> rodBalanced += 1
                }
            } else {
                invalid += 1
                invalidCodes[result.errorCode] = (invalidCodes[result.errorCode] ?: 0) + 1
            }
        }

        // 空有效集合时自由度极值回落为零，避免保留 Int.MAX_VALUE 污染展示。
        val resolvedMin = if (valid == 0) 0 else freedomMin
        return MaskfaceFormStats(
            total = total,
            validCount = valid,
            invalidCount = invalid,
            avgCoverageRatio = mean(coverageSum, valid),
            avgEyeRatio = mean(eyeSum, valid),
            freedomMin = resolvedMin,
            freedomMax = freedomMax,
            avgRodRatio = mean(rodSum, valid),
            nuoCount = nuo,
            shadowCount = shadow,
            narrowCount = narrow,
            middleCount = middle,
            wideCount = wide,
            rodShortCount = rodShort,
            rodBalancedCount = rodBalanced,
            rodLongCount = rodLong,
            invalidCodes = invalidCodes
        )
    }

    /** 均值 helper：样本数为零时返回零，不做除零运算。
     *  为什么均值只算有效样本：无效条目的比值字段是失败占位零，
     *  混入会把均值压向零，形成假性保守。 */
    private fun mean(sum: Double, count: Int): Double {
        return if (count <= 0) 0.0 else sum / count
    }

    /** 空清单汇总：全零兜底，保证上层拿到的对象永远字段完整。 */
    private fun emptyStats(): MaskfaceFormStats {
        return MaskfaceFormStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            avgCoverageRatio = 0.0,
            avgEyeRatio = 0.0,
            freedomMin = 0,
            freedomMax = 0,
            avgRodRatio = 0.0,
            nuoCount = 0,
            shadowCount = 0,
            narrowCount = 0,
            middleCount = 0,
            wideCount = 0,
            rodShortCount = 0,
            rodBalancedCount = 0,
            rodLongCount = 0,
            invalidCodes = emptyMap()
        )
    }
}

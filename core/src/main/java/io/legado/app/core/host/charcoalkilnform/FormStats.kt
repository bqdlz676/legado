package io.legado.app.core.host.charcoalkilnform

import kotlin.math.max
import kotlin.math.min

/**
 * 窑体形制批次统计：汇总多窑推算结果，给出总量、均值与极值。
 * 空列表返回全零确定对象，不抛异常；非法窑次不计入有效合计。
 */
data class FormSummary(
    val batchCount: Int,
    val validCount: Int,
    val overloadCount: Int,
    val totalVolumeM3: Double,
    val totalEarthKg: Double,
    val totalCharcoalKg: Double,
    val averageFillRatio: Double,
    val maxCharcoalKg: Double,
    val minCharcoalKg: Double,
)

class FormStats {

    /** 汇总入口：逐条累加，只把 status 为 OK 的窑次计入工艺合计。 */
    fun summarize(results: List<FormResult>): FormSummary {
        if (results.isEmpty()) {
            return emptySummary()
        }

        var valid = 0
        var overload = 0
        var volume = 0.0
        var earth = 0.0
        var charcoal = 0.0
        var fillSum = 0.0
        var maxChar = 0.0
        var minChar = Double.POSITIVE_INFINITY

        for (result in results) {
            when (result.status) {
                FormCode.OK -> {
                    valid += 1
                    volume += result.volumeM3
                    earth += result.sealingEarthKg
                    charcoal += result.charcoalKg
                    fillSum += result.fillRatio
                    maxChar = max(maxChar, result.charcoalKg)
                    minChar = min(minChar, result.charcoalKg)
                }
                FormCode.ERR_OVERLOAD -> overload += 1
                else -> {
                    // 其余错误码只计数在册，不参与总量，避免越界值污染均值。
                }
            }
        }

        // 有效窑次为零时极值回零，避免正无穷进入汇总字段。
        val finalMin = if (valid == 0) 0.0 else minChar
        val averageFill = safeRatio(fillSum, valid.toDouble())

        return FormSummary(
            batchCount = results.size,
            validCount = valid,
            overloadCount = overload,
            totalVolumeM3 = volume,
            totalEarthKg = earth,
            totalCharcoalKg = charcoal,
            averageFillRatio = averageFill,
            maxCharcoalKg = maxChar,
            minCharcoalKg = finalMin,
        )
    }

    /** 有效窑次的平均单窑出炭量；无有效窑次返回 0。 */
    fun averageCharcoalPerBatch(results: List<FormResult>): Double {
        val summary = summarize(results)
        return safeRatio(summary.totalCharcoalKg, summary.validCount.toDouble())
    }

    /** 出炭量与封土用量之比：封土负担越轻，单位窑次的炭效越高。 */
    fun charcoalToEarthRatio(results: List<FormResult>): Double {
        val summary = summarize(results)
        return safeRatio(summary.totalCharcoalKg, summary.totalEarthKg)
    }

    /** 有效窑次占比：用于判断一批注记里有多少窑次数据可直接采用。 */
    fun validRatio(results: List<FormResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return safeRatio(summarize(results).validCount.toDouble(), results.size.toDouble())
    }

    /** 取一批结果里出炭量最大的窑次；空列表返回 null 由上层判空，主链路不依赖它。 */
    fun topCharcoal(results: List<FormResult>): FormResult? {
        return results.filter { it.status == FormCode.OK }.maxByOrNull { it.charcoalKg }
    }

    /** 单位容积封土用量（千克每立方米）：封土负担的疏密指标。 */
    fun earthPerVolume(results: List<FormResult>): Double {
        val summary = summarize(results)
        return safeRatio(summary.totalEarthKg, summary.totalVolumeM3)
    }

    /** 装填比最差的有效窑次；无有效窑次返回 0。 */
    fun worstFill(results: List<FormResult>): Double {
        val valid = results.filter { it.status == FormCode.OK }
        if (valid.isEmpty()) return 0.0
        return valid.minOf { it.fillRatio }
    }

    /** 超载窑次占比：用于判断一批注记里装窑设计是否普遍超容。 */
    fun overloadRatio(results: List<FormResult>): Double {
        if (results.isEmpty()) return 0.0
        return safeRatio(summarize(results).overloadCount.toDouble(), results.size.toDouble())
    }

    /** 封土换炭比：每千克封土对应多少千克炭，数值越高窑体用料越省。 */
    fun charcoalPerEarth(results: List<FormResult>): Double {
        val summary = summarize(results)
        return safeRatio(summary.totalCharcoalKg, summary.totalEarthKg)
    }

    /** 空态兜底：全零结构，保证统计接口在无数据时仍返回确定对象。 */
    private fun emptySummary(): FormSummary {
        return FormSummary(
            batchCount = 0,
            validCount = 0,
            overloadCount = 0,
            totalVolumeM3 = 0.0,
            totalEarthKg = 0.0,
            totalCharcoalKg = 0.0,
            averageFillRatio = 0.0,
            maxCharcoalKg = 0.0,
            minCharcoalKg = 0.0,
        )
    }

    /** 安全比值：分母非正返回 0，杜绝除零。 */
    private fun safeRatio(numerator: Double, denominator: Double): Double {
        if (denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }
}

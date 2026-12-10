package io.legado.app.core.host.colonnadeform

/**
 * 形制批次汇总：把多条 [FormResult] 聚合成计数、均值与分档分布，纯函数无副作用。
 * 适用条件：空批次返回全零汇总对象，不抛异常；非法条目只计入错误分布，不污染几何均值。
 */
data class FormStats(
    val sourceCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val validRatio: Double,
    val meanLength: Double,
    val minLength: Double,
    val maxLength: Double,
    val meanStepCount: Double,
    val meanRatio: Double,
    val minRatio: Double,
    val maxRatio: Double,
    val meanColumnCount: Double,
    val breakdown: List<FormCountBreakdown>,
    val lengthBands: List<FormLengthBandCount>,
    val stepBands: List<FormStepBandCount>,
    val densityBands: List<FormDensityBandCount>
)

class ColonnadeFormStats {

    private val host = ColonnadeFormHost()

    /** 汇总入口：对整批形制结果做有效性划分、几何均值与分档统计 */
    fun summarize(results: List<FormResult>): FormStats {
        // 合法条目参与几何均值统计；非法条目只计入错误分布，避免零值拉低均值
        val valid = results.filter { it.code == FormCode.OK }
        val invalid = results.size - valid.size
        val meanLength = averageOf(valid.map { it.totalLength })
        val minLength = valid.minOfOrNull { it.totalLength } ?: 0.0
        val maxLength = valid.maxOfOrNull { it.totalLength } ?: 0.0
        val meanStep = averageOf(valid.map { it.stepCount.toDouble() })
        val meanRatio = averageOf(valid.map { it.gridRatio })
        val minRatio = valid.minOfOrNull { it.gridRatio } ?: 0.0
        val maxRatio = valid.maxOfOrNull { it.gridRatio } ?: 0.0
        // 柱头数均值：按跨间数加一口径，由合法条目带回的开间数折算
        val meanColumns = averageOf(valid.map { host.columnCount(it.bayCount).toDouble() })
        // 错误分布：按结论码分组计数，保留全部出现过的码，未出现的码不列条
        val breakdown = FormCode.values().filter { code ->
            results.any { it.code == code }
        }.map { code ->
            FormCountBreakdown(code, results.count { it.code == code })
        }
        // 长度分档分布：复用宿主的分档口径，保证单条与批次口径一致
        val lengthBands = LengthBand.values().map { band ->
            FormLengthBandCount(band, valid.count { host.lengthBandOf(it) == band })
        }
        // 步数分档分布：按踏步档位统计合法条目数量
        val stepBands = StepBand.values().map { band ->
            FormStepBandCount(band, valid.count { host.stepBandOf(it) == band })
        }
        // 密度分档分布：按柱网疏密档位统计合法条目数量
        val densityBands = DensityBand.values().map { band ->
            FormDensityBandCount(band, valid.count { host.densityBandOf(it) == band })
        }
        return FormStats(
            sourceCount = results.size,
            validCount = valid.size,
            invalidCount = invalid,
            validRatio = ratioOf(valid.size, results.size),
            meanLength = meanLength,
            minLength = minLength,
            maxLength = maxLength,
            meanStepCount = meanStep,
            meanRatio = meanRatio,
            minRatio = minRatio,
            maxRatio = maxRatio,
            meanColumnCount = meanColumns,
            breakdown = breakdown,
            lengthBands = lengthBands,
            stepBands = stepBands,
            densityBands = densityBands
        )
    }

    /** 均值兜底：空列表返回 0.0，避免除零 */
    private fun averageOf(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size

    /** 占比兜底：总数为零时返回 0.0，避免除零 */
    private fun ratioOf(part: Int, total: Int): Double =
        if (total == 0) 0.0 else part.toDouble() / total
}

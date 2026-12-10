package io.legado.app.core.host.sezitherstep

/**
 * 瑟声五阶模型：宫、商、角、徵、羽。
 * 口径约束：只做纯比例与对数域分阶，不引音频库；阶边界在 Host 中写死，等值归属固定。
 */

/**
 * 一条阶边界：阶名、下界音分、上界音分（以宫为 0，一个八度 1200 音分）。
 * 边界采用左闭右开：low <= 音分 < high；等值归属在 Host 注释中写死，测试逐点覆盖。
 */
data class StepBoundary(
    val name: String,
    val lowCents: Double,
    val highCents: Double
)

/**
 * 落阶结果。degree 为阶名；ratio 是相对参考音的原始比；
 * octave 为归一化时剥掉的八度层数；cents 为归一化到 [0,1200) 后的音分。
 * ok=false 时 degree 给占位名，数值给安全默认，不返回 null。
 */
data class StepResult(
    val ok: Boolean,
    val errorCode: Int,
    val degree: String,
    val ratio: Double,
    val octave: Int,
    val cents: Double,
    val boundaries: List<StepBoundary>
)

/**
 * 分阶汇总：已分阶条数、各阶计数、非法条数、平均归一化音分。
 * 平均音分只统计 ok 样本，非法样本单独计数，避免 NaN 混入均值。
 */
data class StepStats(
    val classified: Int,
    val byDegree: Map<String, Int>,
    val invalid: Int,
    val meanCents: Double
)

package io.legado.app.core.charset.decide

/**
 * 编码识别结论。
 * charset：标准标签；confidence：0f..1f 置信度；reason：判定路径（bom / score / low-confidence / empty）。
 */
data class DecideReport(
    val charset: String,
    val confidence: Float,
    val reason: String,
)

package io.legado.app.core.host.meanderblank

/**
 * 空态归集结果。
 *
 * textKey：文案键，供外层查表渲染提示语；
 * suggestion：针对空态或降级情形给出的整数参数调整建议；
 * valid：参数齐备且为正时为真，空态与降级为假。
 */
data class MeanderBlankStats(
    val textKey: String,
    val suggestion: String,
    val valid: Boolean
)

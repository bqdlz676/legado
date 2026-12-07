package io.legado.app.core.sourcetpl.tplfill

/**
 * 填充结果快照；不可变。
 *
 * 〔口径〕终值 [text] 里所有可解析占位均已处置：命中的代入值，缺值 / 坏键 / 超限
 * 一律兜底为空串，原文不会残留 `{{...}}`（未闭合结构除外，那是解析侧问题）。
 *
 * @param text 填充后的终值字符串
 * @param traces 逐条留痕，按发生顺序；无留痕时为空表
 * @param substitutedCount 成功代入值的占位个数
 * @param missingCount 缺键兜底为空串的个数
 * @param invalidCount 非法键兜底为空串的个数
 * @param truncatedCount 循环 / 超限截断为空串的个数
 */
data class FillPlan(
    val text: String,
    val traces: List<FillTrace>,
    val substitutedCount: Int,
    val missingCount: Int,
    val invalidCount: Int,
    val truncatedCount: Int,
) {
    /** 是否有任何留痕；上层据此决定要不要在摘要里提示。 */
    val hasTrace: Boolean get() = traces.isNotEmpty()

    /** 留痕总数；与三个兜底分项之和一致，便于测试核对。 */
    val traceCount: Int get() = traces.size
}

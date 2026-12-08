package io.legado.app.core.verticaltext.flow

/**
 * 列流结果报告：实际列数、单列最大字数、剩余未排字数。
 * 纯数值快照，不含渲染状态。
 */
data class FlowReport(
    val columns: Int,
    val charsPerColumn: Int,
    val remainderChars: Int
)

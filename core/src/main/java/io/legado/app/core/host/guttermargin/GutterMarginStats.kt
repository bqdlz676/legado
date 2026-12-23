package io.legado.app.core.host.guttermargin

/**
 * 版心留白测算结果。
 *
 * 全部为整数：左右页边距与版心宽以像素为单位，每行实际字数为正整数。
 * 边距只描述水平方向；垂直方向的天地头由 gutterline / gutterauto 负责，
 * 本包不越界合并两套口径。
 */
data class GutterMarginStats(
    val marginLeft: Long,
    val marginRight: Long,
    val textWidth: Long,
    val charsPerLine: Int
)

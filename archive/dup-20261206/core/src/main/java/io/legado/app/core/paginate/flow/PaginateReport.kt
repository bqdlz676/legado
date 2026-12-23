package io.legado.app.core.paginate.flow

import kotlin.math.roundToInt

/**
 * 分页结果摘要数据：总行数 / 总页数 / 每页行数 / 字号倍率。
 *
 * @param totalLines 全局行流总行数
 * @param totalPages 分出来的总页数
 * @param linesPerPage 每页行数（定档容量）
 * @param fontScale 字号倍率（1.0 = 缺省字号；>1 放大，<1 缩小）
 */
data class PaginateReport(
    val totalLines: Int,
    val totalPages: Int,
    val linesPerPage: Int,
    val fontScale: Float,
)

/**
 * 生成单行中文摘要；不含换行符，可直接拼进状态行 / 调试浮层。
 *
 * 倍率保留两位小数，手工定点格式化，不走 `String.format`，避免默认locale把小数点
 * 输出成逗号。
 */
fun summarize(r: PaginateReport): String {
    return "共 ${r.totalPages} 页 / ${r.totalLines} 行，每页 ${r.linesPerPage} 行，" +
        "字号倍率 ${scaleText(r.fontScale)}"
}

/** 倍率 → 两位小数字符串；负数 / 脏倍率原样保留符号位。 */
private fun scaleText(scale: Float): String {
    val sign = if (scale < 0f) "-" else ""
    val absolute = kotlin.math.abs(scale)
    val hundredths = (absolute * 100).roundToInt()
    val intPart = hundredths / 100
    val frac = hundredths % 100
    return "$sign$intPart.${frac.toString().padStart(2, '0')}"
}

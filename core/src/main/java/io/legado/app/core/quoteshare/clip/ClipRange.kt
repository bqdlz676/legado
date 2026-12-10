package io.legado.app.core.quoteshare.clip

/**
 * 选区区间：章节正文偏移的左闭右开范围。
 * 偏移为原始字符下标，不含任何排版坐标换算。
 */
data class ClipRange(val start: Int, val end: Int) {

    /** 合法区间：起点非负，且终点必须大于起点（排除空区间）。 */
    fun isValid(): Boolean = start >= 0 && end > start
}

package io.legado.app.core.verticaltext.flow

/**
 * 列数配额裁剪：超出最大列数的部分并入剩余文本返回。
 * maxColumns <=0 视为不限列数，原样返回且剩余为空。
 */
object FlowQuota {

    fun limitColumns(columns: List<String>, maxColumns: Int): Pair<List<String>, String> {
        if (maxColumns <= 0) return columns to "" // 不限：不裁剪、无剩余
        if (columns.size <= maxColumns) return columns to ""
        val kept = columns.take(maxColumns)
        val remainder = columns.drop(maxColumns).joinToString("")
        return kept to remainder
    }
}

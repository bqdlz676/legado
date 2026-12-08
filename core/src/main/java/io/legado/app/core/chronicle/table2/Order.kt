package io.legado.app.core.chronicle.table2

/**
 * 排序键：字段名与升降序；空值恒排末位，不受方向影响。
 *
 * @param field 行表中的字段名
 * @param descending true 降序，false 升序
 */
data class KeySpec(val field: String, val descending: Boolean = false)

/**
 * 多键排序：主键先比，同键回落次一键；空值（null / 空白串）一律排末位。
 *
 * 行表为 字段 → 可空字符串 的映射；[sort] 返回新列表，不改原表。
 * 比较为字典序；空值末位口径对升 / 降序一致，避免降序把空值翻到最前。
 */
object RowOrder {

    /** 按 [keys] 逐级排序；键表为空时原样返回副本。 */
    fun sort(rows: List<Map<String, String?>>, keys: List<KeySpec>): List<Map<String, String?>> {
        if (keys.isEmpty()) return rows.toList()
        return rows.sortedWith(comparator(keys, depth = 0))
    }

    /** 递归构造逐级比较器：本级相同才交下一级。 */
    private fun comparator(keys: List<KeySpec>, depth: Int): Comparator<Map<String, String?>> {
        val key = keys[depth]
        val next = if (depth + 1 < keys.size) comparator(keys, depth + 1) else null
        return Comparator { a, b ->
            val av = a[key.field]?.takeIf { it.isNotBlank() }
            val bv = b[key.field]?.takeIf { it.isNotBlank() }
            // 空值恒排末位，不随升降序翻转；仅非空值的字典序按方向翻向。
            val nullCmp = when {
                av == null && bv == null -> 0
                av == null -> 1
                bv == null -> -1
                else -> 0
            }
            if (nullCmp != 0) {
                val r = nullCmp
                if (r != 0 || next == null) return@Comparator r else return@Comparator next.compare(a, b)
            }
            val dir = if (key.descending) -1 else 1
            val r = av!!.compareTo(bv!!) * dir
            if (r != 0 || next == null) r else next.compare(a, b)
        }
    }
}

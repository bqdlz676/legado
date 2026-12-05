package io.legado.app.core.a2.sortx2

/**
 * 多键排序的取值封装。
 *
 * 为什么把取值收成密封族而不是直接用 `Any?`：字符串序与数值序是两套不可互比的
 * 全序，混在一起比较必须先分清类型族；族标签在取值落库时就钉死，比较期不必再
 * 反复反射猜类型。
 */
sealed class SortValue {

    /** 文本取值；空串与 [Absent] 同视为空键，统一走 nullsLast。 */
    data class Text(val raw: String) : SortValue()

    /** 数值取值；Int/Long/Double 归一到 Double 比较，避免整数与浮点互比时抖动。 */
    data class Num(val raw: Double) : SortValue()

    /** 空键：未归类、未填或缺字段的占位。 */
    object Absent : SortValue()

    /** 类型族标签：列内是否混用就靠它判定。 */
    val family: Family
        get() = when (this) {
            is Text -> Family.TEXT
            is Num -> Family.NUMERIC
            is Absent -> Family.ABSENT
        }

    enum class Family { TEXT, NUMERIC, ABSENT }

    /** 空键判定：Absent 或纯空白文本都算空，避免 `"   "` 占住有效位置。 */
    fun isEmptySlot(): Boolean = when (this) {
        is Absent -> true
        is Text -> raw.isBlank()
        is Num -> false
    }

    companion object {
        /** 便捷构造：字符串走文本族，其余数值归数值族，null 归空键。 */
        fun of(raw: Any?): SortValue = when (raw) {
            null -> Absent
            is String -> Text(raw)
            is Int -> Num(raw.toDouble())
            is Long -> Num(raw.toDouble())
            is Double -> Num(raw)
            is Float -> Num(raw.toDouble())
            else -> Absent
        }
    }
}

/**
 * 一条参与排序的记录。
 *
 * @param id 稳定兜底键：主键次键都相等或失效时，按它定次序，保证同输入两次排序结果可复现
 * @param keys 与键位一一对应的取值；缺位用 [SortValue.Absent] 补位
 */
data class SortRecord(
    val id: String,
    val keys: List<SortValue>,
)

/** 排序后单条落位：携带它在各键位上命中的标记，供统计与上层回执。 */
data class SortedEntry(
    val record: SortRecord,
    /** 被标 nullsLast 的键位序号（空键置末）。 */
    val nullsLastSlots: List<Int>,
    /** 因列类型混用被跳过的键位序号。 */
    val invalidSlots: List<Int>,
)

/** 一轮排序的整体回执。 */
data class SortResult(
    val entries: List<SortedEntry>,
    /** 被判 invalid 作废的列序号（列内字符串与数值混用）。 */
    val invalidColumns: List<Int>,
)

/**
 * 主键 + 次键 + 稳定兜底的多键排序器。
 *
 * 为什么要稳定兜底：阅读列表里两条记录的业务键可能真的相等（同名同章），没有兜底
 * 键就会退化成相对次序随机，翻页时条目来回跳动；用 id 字典序收口，相等条目次序恒定。
 */
object MultiKeySort {

    /**
     * 对记录做多键排序。
     *
     * @param records 任意次序传入；内部不改动原列表，返回新的已排序列表
     */
    fun sort(records: List<SortRecord>): SortResult {
        if (records.isEmpty()) return SortResult(emptyList(), emptyList())

        val columnCount = records.maxOf { it.keys.size }
        val invalidColumns = (0 until columnCount).filter { columnMixed(records, it) }

        val ordered = records.sortedWith(comparator(records.size, invalidColumns))
        val entries = ordered.map { rec ->
            val nulls = mutableListOf<Int>()
            val invalid = mutableListOf<Int>()
            rec.keys.forEachIndexed { slot, value ->
                if (invalidColumns.contains(slot)) invalid.add(slot)
                else if (value.isEmptySlot()) nulls.add(slot)
            }
            SortedEntry(rec, nulls.toList(), invalid.toList())
        }
        return SortResult(entries, invalidColumns)
    }

    /** 列内同时出现文本族与数值族即判混用：两套全序不可互比，整列作废退回下一键。 */
    private fun columnMixed(records: List<SortRecord>, column: Int): Boolean {
        var text = false
        var numeric = false
        for (rec in records) {
            val value = rec.keys.getOrNull(column) ?: continue
            when (value.family) {
                SortValue.Family.TEXT -> text = true
                SortValue.Family.NUMERIC -> numeric = true
                SortValue.Family.ABSENT -> Unit
            }
            if (text && numeric) return true
        }
        return false
    }

    private fun comparator(
        recordCount: Int,
        invalidColumns: List<Int>,
    ): Comparator<SortRecord> = Comparator { a, b ->
        val width = maxWidth(a, b)
        for (column in 0 until width) {
            if (invalidColumns.contains(column)) continue
            val va = a.keys.getOrNull(column) ?: SortValue.Absent
            val vb = b.keys.getOrNull(column) ?: SortValue.Absent
            val cmp = compareSlot(va, vb)
            if (cmp != 0) return@Comparator cmp
        }
        // 稳定兜底：业务键全部相等或失效时按 id 定次序。
        a.id.compareTo(b.id)
    }

    private fun maxWidth(a: SortRecord, b: SortRecord): Int =
        if (a.keys.size >= b.keys.size) a.keys.size else b.keys.size

    /**
     * 单键位比较。
     * 空键置末：两个空键相等；一有空键，空键排后。同族才按族内序比，异族在列级已被
     * 判 invalid 跳过，这里仍保守回落 0，避免跨族强比。
     */
    private fun compareSlot(a: SortValue, b: SortValue): Int {
        val aEmpty = a.isEmptySlot()
        val bEmpty = b.isEmptySlot()
        if (aEmpty && bEmpty) return 0
        if (aEmpty) return 1
        if (bEmpty) return -1
        if (a.family != b.family) return 0
        return when (a) {
            is SortValue.Text -> a.raw.compareTo((b as SortValue.Text).raw)
            is SortValue.Num -> a.raw.compareTo((b as SortValue.Num).raw)
            SortValue.Absent -> 0
        }
    }
}

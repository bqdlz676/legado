package io.legado.app.core.text.layout.pagecheck

/** 重复 / 缺号 / 空页标记种类。 */
enum class DupKind {
    /** 同一 lineIndex 在本页出现两次及以上。 */
    DUPLICATE_LINE,

    /** lineIndex 不连续：0 起应有连续序号，回贴缺号清单。 */
    GAP_LINE,

    /** 全线无内容（行数 0）：空页要给标记，不许当正常页流过。 */
    EMPTY_PAGE,
}

/**
 * 重复缺失体检命中一条。
 *
 * @property pageIndex 页码（章内从 0 起）。
 * @property kind 命中种类。
 * @property lineIndex 重复序号；缺号 / 空页记 null。
 * @property missing 缺号清单；其余种类为空。
 */
data class DupMark(
    val pageIndex: Int,
    val kind: DupKind,
    val lineIndex: Int?,
    val missing: List<Int>,
)

/**
 * 重复与缺失体检器：查单页行序号的重复、断档与空页。
 *
 * 缺号口径：行序号是页内 0 起连续号；取有序去重后的最大序号，区间 [0, max] 内未出现的
 * 整数即缺号。重复序号逐号回贴，同一序号重复多次只记一条（次数交上层数清单长度）。
 */
object Dup {

    /** @param lineIndices 本页各行序号；空表记空页。 */
    fun check(pageIndex: Int, lineIndices: List<Int>): List<DupMark> {
        if (lineIndices.isEmpty()) {
            return listOf(DupMark(pageIndex, DupKind.EMPTY_PAGE, null, emptyList()))
        }
        val marks = ArrayList<DupMark>()
        val seen = HashSet<Int>()
        val duplicates = HashSet<Int>()
        for (idx in lineIndices) {
            if (!seen.add(idx)) duplicates.add(idx)
        }
        for (idx in duplicates.sorted()) {
            marks.add(DupMark(pageIndex, DupKind.DUPLICATE_LINE, idx, emptyList()))
        }
        val distinct = lineIndices.toSortedSet()
        val missing = ArrayList<Int>()
        for (n in 0..distinct.last()) {
            if (n !in distinct) missing.add(n)
        }
        if (missing.isNotEmpty()) {
            marks.add(DupMark(pageIndex, DupKind.GAP_LINE, null, missing))
        }
        return marks
    }
}

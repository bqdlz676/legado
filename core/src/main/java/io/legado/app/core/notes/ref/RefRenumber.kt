package io.legado.app.core.notes.ref

/**
 * 重映射后的一条引用：章序已按新分章表改写，区间原样保留。
 *
 * @property version 引用格式版本，随引用原样携带。
 * @property oldChapter 旧章序，留痕供对账。
 * @property chapterIndex 新章序。
 * @property charStart 起始下标（含），章内偏移不随章改写。
 * @property charEnd 结束下标（不含）。
 */
data class RenumberedRef(
    val version: Int,
    val oldChapter: Int,
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
)

/**
 * 批量重映射结果：改写件与落章被删件分账；入参逐条对账，禁错位。
 *
 * @property mapped 重映射成功件；顺序与入参中可映射件一致。
 * @property dropped 旧章在新分章表中无对应章的引用；原样留存，待上层清理。
 */
data class RenumberResult(
    val mapped: List<RenumberedRef>,
    val dropped: List<NoteRef>,
) {

    /** 已对账条目总数：改写 + 落删，应与入参条数一致。 */
    val accounted: Int get() = mapped.size + dropped.size
}

/**
 * 重新分章后批量重映射。
 *
 * 〔禁错位口径〕[chapterMap] 为旧章序 → 新章序；值 -1 表示旧章在新书中被删。
 * 逐条按入参次序处理，每条引用只进 mapped 或 dropped 一次；未登记的旧章按被删处理。
 * 区间下标不随章改写：章内重排由上层另行回解析，本层不猜偏移量。
 */
object RefRenumber {

    fun renumber(refs: List<NoteRef>, chapterMap: Map<Int, Int>): RenumberResult {
        val mapped = mutableListOf<RenumberedRef>()
        val dropped = mutableListOf<NoteRef>()
        refs.forEach { ref ->
            val newChapter = chapterMap[ref.chapterIndex]
            if (newChapter == null || newChapter < 0) {
                dropped.add(ref)
            } else {
                mapped.add(
                    RenumberedRef(
                        version = ref.version,
                        oldChapter = ref.chapterIndex,
                        chapterIndex = newChapter,
                        charStart = ref.charStart,
                        charEnd = ref.charEnd,
                    )
                )
            }
        }
        return RenumberResult(mapped.toList(), dropped.toList())
    }
}

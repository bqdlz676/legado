package io.legado.app.core.notes.ref

/** 回解析状态：原位命中 / 章缺失回落 / 下标越界钳回 / 章缺又越界的双回落。 */
enum class ResolveStatus {
    OK,
    CHAPTER_MISSING,
    OUT_OF_RANGE,
    FALLBACK,
}

/**
 * 回解析结果：解析到的最近位置 + 状态 + 留痕条目。
 *
 * @property status 命中或回落状态，见 [ResolveStatus]。
 * @property chapterIndex 实际落定章序；章缺失时回落到最近存在的章。
 * @property charStart 落定起点（含）。
 * @property charEnd 落定终点（不含）。
 * @property trace 留痕：每一步回落 / 钳制的原因条目，供上层审计，不静默丢定位。
 */
data class ResolvedRef(
    val status: ResolveStatus,
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
    val trace: List<String>,
) {

    /** 是否发生过任何回落或钳制；原位命中为 false。 */
    val fellBack: Boolean get() = status != ResolveStatus.OK
}

/**
 * 引用回解析：章节不存在或下标越界时回落最近位置并留痕。
 *
 * 〔回落口径〕章序越界：≥ 章数落到末章，<0 落到首章；下标越界：端点钳进 `[0, 章长]`。
 * 两类回落各自记一条 trace；章缺再叠加越界记 [ResolveStatus.FALLBACK]。
 */
object RefResolve {

    fun resolve(ref: NoteRef, chapterLengths: List<Int>): ResolvedRef {
        val trace = mutableListOf<String>()
        val total = chapterLengths.size

        if (total == 0) {
            trace.add("章节列表为空，引用章 ${ref.chapterIndex} 无可落章")
            return ResolvedRef(
                status = ResolveStatus.CHAPTER_MISSING,
                chapterIndex = ref.chapterIndex,
                charStart = ref.charStart,
                charEnd = ref.charEnd,
                trace = trace.toList(),
            )
        }

        var chapterFell = false
        var chapter = ref.chapterIndex
        if (chapter < 0 || chapter >= total) {
            chapterFell = true
            val target = if (chapter >= total) total - 1 else 0
            trace.add("章 ${ref.chapterIndex} 不存在（共 $total 章），回落至章 $target")
            chapter = target
        }

        val length = chapterLengths[chapter]
        var clamped = false
        var start = ref.charStart
        var end = ref.charEnd
        if (start < 0) {
            trace.add("起点 $start 越界，钳回 0")
            start = 0
            clamped = true
        }
        if (end > length) {
            trace.add("终点 $end 越界（章长 $length），钳回 $length")
            end = length
            clamped = true
        }
        if (start > end) {
            trace.add("钳后起点反超终点，端点对齐章尾 $length")
            start = end
            clamped = true
        }

        val status = when {
            chapterFell && clamped -> ResolveStatus.FALLBACK
            chapterFell -> ResolveStatus.CHAPTER_MISSING
            clamped -> ResolveStatus.OUT_OF_RANGE
            else -> ResolveStatus.OK
        }
        return ResolvedRef(
            status = status,
            chapterIndex = chapter,
            charStart = start,
            charEnd = end,
            trace = trace.toList(),
        )
    }
}

package io.legado.app.core.text.layout.footnote

/**
 * 注文折行度量：纯注入。本层不做文本换行，一条注折成几行由上层按版心宽排好后回交，
 * 与断行、竖排、图文绕排等兄弟层互不引用。
 */
interface NoteMetrics {

    /** 给定注锚在当前版心宽下折成的行数；负数按 0 兜，保证容量口径不被坏输入顶翻。 */
    fun rowCountOf(ref: NoteRef): Int

    companion object {

        /** 按 noteId 取行数的默认实现；缺条目回退 [fallback] 行，不丢注。 */
        fun of(rows: Map<String, Int>, fallback: Int = 1): NoteMetrics = object : NoteMetrics {
            override fun rowCountOf(ref: NoteRef): Int =
                (rows[ref.noteId] ?: fallback).coerceAtLeast(0)
        }
    }
}

/**
 * 落在本页脚的一条注：含折行数与是否超页高标记。
 *
 * @property ref 注锚原文（只读引用，不复制注文）。
 * @property rows 该注在本页脚占用的注文行数。
 * @property oversize 单条即超整页高；为 true 时独占本页脚，不与其他注并排。
 */
data class PlacedNote(
    val ref: NoteRef,
    val rows: Int,
    val oversize: Boolean,
)

/**
 * 单页脚注排布结果。
 *
 * @property placed 本页脚落位的注（按注号序）；oversize 注独占本页脚。
 * @property spill 放不下顺延到下一页的尾部注（保持注号序，注文原样不切）。
 * @property oversize 单条即超整页高的注集合，是 [placed] 的子集，供分页层做跨页续排。
 * @property separatorUsed 本页脚是否绘制分隔线；无注不留线。
 * @property occupiedRows 注文占用总行数（不含分隔线占位）。
 */
data class FootPlan(
    val placed: List<PlacedNote>,
    val spill: List<NoteRef>,
    val oversize: List<NoteRef>,
    val separatorUsed: Boolean,
    val occupiedRows: Int,
) {

    companion object {
        /** 空页脚：全空、不留分隔线，避免 0 被误读成「第 0 页有注」。 */
        val Empty: FootPlan = FootPlan(emptyList(), emptyList(), emptyList(), false, 0)
    }
}

/**
 * 页脚注排布器：纯几何裁决，只决定哪些注落本页脚、哪些顺延；不绘制、不重编号、不换行。
 *
 * 〔落点口径〕注按正文注号序进脚；容量内的整注落位，容量外的尾部整注顺延；
 * 分隔线有注才占高；单条超整页高的注标 oversize 独占本页脚。
 */
object FootnotePlanner {

    /**
     * 为本页脚挑注。
     *
     * 为什么注文不许截断：注是正文回查凭据，半条注与错注在读者眼里不可区分；
     * 折行续排归分页层，本层不在行尾硬切注文，宁可整注顺延下一页。
     *
     * @param refs 本页候选注锚；允许乱序，内部按 [NoteRef.anchorOrdinal] 升序后排，不改入参。
     * @param footArea 页脚可用区。
     * @param noteMetrics 各注折行度量。
     */
    fun plan(refs: List<NoteRef>, footArea: FootArea, noteMetrics: NoteMetrics): FootPlan {
        if (refs.isEmpty()) return FootPlan.Empty

        val ordered = refs.sortedBy { it.anchorOrdinal }
        val capacity = footArea.capacityOf()
        val placed = mutableListOf<PlacedNote>()
        val spill = mutableListOf<NoteRef>()
        val oversize = mutableListOf<NoteRef>()
        var usedRows = 0

        for (index in ordered.indices) {
            val ref = ordered[index]
            val rows = noteMetrics.rowCountOf(ref)
            val height = footArea.noteHeightOf(rows)

            // 单条即超整页高：独占本页脚并标 oversize，后续注全部顺延；
            // 注文跨页续排由分页层接手，本层不切分注文。
            if (rows > 0 && height > footArea.maxHeight) {
                placed += PlacedNote(ref, rows, oversize = true)
                oversize += ref
                spill += ordered.subList(index + 1, ordered.size)
                break
            }

            if (usedRows + rows <= capacity) {
                placed += PlacedNote(ref, rows, oversize = false)
                usedRows += rows
            } else {
                // 尾部整段顺延：本条放不下起，后续全部进 spill，保持注号序。
                spill += ordered.subList(index, ordered.size)
                break
            }
        }

        val occupiedRows = placed.sumOf { it.rows }
        return FootPlan(
            placed = placed,
            spill = spill,
            oversize = oversize,
            separatorUsed = placed.isNotEmpty(),
            occupiedRows = occupiedRows,
        )
    }
}

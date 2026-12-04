package io.legado.app.core.text.layout.tree

/**
 * 压缩后的单个格位：对应一条扁平条目；折叠节占 0 格、并入父格渲染。
 *
 * @property entry 扁平条目。
 * @property level 钳制后级别。
 * @property cells 占格数：卷 2，章 1，可见节 1；折叠节 0。
 * @property folded 节被折进父格；卷与章不参与折叠。
 * @property pixelSpan 本格位实际像素高 = 占格数 × 每格像素。
 */
data class PlanCell(
    val entry: FlatEntry,
    val level: Int,
    val cells: Int,
    val folded: Boolean,
    val pixelSpan: Int,
)

/**
 * 压缩方案快照：每格像素、是否过密、折过多少节、总占格与已用高度。
 *
 * @property cellPx 每格像素；不足 1 像素时强制 1。
 * @property dense 按原始格位算每格不足 1 像素，进入过密态。
 * @property totalCells 折叠后实际参与排版的格位总数。
 * @property usedHeight 全部格位像素高之和；超出可用高时归上层滚动处置。
 * @property foldedCount 被折进父格的节条目数。
 */
data class CompressResult(
    val cells: List<PlanCell>,
    val cellPx: Int,
    val dense: Boolean,
    val totalCells: Int,
    val usedHeight: Int,
    val foldedCount: Int,
)

/**
 * 章节树压缩：给定可用高度与扁平条目，算每格像素、分层占格与节级折叠。
 *
 * 为什么先定格位再定像素：层级疏密靠格数表达（卷双格成刻线、章单格、节随章），
 * 每格像素只是把格数摊进可用高；先摊像素会反过来把层级压平成一条等距线。
 */
object CompressPlan {

    /** 卷级：占双格，在全书缩到最小时仍是两道刻线之间的界。 */
    const val LEVEL_VOLUME = 1

    /** 章级：占单格。 */
    const val LEVEL_CHAPTER = 2

    /** 节级：单格；空间不足时折进父格，不单独占位。 */
    const val LEVEL_SECTION = 3

    /** 卷级占格数。 */
    const val CELLS_VOLUME = 2

    /** 章级占格数。 */
    const val CELLS_CHAPTER = 1

    /** 节级占格数。 */
    const val CELLS_SECTION = 1

    /** 排一条扁平表；空表返回空方案，高度与格数全零，不抛空指针。 */
    fun plan(entries: List<FlatEntry>, availableHeight: Int): CompressResult {
        if (entries.isEmpty()) {
            return CompressResult(emptyList(), cellPx = 1, dense = false, totalCells = 0, usedHeight = 0, foldedCount = 0)
        }

        val nominalCells = entries.sumOf { nominalCells(it) }
        // 空间不足：连每格 1 像素都摊不下；节级先折叠，把格位让给卷与章。
        val insufficient = availableHeight <= 0 || nominalCells > availableHeight

        val folded = entries.map { it.path.last() == LEVEL_SECTION && insufficient }
        val liveCells = entries.indices.sumOf { i -> if (folded[i]) 0 else nominalCells(entries[i]) }
        // 全部折空时除数退 1，避免零除；过密态像素仍强制 1。
        val cellPx = (availableHeight / liveCells.coerceAtLeast(1)).coerceAtLeast(1)

        val cells = entries.mapIndexed { i, entry ->
            val cells = if (folded[i]) 0 else nominalCells(entry)
            PlanCell(
                entry = entry,
                level = entry.path.last(),
                cells = cells,
                folded = folded[i],
                pixelSpan = cells * cellPx,
            )
        }
        val usedHeight = cells.sumOf { it.pixelSpan }
        return CompressResult(
            cells = cells,
            cellPx = cellPx,
            dense = insufficient,
            totalCells = liveCells,
            usedHeight = usedHeight,
            foldedCount = folded.count { it },
        )
    }

    private fun nominalCells(entry: FlatEntry): Int = when (entry.path.last()) {
        LEVEL_VOLUME -> CELLS_VOLUME
        LEVEL_CHAPTER -> CELLS_CHAPTER
        else -> CELLS_SECTION
    }
}

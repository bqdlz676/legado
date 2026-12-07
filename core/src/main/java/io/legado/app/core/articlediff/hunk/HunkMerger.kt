package io.legado.app.core.articlediff.hunk

/**
 * 差异区间归并纯 JVM 内核件：条目分类 → 移动识别 → 相邻同类区间并。
 *
 * 为什么归 core：对齐条目到差异区间的归并是纯规则计算；本件不读网络 / 存储、
 * 不起线程、不读系统钟（时间只从入参 [nowMs] 来），不产出最终合并稿（归 merge 子包）。
 *
 * 〔口径〕
 * - 移动识别：左侧独有段与右侧独有段逐字相等即判为同一Bullet挪动，双侧改标 MOVED，
 *   不再计删除 + 新增；一条独有段只参与一次配对，先出现者先配。
 * - 相邻同类区并：连续同类别条目合并为一个区间，区间序号取首末条目序号跨度。
 */
object HunkMerger {

    /**
     * 参与归并的最大锚点条数：512。
     * 为什么 512：分类、移动配对、相邻合并均为线性扫描，成本随条数线性上涨；
     * 超上限取前 512 条兜底并标 [HunkResult.capped]，避免超长正文把归并队列撑爆。
     */
    const val MAX_ANCHORS: Int = 512

    /**
     * 归并输入锚点：一条对齐条目两侧各是什么。
     *
     * @property leftText 左侧段落原文；左侧无此段为 `null`。
     * @property rightText 右侧段落原文；右侧无此段为 `null`。
     * @property matched 是否两侧逐字相等。
     * @property leftIndex 左侧原序号；左侧无此段为 -1。
     * @property rightIndex 右侧原序号；右侧无此段为 -1。
     */
    data class HunkAnchor(
        val leftText: String?,
        val rightText: String?,
        val matched: Boolean,
        val leftIndex: Int = -1,
        val rightIndex: Int = -1,
    )

    /** 内部归并条目：类别 + 两侧文本与序号。 */
    private data class Entry(
        val kind: HunkKind,
        val leftText: String?,
        val rightText: String?,
        val leftIndex: Int,
        val rightIndex: Int,
    )

    /**
     * 归并主入口。纯函数：不改入参；同入参两次调用区间逐字段一致。
     *
     * @property anchors 对齐条目清单；空清单合法，产出空区间。
     * @param nowMs 调用方传入的时间戳毫秒；本件只留存，不自行取钟。
     */
    fun analyze(anchors: List<HunkAnchor>, nowMs: Long): HunkResult {
        val capped = anchors.size > MAX_ANCHORS
        val window = if (capped) anchors.take(MAX_ANCHORS) else anchors

        val entries = window.map { anchor -> classify(anchor) }.toMutableList()
        val movedCount = detectMoves(entries)
        val (hunks, collapsed) = coalesce(entries)

        return HunkResult(
            hunks = hunks,
            movedCount = movedCount,
            collapsedCount = collapsed,
            capped = capped,
            nowMs = nowMs,
        )
    }

    /** 条目分类：相等记 MATCH；仅一侧有记 DELETE / INSERT；双侧都有但不同记 REPLACE。 */
    private fun classify(anchor: HunkAnchor): Entry = when {
        anchor.matched -> Entry(
            HunkKind.MATCH, anchor.leftText, anchor.rightText, anchor.leftIndex, anchor.rightIndex,
        )
        anchor.leftText != null && anchor.rightText == null -> Entry(
            HunkKind.DELETE, anchor.leftText, null, anchor.leftIndex, anchor.rightIndex,
        )
        anchor.leftText == null && anchor.rightText != null -> Entry(
            HunkKind.INSERT, null, anchor.rightText, anchor.leftIndex, anchor.rightIndex,
        )
        else -> Entry(
            HunkKind.REPLACE, anchor.leftText, anchor.rightText, anchor.leftIndex, anchor.rightIndex,
        )
    }

    /**
     * 移动识别：删除条目与新增条目逐字相等即互配为 MOVED。
     * 为什么先收集再回改：类别判定与移动识别分两步，避免配对过程中类别来回翻；
     * 返回 MOVED 条目条数（成对计两条）。
     */
    private fun detectMoves(entries: MutableList<Entry>): Int {
        val deleteIdx = entries.indices.filter { entries[it].kind == HunkKind.DELETE }
        val insertIdx = entries.indices.filter { entries[it].kind == HunkKind.INSERT }
        val usedInsert = mutableSetOf<Int>()
        var moved = 0

        for (di in deleteIdx) {
            val text = entries[di].leftText ?: continue
            val ri = insertIdx.firstOrNull { it !in usedInsert && entries[it].rightText == text }
            if (ri != null) {
                val left = entries[di]
                val right = entries[ri]
                entries[di] = left.copy(kind = HunkKind.MOVED, rightText = text)
                entries[ri] = right.copy(kind = HunkKind.MOVED, leftText = text)
                usedInsert.add(ri)
                moved += 2
            }
        }
        return moved
    }

    /**
     * 相邻同类区并：同类别连续条目并入同一区间；区间序号取首末条目序号跨度，
     * 无内容一侧起止保持 -1。返回合并后区间与被并入条数。
     */
    private fun coalesce(entries: List<Entry>): Pair<List<Hunk>, Int> {
        val hunks = mutableListOf<Hunk>()
        var collapsed = 0

        for (entry in entries) {
            val last = hunks.lastOrNull()
            if (last != null && last.kind == entry.kind) {
                collapsed++
                val merged = last.copy(
                    leftEnd = if (entry.leftIndex >= 0) entry.leftIndex + 1 else last.leftEnd,
                    rightEnd = if (entry.rightIndex >= 0) entry.rightIndex + 1 else last.rightEnd,
                    leftTexts = last.leftTexts + listOfNotNull(entry.leftText),
                    rightTexts = last.rightTexts + listOfNotNull(entry.rightText),
                )
                hunks[hunks.lastIndex] = merged
            } else {
                hunks.add(
                    Hunk(
                        kind = entry.kind,
                        leftStart = if (entry.leftIndex >= 0) entry.leftIndex else -1,
                        leftEnd = if (entry.leftIndex >= 0) entry.leftIndex + 1 else -1,
                        rightStart = if (entry.rightIndex >= 0) entry.rightIndex else -1,
                        rightEnd = if (entry.rightIndex >= 0) entry.rightIndex + 1 else -1,
                        leftTexts = listOfNotNull(entry.leftText),
                        rightTexts = listOfNotNull(entry.rightText),
                    ),
                )
            }
        }
        return hunks to collapsed
    }
}

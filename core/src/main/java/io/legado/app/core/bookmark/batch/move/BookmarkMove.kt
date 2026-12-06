package io.legado.app.core.bookmark.batch.move

/**
 * 批量搬章门面：书签随章节号位移，越界钳到最近有效章，同章同类书签合并保首条，冲突留痕。
 *
 * 为什么归 core：本件只出位移明细与合并回执，不读时钟、不读网络、不真改库表；
 * 真正落库搬章归接线层。纯度闸：不 import android / androidx / java.io / java.time /
 * coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 选择集合为空：落 [MoveResult.EmptySelection]，不崩、不出位移回执。
 * - 未知 id 剔除留痕，不计位移数；重复选中只认首次；空白 id 用 `sel#N` 定位。
 * - 位移后章号越界钳到 [0, chapterCount-1]，钳位条目单独计 clampedCount。
 * - 目标章已有同类书签（同书同章）：保首条，后到者合并进冲突清单留痕，不计位移数。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟，同输入两次结论逐位一致。
 */
object BookmarkMove {

    /** 跳过清单稳定排序：原因权重 → id；不随选择序裸排。 */
    private val SKIP_ORDER: Comparator<MoveSkipped> = compareBy(
        { it.reason.rank },
        { it.id },
    )

    /**
     * 搬章主入口：快照 + 选中 id 集合 + 章节位移量 + 章节总数 + 入参时间戳。
     *
     * 分支顺序：空选择闸 → 准入归类 → 逐条位移 → 冲突合并 → 汇总回执；纯函数。
     */
    fun move(
        bookmarks: List<MoveBookmark>,
        selectedIds: List<String>,
        shift: Int,
        chapterCount: Int,
        nowMs: Long,
    ): MoveResult {
        // 空集是合法输入：直接落封闭空态，避免下游遍历空集合拿 NPE。
        if (selectedIds.isEmpty()) {
            return MoveResult.EmptySelection(
                reason = "选择为空：待搬章书签共 0 条，不进入逐项归类。",
            )
        }

        val index = linkedMapOf<String, MoveBookmark>()
        // 快照重复 id 防御：后到不覆盖先到，索引口径不随输入序漂移。
        bookmarks.forEach { b -> if (b.id.isNotBlank() && b.id !in index) index[b.id] = b }

        val skipped = mutableListOf<MoveSkipped>()
        val valid = mutableListOf<MoveBookmark>()
        val seen = mutableSetOf<String>()

        selectedIds.forEachIndexed { slot, rawId ->
            val id = rawId.trim()
            val locator = id.ifBlank { "sel#${slot + 1}" }
            when {
                id.isBlank() -> skipped += MoveSkipped(
                    id = locator,
                    reason = MoveSkipReason.BLANK_ID,
                    detail = "选择 id 为空串，身份不存在，未计入搬章。",
                )
                id in seen -> skipped += MoveSkipped(
                    id = id,
                    reason = MoveSkipReason.DUPLICATE_SELECTION,
                    detail = "重复选中：首次条目已归类，本条跳过，计数不翻倍。",
                )
                else -> {
                    seen += id
                    val hit = index[id]
                    if (hit == null) {
                        skipped += MoveSkipped(
                            id = id,
                            reason = MoveSkipReason.NOT_FOUND,
                            detail = "快照查无此 id：越界或已被外部删除，剔除并留痕。",
                        )
                    } else {
                        valid += hit
                    }
                }
            }
        }

        // 逐条位移：钳位规则全在 Shifter，门面不写算术分支。
        val candidates = valid.map { hit ->
            MoveMerger.Candidate(bookmark = hit, shifted = MoveShifter.shift(hit, shift, chapterCount))
        }
        val planned = MoveMerger.merge(bookmarks, selectedIds.toSet(), candidates)

        return MoveResult.Done(
            MoveSummary(
                movedCount = planned.relocated.size,
                clampedCount = planned.relocated.count { it.clamped },
                mergedCount = planned.mergedCount,
                relocated = planned.relocated,
                conflicts = planned.conflicts,
                skipped = skipped.sortedWith(SKIP_ORDER),
                nowMs = nowMs,
            ),
        )
    }
}

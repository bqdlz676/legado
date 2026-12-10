package io.legado.app.ui.reader

/**
 * 阅读进度恢复夹取与越界回退判定纯函数内核（纯 JVM，无平台 / 时钟 / 数据库依赖）。
 *
 * 为什么存在：[ReaderRestoreState]（同包）钉结论类型；本件把三类数值裁决收成无状态纯函数：
 * 无记录缺省开篇、已存记录受理与夹取留痕、拓扑变小后的旧进度丢弃。同一输入两次裁决
 * 逐字段一致：不读时钟、不用随机数、不持有可变累积态、入参不改写。
 *
 * 〔口径冻结〕
 * - 章节索引 0 起始；章内进度为闭区间 [0f, 1f]：0f = 本章首字，1f = 本章末位。
 * - 章节索引为负夹到首章；索引高于上界夹到末章；进度低于 0f 夹到 0f，高于 1f 夹到 1f；
 *   每条夹取都在 [ReaderRestoreVerdict.Restored.clamps] 留痕，禁静默夹取。
 * - 进度为 NaN / ±Inf 不可夹取，显式丢弃；章节总数为 0 无章可落，显式丢弃。
 * - 书结构变小（旧章节数 > 新章节数）致旧索引失效时，旧进度整体丢弃，不在新拓扑上猜落点。
 *
 * 〔与拓扑变更入口的分工〕主路径 [planSaved] 只看「已存索引 + 已存进度 + 当前章节总数」
 * 三元组，无法区分「坏记录溢出」与「真缩章」，故上越界按夹到末章的确定序收口；是否属于
 * 结构变小，由接线层在拿到新旧章节数后走 [planAfterTopologyChange] 显式裁决。
 */
object ReaderRestorePlanner {

    /** 章内进度合法闭区间下限：0f = 本章首字。 */
    const val PROGRESS_MIN: Float = 0f

    /** 章内进度合法闭区间上限：1f = 本章末位。 */
    const val PROGRESS_MAX: Float = 1f

    /** 首章索引：缺省开篇与下界夹取目标。 */
    const val FIRST_CHAPTER: Int = 0

    /** 无记录场景丢弃态的章节索引哨兵：不参与定位，仅回源留痕。 */
    private const val UNKNOWN_INDEX: Int = -1

    /** 无记录场景丢弃态的进度哨兵：不参与定位，仅回源留痕。 */
    private const val UNKNOWN_PROGRESS: Float = 0f

    /**
     * 无已存记录时的恢复裁决：章节总数 > 0 缺省回到首章首字；总数为 0 丢弃，不开篇。
     */
    fun planMissingRecord(chapterCount: Int): ReaderRestoreVerdict {
        if (chapterCount <= 0) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.CHAPTER_COUNT_ZERO,
                rawChapterIndex = UNKNOWN_INDEX,
                rawProgress = UNKNOWN_PROGRESS,
                reason = "章节总数为 $chapterCount，无章节拓扑可开篇",
            )
        }
        return ReaderRestoreVerdict.OpenedFresh(
            chapterIndex = FIRST_CHAPTER,
            chapterProgress = PROGRESS_MIN,
            note = "无已存记录：缺省恢复到首章首字",
        )
    }

    /**
     * 已存记录受理裁决：记录对象入口，委托三元组入口。
     */
    fun planSaved(record: ReaderRestoreRecord, chapterCount: Int): ReaderRestoreVerdict =
        planSaved(record.chapterIndex, record.chapterProgress, chapterCount)

    /**
     * 已存记录受理裁决（纯三元组：已存章节索引 + 已存章内进度 + 当前章节总数）。
     *
     * 校验顺序：拓扑闸 → 进度有限性闸 → 章节下界夹取 → 章节上界夹取 → 进度区间夹取；
     * 任一拒绝闸命中即落 [ReaderRestoreVerdict.Discarded]，不继续向下折算。
     */
    fun planSaved(
        chapterIndex: Int,
        chapterProgress: Float,
        chapterCount: Int,
    ): ReaderRestoreVerdict {
        if (chapterCount <= 0) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.CHAPTER_COUNT_ZERO,
                rawChapterIndex = chapterIndex,
                rawProgress = chapterProgress,
                reason = "章节总数为 $chapterCount，无章节拓扑可定位",
            )
        }
        if (!chapterProgress.isFinite()) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.PROGRESS_NOT_FINITE,
                rawChapterIndex = chapterIndex,
                rawProgress = chapterProgress,
                reason = "章内进度 $chapterProgress 非有限值（NaN / ±Inf），无可夹取方向",
            )
        }

        val clamps = mutableListOf<RestoreClampReport>()
        var index = chapterIndex
        if (index < FIRST_CHAPTER) {
            clamps.add(
                RestoreClampReport.Chapter(
                    rawIndex = index,
                    clampedIndex = FIRST_CHAPTER,
                    reason = RestoreClampReason.CHAPTER_BELOW,
                    note = "章节索引为负（$index），夹到首章",
                ),
            )
            index = FIRST_CHAPTER
        }
        val lastChapter = chapterCount - 1
        if (index > lastChapter) {
            clamps.add(
                RestoreClampReport.Chapter(
                    rawIndex = index,
                    clampedIndex = lastChapter,
                    reason = RestoreClampReason.CHAPTER_ABOVE,
                    note = "章节索引 $index 越出章节数 $chapterCount，夹到末章",
                ),
            )
            index = lastChapter
        }

        var progress = chapterProgress
        if (progress < PROGRESS_MIN) {
            clamps.add(
                RestoreClampReport.Progress(
                    rawProgress = progress,
                    clampedProgress = PROGRESS_MIN,
                    reason = RestoreClampReason.PROGRESS_BELOW,
                    note = "章内进度 $progress 低于 0，夹到本章首字",
                ),
            )
            progress = PROGRESS_MIN
        } else if (progress > PROGRESS_MAX) {
            clamps.add(
                RestoreClampReport.Progress(
                    rawProgress = progress,
                    clampedProgress = PROGRESS_MAX,
                    reason = RestoreClampReason.PROGRESS_ABOVE,
                    note = "章内进度 $progress 高于 1，夹到本章末位",
                ),
            )
            progress = PROGRESS_MAX
        }

        val note = when {
            clamps.isEmpty() -> "已存进度在章节与章内区间内，精确恢复"
            else -> "已存进度经确定性夹取后恢复，夹取明细见 clamps"
        }
        return ReaderRestoreVerdict.Restored(
            chapterIndex = index,
            chapterProgress = progress,
            clamps = clamps.toList(),
            note = note,
        )
    }

    /**
     * 拓扑变更后的旧进度裁决：旧章节数与新章节数都在场时，先判结构是否变小致旧索引失效。
     *
     * 口径：新章节总数为 0 丢弃；旧章节数 ≤ 0 无法核对旧拓扑，丢弃；旧索引 ≥ 新章节数
     * （缩章失效）旧进度整体丢弃，不在新拓扑上猜落点；其余情况转交 [planSaved] 按区间
     * 夹取序收口。
     */
    fun planAfterTopologyChange(
        oldChapterIndex: Int,
        oldChapterProgress: Float,
        oldChapterCount: Int,
        newChapterCount: Int,
    ): ReaderRestoreVerdict {
        if (newChapterCount <= 0) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.CHAPTER_COUNT_ZERO,
                rawChapterIndex = oldChapterIndex,
                rawProgress = oldChapterProgress,
                reason = "新章节总数为 $newChapterCount，无章节拓扑可定位",
            )
        }
        if (oldChapterCount <= 0) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.STRUCTURE_SHRUNK,
                rawChapterIndex = oldChapterIndex,
                rawProgress = oldChapterProgress,
                reason = "旧拓扑章节数为 $oldChapterCount，无法核对旧进度是否仍有效",
            )
        }
        if (oldChapterIndex >= newChapterCount) {
            return ReaderRestoreVerdict.Discarded(
                boundary = RestoreBoundary.STRUCTURE_SHRUNK,
                rawChapterIndex = oldChapterIndex,
                rawProgress = oldChapterProgress,
                reason = "章节数由 $oldChapterCount 变为 $newChapterCount，旧索引 $oldChapterIndex 失效，旧进度丢弃",
            )
        }
        return planSaved(oldChapterIndex, oldChapterProgress, newChapterCount)
    }
}

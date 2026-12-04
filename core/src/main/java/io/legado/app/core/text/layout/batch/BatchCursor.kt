package io.legado.app.core.text.layout.batch

/**
 * 断点游标：记录下一批要排的批序号与已排成功章数，供后台被杀（关屏 / 系统清理）后续排。
 *
 * 〔回退口径〕[rewindTo] 回到已完成之前的批时标 [rewound]——允许回退，只记账不拦截；
 * 回退段批次将重排，其已记完成章数保守回滚到目标批之前，避免重排后重复计数。
 * 本件不持久化；落盘 / 读档归上层接线。
 */
class BatchCursor(private val plan: BatchPlan) {

    /** 下一批待排的批序号；等于批总数即排完。 */
    var nextBatchIndex: Int = 0
        private set

    /** 已排成功的章数；失败批不计，回退段随重排回滚。 */
    var doneChapters: Int = 0
        private set

    /** 是否发生过回退到已完成批之前的动作；只记账，不改推进口径。 */
    var rewound: Boolean = false
        private set

    /**
     * 一批跑完记账：成功批把覆盖章数计入完成章数，失败批不计；游标推进到下一批。
     * 推进越界钳到批总数，空书恒停在 0。
     */
    fun advance(batch: Batch, result: BatchResult) {
        if (result.ok) {
            doneChapters += batch.chapterCount
        }
        nextBatchIndex = (nextBatchIndex + 1).coerceIn(0, plan.batches.size)
    }

    /** 是否排完全部批；空书即完成。 */
    fun isDone(): Boolean = nextBatchIndex >= plan.batches.size

    /**
     * 回退到第 [batchIndex] 批：目标越界钳到合法端点；目标落在已完成批之前标 [rewound]，
     * 并把 `[target, nextBatchIndex)` 段的章数从完成账上保守扣回（扣不穿 0）。
     */
    fun rewindTo(batchIndex: Int) {
        val target = batchIndex.coerceIn(0, plan.batches.size)
        if (target < nextBatchIndex) {
            rewound = true
        }
        for (i in target until nextBatchIndex) {
            doneChapters -= plan.batches[i].chapterCount
        }
        doneChapters = doneChapters.coerceAtLeast(0)
        nextBatchIndex = target
    }
}

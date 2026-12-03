package io.legado.app.core.text.layout.batch

/**
 * 一批章的半开区间：`[startChapter, endChapter)`，章序号从 0 起；章首归本批，章末下一批不含。
 *
 * @property batchIndex 批序号，从 0 起，与 [BatchPlan.batches] 下标对齐。
 * @property startChapter 本批首章序号（含）。
 * @property endChapter 本批末章的下一章序号（不含）。
 */
data class Batch(
    val batchIndex: Int,
    val startChapter: Int,
    val endChapter: Int,
) {
    /** 本批覆盖章数；空批为 0。 */
    val chapterCount: Int get() = (endChapter - startChapter).coerceAtLeast(0)
}

/**
 * 全书批切分：按总章数与批大小把章序号切成半开批次表，供后台按批续排。
 *
 * 〔收口口径〕批大小非正按 1 收口；总章数非正给空批列表。本件只做切分算术，
 * 不读文本、不做 IO，纯 JVM 可测。
 *
 * @property totalChapters 总章数；空书 0。
 * @property batchSize 实际批大小（收口后）。
 * @property batches 批次表；空书为空。
 */
class BatchPlan private constructor(
    val totalChapters: Int,
    val batchSize: Int,
    val batches: List<Batch>,
) {
    companion object {
        /** 由总章数与批大小切批；脏入参（负章数 / 非正批大小）在本件内兜住，不外抛。 */
        fun of(totalChapters: Int, rawBatchSize: Int): BatchPlan {
            val chapters = totalChapters.coerceAtLeast(0)
            val size = rawBatchSize.coerceAtLeast(1)
            if (chapters == 0) {
                return BatchPlan(totalChapters = 0, batchSize = size, batches = emptyList())
            }
            val list = buildList {
                var index = 0
                var start = 0
                while (start < chapters) {
                    val end = (start + size).coerceAtMost(chapters)
                    add(Batch(batchIndex = index, startChapter = start, endChapter = end))
                    index++
                    start = end
                }
            }
            return BatchPlan(chapters, size, list)
        }
    }
}

package io.legado.app.core.a2.recall2

/**
 * 召回候选项：一次命中的待过滤条目。
 *
 * @param id 候选唯一标识；已读去重按它比对
 * @param source 候选来源标识；黑名单按它比对
 * @param read 候选自身已读标记；与已读 ID 集合并列，任一命中即去重
 * @param title 展示用标题，过滤留痕时回指出处
 */
data class RecallItem(
    val id: String,
    val source: String,
    val read: Boolean,
    val title: String,
)

/**
 * 过滤结果快照。
 *
 * @param kept 通过黑名单与已读去重后的候选序列，保持入参顺序
 * @param removedBlacklist 被来源黑名单剔除的条数
 * @param removedRead 被已读去重剔除的条数
 * @param allFiltered 入参非空但全部被过滤时置 true。为什么单独留标：空入参是「没
 *  召回」，全过滤是「召回了但一条没留下」，两者下游处置不同，不能都返回空列表了事；
 *  剔除条数同时留在结果里，供回源复核过滤口径。
 */
data class FilterResult(
    val kept: List<RecallItem>,
    val removedBlacklist: Int,
    val removedRead: Int,
    val allFiltered: Boolean,
)

/**
 * 召回结果过滤器：来源黑名单优先，其次已读去重。
 *
 * 判定次序：先查黑名单（来源不可信直接剔除），再查已读（读过的不重复进结果）。
 * 次序固定是为了剔除条数可对账：同一条候选只计入先命中的那一类，不双算。
 */
object RecallFilter {

    /**
     * 过滤一组候选。
     *
     * @param items 候选项序列；空序列不算 allFiltered，只是没有召回
     * @param blacklist 来源黑名单集合
     * @param readIds 已读候选 ID 集合
     */
    fun filter(
        items: List<RecallItem>,
        blacklist: Set<String>,
        readIds: Set<String>,
    ): FilterResult {
        var removedBlacklist = 0
        var removedRead = 0
        val kept = mutableListOf<RecallItem>()
        for (item in items) {
            when {
                item.source in blacklist -> {
                    removedBlacklist += 1
                }

                item.read || item.id in readIds -> {
                    removedRead += 1
                }

                else -> kept.add(item)
            }
        }
        val allFiltered = items.isNotEmpty() && kept.isEmpty()
        return FilterResult(
            kept = kept,
            removedBlacklist = removedBlacklist,
            removedRead = removedRead,
            allFiltered = allFiltered,
        )
    }
}

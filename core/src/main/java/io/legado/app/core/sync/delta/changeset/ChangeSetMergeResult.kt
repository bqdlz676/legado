package io.legado.app.core.sync.delta.changeset

/**
 * 变更集归并结果（sealed 两态；携带最终态列表、计数统计与过程留痕）。
 *
 * 为什么 sealed 而不是开放类：归并结论要被上层逐态消费（落库、打同步日志、提示冲突），
 * 分支可穷举、可断言；空白态由 [NoData] 显式表达，禁 `null` 兜底。
 */
sealed class ChangeSetMergeResult {

    /** 正常归并：[final] 为按 entityId 字典序排列的最终态列表；[stats] 为全过程计数；[notes] 为留痕项。 */
    data class Merged(
        val final: List<EntityChange>,
        val stats: ChangeStats,
        val notes: List<ChangeNote>,
        val reason: String,
    ) : ChangeSetMergeResult()

    /** 空数据：两侧均无有效变更；与「单边采纳」区分，上层可分别展示空态引导。 */
    data class NoData(val reason: String) : ChangeSetMergeResult()
}

/**
 * 归并计数统计（不可变纯数据）。
 *
 * @param localInputCount 本地入并前原始条数（含被拒绝条数）。
 * @param remoteInputCount 远端入并前原始条数（含被拒绝条数）。
 * @param rejectedCount 因标识空白 / 时间戳非法被拒绝的条数。
 * @param collapsedCount 同侧同实体多条折叠为最终态所消化的多余条数。
 * @param deleteWinCount 跨侧归并中删除胜出的实体数。
 * @param upsertWinCount 跨侧归并中修改胜出的实体数。
 * @param finalEntityCount 最终态实体总数。
 */
data class ChangeStats(
    val localInputCount: Int,
    val remoteInputCount: Int,
    val rejectedCount: Int,
    val collapsedCount: Int,
    val deleteWinCount: Int,
    val upsertWinCount: Int,
    val finalEntityCount: Int,
)

/**
 * 归并过程留痕项；用枚举而不是自由文本，便于上层逐态消费与单测穷举断言。
 */
enum class ChangeNote {
    /** 仅一侧有该实体变更，单边采纳。 */
    SingleSideAdopted,

    /** 任一侧为删除，删除优先于修改，最终态为删除。 */
    DeleteWinsOverUpsert,

    /** 双侧版本号相同，按来源优先（本地胜）兜底裁决。 */
    SameVersionTiebreak,
}

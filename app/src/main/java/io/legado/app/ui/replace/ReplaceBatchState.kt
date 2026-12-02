package io.legado.app.ui.replace

/**
 * 批量替换执行计划与回滚点状态机：分块模型、回滚点模型、sealed 状态与事件、集中阈值定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：一次跨章批量替换不能整版一口气落库——中途某章失败时，需要把已完成块的替换数
 * 回退到上一个回滚点并汇报进度。若用一个可变进度数加可空错误串兜底，边界会藏进可空字段；本件
 * 把每个出口钉成 sealed 分支，块数、完成块数、累计替换数与回滚点下标随状态携带，消费方按态穷尽
 * 分支，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；切块、回滚点推进 / 回退与迁移规则见 [ReplaceBatchPlanner]。
 * 预览「只算不写」归 WB06（[ReplacePreviewState] / [ReplacePreviewReducer]），规则冲突裁决归 WB35
 * （[ReplaceRuleConflictState] / [ReplaceRuleArbiter]），本件只管执行编排：把一次批量替换拆成按章
 * 分块的计划，逐块推进回滚点，失败回退到上一回滚点。
 */

/**
 * 待入计划的一个批量替换条目：某一章在某一序号上的待替换处数，纯数据镜像，不绑定实体或平台类型。
 *
 * @property chapterIndex 章下标（章节在本次批量作用域内的有序下标，从 0 起）
 * @property ordinal 同章内序号；同章拆出多块时序号依次递增，重复（章下标 + 序号）入块显式拒绝
 * @property replacements 该条目待替换处数；负值在规划期显式拒绝，不按 0 兜底
 */
data class BatchEntry(
    val chapterIndex: Int,
    val ordinal: Int,
    val replacements: Int,
)

/**
 * 执行计划中的一个分块：同一章下的一块替换负载，切块后序号在同章内连续不重复。
 *
 * @property chapterIndex 所属章下标，回挂归属
 * @property ordinal 同章内块序号；同章多块时从 0 起依次递增，供确定序排列与回滚定位
 * @property replacements 本块替换处数；单块不超过 [ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS]
 */
data class ReplaceChunk(
    val chapterIndex: Int,
    val ordinal: Int,
    val replacements: Int,
)

/**
 * 一个已确认落库的回滚点：记录推进到第几块时累计替换数是多少，失败时据此把已完成数回退。
 *
 * @property chunkIndex 回滚点对应的已完成块下标（含本块）；起点无可回退块时由状态携带 -1
 * @property appliedCount 截至本块成功后的累计替换数；回滚后已完成数恢复到该值
 */
data class RollbackPoint(
    val chunkIndex: Int,
    val appliedCount: Int,
)

/**
 * 批量计划被显式拒绝的原因码；与 sealed 拒绝分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class BatchRejectReason {

    /** 空块集：没有任何待替换条目，不发起执行计划。 */
    EMPTY_BLOCK_SET,

    /** 块内替换数为负：处数非法，不按 0 或正值兜底。 */
    NEGATIVE_REPLACEMENT_COUNT,

    /** 同章同序号重复入块：同一（章下标，序号）出现两次，不静默合并或去重。 */
    DUPLICATE_CHAPTER_ORDINAL,

    /** 块数超上限：拆分后总块数超过 [ReplaceBatchLimits.MAX_CHUNK_COUNT]，不静默丢弃后段块。 */
    TOO_MANY_CHUNKS,
}

/**
 * 批量执行链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceBatchLimits {

    /**
     * 单块最大替换处数（含本值）；超过后按上限再拆分，同章依次续序号。
     *
     * 兜底说明：规格切片未给批量替换单块处数上限，此处兜底取 50；单块为有界执行负载，处数过高
     * 会把单块留痕与失败回退面撑大，拆分后逐块落回滚点。取值与内核留痕上限同档：
     * `core/src/main/java/io/legado/app/core/rule/CleanRuleMatcher.kt:31` 的 `TRACE_LIMIT = 50`。
     */
    const val MAX_CHUNK_REPLACEMENTS: Int = 50

    /**
     * 执行计划最大块数（含本值）；拆分后总块数超限即显式拒绝，不静默截断后段块。
     *
     * 兜底说明：规格切片未给批量替换块数上限，此处兜底取 50；执行队列为有界列表，超量块数会把
     * 进度汇报与回滚链拉长。取值与同域裁决规则数上限同档：
     * `app/src/main/java/io/legado/app/ui/replace/ReplaceRuleConflictState.kt:93`
     * 的 `MAX_RULE_COUNT = 50`。
     */
    const val MAX_CHUNK_COUNT: Int = 50
}

/**
 * 批量执行链路状态（sealed 六态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplaceBatchState {

    /**
     * 空闲：初始态，未发起规划，无在途执行块。
     */
    data object Idle : ReplaceBatchState

    /**
     * 已规划：条目通过校验并完成按章切块，等待逐块执行；块清单与总处数随态携带。
     *
     * @property chunks 排定后的分块清单，按（章下标，同章序号）确定序排列
     * @property totalReplacements 计划总替换处数，恒等于各块处数之和
     */
    data class Planned(
        val chunks: List<ReplaceChunk>,
        val totalReplacements: Int,
    ) : ReplaceBatchState {
        /** 已规划态的块数，供执行进度回挂。 */
        val chunkCount: Int get() = chunks.size
    }

    /**
     * 执行中：已有若干块成功落库，回滚点链随已完成块推进；失败时按上一回滚点回退。
     *
     * @property completedChunks 已完成块数；按计划序推进，等于下一块的下标
     * @property appliedCount 已完成块累计替换数；失败回退时恢复到上一回滚点的值
     * @property points 已确认落库的回滚点链，尾点即最近一个可回退位置
     * @property chunks 完整计划分块清单，供后续块定位与累计数核算
     */
    data class Running(
        val completedChunks: Int,
        val appliedCount: Int,
        val points: List<RollbackPoint>,
        val chunks: List<ReplaceChunk>,
    ) : ReplaceBatchState

    /**
     * 已完成：全部块成功落库，累计替换数与计划总数对账一致。
     *
     * @property chunkCount 计划总块数
     * @property appliedCount 全部块累计替换数，与计划总处数一致
     */
    data class Completed(
        val chunkCount: Int,
        val appliedCount: Int,
    ) : ReplaceBatchState

    /**
     * 已回滚：某块失败，已完成数回退到上一回滚点；首块失败无可回退时回到起点（点下标 -1）。
     *
     * @property pointIndex 回退到的回滚点对应块下标；-1 表示回到起点、无已完成块可恢复
     * @property restoredCount 回退后恢复的累计替换数；起点态恒为 0
     * @property failedChunkIndex 触发回滚的失败块下标，供上层定位与重试
     * @property chunks 完整计划分块清单，回滚后重试时据此续跑
     */
    data class RolledBack(
        val pointIndex: Int,
        val restoredCount: Int,
        val failedChunkIndex: Int,
        val chunks: List<ReplaceChunk>,
    ) : ReplaceBatchState

    /**
     * 显式拒绝：空块集 / 负处数 / 重复入块 / 块数超限，带原因码与说明交上层提示，不静默转空态。
     *
     * @property reason 拒绝原因码，与 [BatchRejectReason] 一一对应
     * @property detail 拒绝说明，记录触发条目的章下标与序号，供定位
     */
    data class Rejected(
        val reason: BatchRejectReason,
        val detail: String,
    ) : ReplaceBatchState
}

/**
 * 批量执行链路事件（sealed 四类）；规划器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceBatchEvent {

    /**
     * 发起规划：提交待入计划的条目清单，规划器当场校验、切块并给出已规划或拒绝终端态。
     *
     * @property entries 待规划条目；只读入参，规划器绝不回写
     */
    data class PlanRequested(
        val entries: List<BatchEntry>,
    ) : ReplaceBatchEvent

    /**
     * 某块成功落库：推进累计替换数并追加回滚点；全部块完成则进入已完成态。
     *
     * @property chunkIndex 成功块在计划序中的下标
     */
    data class ChunkSucceeded(
        val chunkIndex: Int,
    ) : ReplaceBatchEvent

    /**
     * 某块执行失败：回退到上一回滚点；首块失败无可回退时回到起点，不静默跳过失败块。
     *
     * @property chunkIndex 失败块在计划序中的下标
     */
    data class ChunkFailed(
        val chunkIndex: Int,
    ) : ReplaceBatchEvent

    /** 重置：清空在途计划与回滚点链，回到空闲态。 */
    data object Reset : ReplaceBatchEvent
}

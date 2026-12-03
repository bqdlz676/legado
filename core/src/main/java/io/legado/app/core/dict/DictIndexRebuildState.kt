package io.legado.app.core.dict

/**
 * 词库索引重建批次状态机的模型与封闭集（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：整库索引重建不能一次性提交，上层需要按固定批量把「本轮发生变更的条目」
 * 切成若干批次逐批提交；任一批失败即整体回滚并回报已提交批次数，重复提交同一批须被挡回，
 * 输入不合法（空清单 / 批量非正 / 超条目上限 / 超批次上限 / 键空 / 键重复）整批拒绝并逐条
 * 带原因。本件只承载「条目模型 / 批次模型 / 进度模型 / sealed 结论 / 事件留痕 / 阈值集中」，
 * 分批与状态迁移规则在 [DictIndexRebuilder]。
 *
 * 〔口径〕
 * 1. 仅变更条目参与重建：[DictIndexRebuildEntry.changed] 为 `true` 的条目才进入批次，
 *    未变更条目只计入输入总数，不占批次下标；
 * 2. 批次按固定批量切分，末批可不满、不强制补齐；批次与条目顺序均沿用输入序，不按键重排，
 *    不依赖 hash 序；
 * 3. 逐批提交：成功批次记入已提交，失败批次触发整体回滚；回滚态回报失败批次下标与回滚前
 *    已成功提交的批次数；
 * 4. 拒绝分支一律带原因码与定位（序号 / 键 / 所需批次数），禁 `null` 兜底、禁静默降级。
 *
 * 〔分工边界〕
 * - 本件只承载模型与留痕；分片文件切分在 [DictSharder]（按字节贪心起片、单条目溢出单独成片），
 *   查词缓存淘汰在 [DictCachePolicy]（LRU 命中提位与逐出）；本件是「重建执行」的批次推进与
 *   回滚口径，不做字节分片、不做缓存决策、不解析字典二进制、不接查词链路与 ui 展示层。
 * - 与 [DictSharder] 分片口径的区别：分片以「单批字节上限」贪心累计、允许单条目溢出单独成片；
 *   本件批次以「固定条目数」切分、不看字节量，且绑定成功 / 失败回执与整体回滚，二者不可互替。
 *
 * 〔封闭集锚点（W21 兜底）〕
 * 词库格式规格 `docs/数据-词库格式与索引-20261202.md:19` 只登记全库条数 279,003 与二进制布局，
 * 规格切片（`docs/落文-规格切片/`）未登记「单次重建条目上限 / 批次数上限 / 单批条目数」；
 * 故三个阈值均为兜底定义，取值理由见 [DictIndexRebuildLimits]。改口径只改本对象对应常量，
 * 重建器与调用方不散落魔法数。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 重建批次阈值集中处：单批条目数 / 批次数上限 / 单次条目数上限只在此处出现一次，
 * 改口径只改本对象，不在重建器与调用方散落魔法数（W21）。
 */
object DictIndexRebuildLimits {

    /**
     * 单批默认条目数：每批提交这么多条变更条目后闭合一批；末批可不满，不强制补齐。
     *
     * 兜底理由：规格无条目（见本文件 KDoc 锚点）。取 256：单批体量够小，回滚面被限制在
     * 至多一批；又不至于批次数过多拉长提交往返；量级参照既有内核批量件
     * （`core/.../render/InkBurstParticleSystem.kt` 粒子批 256）取齐。规格补批量口径后
     * 以规格为准并回填本锚行。
     */
    const val DEFAULT_BATCH_SIZE: Int = 256

    /**
     * 一次重建计划允许产出的批次数上限；实际所需批次数超出即整批拒绝，并回报所需批次数，
     * 由上游抬高上限或缩减喂入条目，不在内核静默合并尾部批次。
     *
     * 兜底理由：规格无条目。取 64 批：按默认批量 256 折算可覆盖约 1.6 万条变更条目一批重建；
     * 超出视为喂入口径不当，交上游核对。
     */
    const val MAX_BATCH_COUNT: Int = 64

    /**
     * 单次喂入重建计划器的条目数上限；超出即整批拒绝，避免误把整库一次性灌入单次重建。
     *
     * 兜底理由：规格无条目。全库 zh_ci 实测 279,003 条（`docs/数据-词库格式与索引
     * -20261202.md:19`）为全量总量；本件承接的是待重建的一批条目，取 100,000 条一批，
     * 与 [DictShardLimits.MAX_ENTRY_COUNT] 同档，挡住整库直灌同时不约束正常分批喂入。
     */
    const val MAX_ENTRY_COUNT: Int = 100_000
}

/**
 * 待重建条目模型：输入清单中的一个词条条目，标注本轮是否发生变更。
 *
 * @param seq 条目序号，从 1 起，按输入次序编号；定位非法条目时回源用
 * @param key 词条键；空白键与重复键在计划入口即被拒绝
 * @param changed 本轮是否发生变更；仅 `true` 者进入重建批次，`false` 者只计入输入总数
 */
data class DictIndexRebuildEntry(
    val seq: Int,
    val key: String,
    val changed: Boolean,
)

/**
 * 重建批次模型：按固定批量切出的一组变更条目及其在变更条目清单中的下标区间。
 *
 * @param index 批次序号，从 1 起，按切分次第编号；输出升序稳定排列
 * @param startIndex 区间起始下标（0 起，含端点），相对变更条目清单
 * @param endIndex 区间结束下标（0 起，含端点），相对变更条目清单；末批可小于满批
 * @param entryCount 本批条目数，与下标区间长度一致
 */
data class DictIndexRebuildBatch(
    val index: Int,
    val startIndex: Int,
    val endIndex: Int,
    val entryCount: Int,
)

/**
 * 重建进度快照：已完成批次数、成功批次数、失败批次下标清单、是否已回滚。
 *
 * @param completedBatches 已结算（成功或失败）的批次数
 * @param succeededBatches 成功提交的批次数；回滚口径下即「已提交批次数」
 * @param failedBatchIndices 已失败的批次下标清单（从 1 起）；按发生次序记录
 * @param rolledBack 是否已触发整体回滚；回滚后不再受理新批次回执
 */
data class DictIndexRebuildProgress(
    val completedBatches: Int,
    val succeededBatches: Int,
    val failedBatchIndices: List<Int>,
    val rolledBack: Boolean,
)

/**
 * 重建过程事件留痕：提交计划 / 批次提交成功 / 批次失败 / 整体回滚逐条记录；
 * 成功态与回滚态带事件清单，字段为空列表表示该类未发生。
 */
sealed interface DictIndexRebuildEvent {

    /** 条目批次已进入计划器；记录输入条目数、变更条目数、采用批量与计划批次数。 */
    data class Submitted(
        val entryCount: Int,
        val changedCount: Int,
        val batchSize: Int,
        val plannedBatches: Int,
    ) : DictIndexRebuildEvent

    /** 一个批次成功提交落定；记批次序号与条目数，供回源核对提交边界。 */
    data class BatchCommitted(
        val batchIndex: Int,
        val entryCount: Int,
    ) : DictIndexRebuildEvent

    /** 一个批次提交失败；记批次序号与条目数；紧随其后触发整体回滚。 */
    data class BatchFailed(
        val batchIndex: Int,
        val entryCount: Int,
    ) : DictIndexRebuildEvent

    /** 整体回滚落定；记触发失败的批次下标（显式回滚为 `null`）与回滚前已提交批次数。 */
    data class RolledBack(
        val failedBatchIndex: Int?,
        val committedBatchCount: Int,
    ) : DictIndexRebuildEvent
}

/**
 * 拒绝逐条记录：定位到出问题的序号 / 键，供上游核对脏数据；不猜意图、不降级成默认批次。
 */
data class DictIndexRebuildOffense(

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    val kind: Kind,

    /** 出问题的条目序号（从 1 起）；类别与条目无关时为 `null`。 */
    val index: Int?,

    /** 出问题的条目键；类别与条目无关时为 `null`。 */
    val key: String?,

    /** 具体原因一句话，可直接回源核对。 */
    val reason: String,

    /** 批次超上限时给出实际所需批次数（即接受本批所需的最小上限）；其余类别为 `null`。 */
    val requiredBatches: Int?,
) {

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    enum class Kind {

        /** 条目清单为空：无条目可计划重建。 */
        EMPTY_ENTRIES,

        /** 单批条目数非正（0 或负数）：无合法切批口径。 */
        BATCH_SIZE_NON_POSITIVE,

        /** 单次喂入条目数超 [DictIndexRebuildLimits.MAX_ENTRY_COUNT] 上限。 */
        ENTRY_COUNT_EXCEEDED,

        /** 实际所需批次数超 [DictIndexRebuildLimits.MAX_BATCH_COUNT] 上限；回报所需批次数。 */
        BATCH_COUNT_EXCEEDED,

        /** 条目键为空白串；脏数据，不猜默认键名。 */
        BLANK_KEY,

        /** 条目键重复；同一键不允许在一次重建中出现两次。 */
        DUPLICATE_KEY,

        /** 同一批次被重复提交；已结算批次不再受理第二次回执。 */
        DUPLICATE_BATCH_SUBMISSION,

        /** 回执批次下标越界（小于 1 或大于计划批次数）。 */
        BATCH_INDEX_OUT_OF_RANGE,

        /** 在终态（已完成 / 已回滚 / 已拒绝）上再提交批次回执或请求回滚。 */
        TERMINAL_STATE_TRANSITION,
    }
}

/**
 * 重建结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 四态互斥：
 * - [InProgress]：计划完成，批次尚未全部结算；带批次清单、进度快照与留痕；
 * - [Completed]：全部批次成功提交；携带总批次数与成功批次数；
 * - [RolledBack]：任一批失败（或上层显式）触发整体回滚；携带失败批次下标与已提交批次数；
 * - [Rejected]：条目为空 / 批量非正 / 条目数超上限 / 批次数超上限 / 键空 / 键重复 /
 *   非法迁移，整批拒绝或迁移被挡回，逐条带原因。
 */
sealed interface DictIndexRebuildState {

    /**
     * 进行中态：批次已切定，等待逐批回执；输出批次按切分次第升序稳定排列，不依赖 hash 序。
     *
     * @param batches 批次清单；顺序即输入顺序，序号从 1 起
     * @param progress 当前进度快照
     * @param totalEntries 输入条目总数（含未变更条目）
     * @param changedCount 参与重建的变更条目数，与各批次 [DictIndexRebuildBatch.entryCount] 之和一致
     * @param settledBatchIndices 已结算（成功或失败）的批次下标清单；重复提交据此挡回
     * @param events 全过程留痕事件清单
     */
    data class InProgress(
        val batches: List<DictIndexRebuildBatch>,
        val progress: DictIndexRebuildProgress,
        val totalEntries: Int,
        val changedCount: Int,
        val settledBatchIndices: List<Int>,
        val events: List<DictIndexRebuildEvent>,
    ) : DictIndexRebuildState

    /**
     * 已完成态：全部批次成功提交，无失败批次。
     *
     * @param totalBatchCount 计划批次数，与成功批次数一致
     * @param successCount 成功提交批次数
     * @param totalEntries 输入条目总数（含未变更条目）
     * @param changedCount 参与重建的变更条目数
     * @param events 全过程留痕事件清单
     */
    data class Completed(
        val totalBatchCount: Int,
        val successCount: Int,
        val totalEntries: Int,
        val changedCount: Int,
        val events: List<DictIndexRebuildEvent>,
    ) : DictIndexRebuildState

    /**
     * 已回滚态：整体回滚落定；回滚后不再受理新批次回执。
     *
     * @param failedBatchIndex 触发回滚的失败批次下标（从 1 起）；上层显式回滚为 `null`
     * @param committedBatchCount 回滚前已成功提交的批次数
     * @param totalBatchCount 计划批次数
     * @param events 全过程留痕事件清单（含失败与回滚留痕）
     */
    data class RolledBack(
        val failedBatchIndex: Int?,
        val committedBatchCount: Int,
        val totalBatchCount: Int,
        val events: List<DictIndexRebuildEvent>,
    ) : DictIndexRebuildState

    /**
     * 拒绝态：输入不合法或迁移非法，不做重建推进；逐条记下非法记录，交上游修正数据源、
     * 抬高上限或复位状态。
     *
     * @param reason 整批拒绝原因概述
     * @param offenses 逐条非法记录清单（类别 / 序号 / 键 / 原因 / 所需批次数）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<DictIndexRebuildOffense>,
    ) : DictIndexRebuildState
}

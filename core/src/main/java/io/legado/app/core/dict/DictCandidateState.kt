package io.legado.app.core.dict

/**
 * 词典候选聚合的阈值集中处：候选条数 / 词名长度两个上限只在此处出现一次，
 * 改口径只改本对象，不在合并器与调用方散落魔法数（W21）。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */
object DictCandidateLimits {

    /**
     * 合并后存活候选条数上限；超出按首现次序截断并落 [DictCandidateState.Capped]，
     * 被截候选逐条进事件留痕，不静默丢弃。
     *
     * 锚点：规格切片未给候选聚合条数上限；取值来自本写码单任务书「超上限（200）截断标
     * capped」。兜底理由：200 为单批聚合量级，足以容纳多词典回包，同时挡住极端词典
     * 一次性灌入数千条候选撑爆候选列表；参照 `core/search/SearchRecallRanker.kt:27`
     * 同类兜底口径（检索串 200 字上限）。展示层条数上限由 ui/dict 侧另定，不在本件。
     */
    const val MAX_CANDIDATES: Int = 200

    /**
     * 词条名归一后允许的最大字符数；超出整批落 [DictCandidateState.Rejected]，
     * 不静默截断、不猜意图。
     *
     * 锚点：规格切片未给词名长度上限；取值对齐查词链 ui 侧
     * `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77`
     * `DictLookupLimits.MAX_QUERY_LENGTH = 60`。core 侧不反向依赖 ui 包，故常量在
     * 本件独立定义；接线期若 ui 侧改上限，本件需同步。
     */
    const val MAX_NAME_LENGTH: Int = 60
}

/**
 * 单条词典候选输入：一个来源词典对一个词条给出的一次命中。
 *
 * 〔分工〕本件只承载聚合前的原始候选；查词链路（归一 → 取候选 → 命中 / 无结果 / 拒绝）
 * 在 ui/dict 侧 `DictLookupReducer`，义项排序裁剪在 `DictSenseRanker`，历史栈在
 * ui/dict 侧 `LookupHistoryStack`；本件不引用上述任一符号。
 *
 * @param name 词条名原始写法；空名 / 超长名整批拒绝，归一规则见 [DictCandidateMerger]
 * @param sourceId 来源词典标识（字典件 id / 版本键）；同名合并与留痕回源都认它，不许为空串
 * @param priority 来源优先级，数字小者优先；同名跨来源合并时保留优先级最高者，同优先级保首现
 * @param senseCount 本候选释义条数；应与 [senses] 长度一致，供上层不展开释义即可计数
 * @param senses 释义文本清单；跨词典同文本释义在合并时按「完全相同」去重，保留首现
 */
data class DictCandidate(
    val name: String,
    val sourceId: String,
    val priority: Int,
    val senseCount: Int,
    val senses: List<String>,
)

/**
 * 合并后的存活候选：同名被压来源、去重后释义均可回源，不静默丢数据。
 *
 * @param name 保留候选的词名（胜者原始写法裁首尾空白）
 * @param normalizedKey 归一后的分组键；同名 / 全半角 / 大小写折叠后落到同一键
 * @param sourceId 胜者来源词典标识
 * @param priority 胜者优先级（数字小者优先）
 * @param senseCount 去重后释义条数，与 [senses] 长度一致
 * @param senses 跨词典同文本释义去重后的释义清单，次序为首现次序
 * @param suppressedSources 同名合并中被压掉的来源标识清单，供上层展开查看被压候选
 */
data class MergedCandidate(
    val name: String,
    val normalizedKey: String,
    val sourceId: String,
    val priority: Int,
    val senseCount: Int,
    val senses: List<String>,
    val suppressedSources: List<String>,
)

/**
 * 聚合过程事件留痕：同名被压 / 释义去重 / 上限截断 / 拒绝逐条记录，
 * 成功态与截断态都带事件清单；字段为空列表表示该类未发生。
 */
sealed interface DictCandidateEvent {

    /** 输入批次已进入合并器；记录原始候选条数。 */
    data class Submitted(val inputCount: Int) : DictCandidateEvent

    /** 同名合并中一条候选被压：记下分组键、胜者来源与被压来源，可回源比对。 */
    data class SameNameSuppressed(
        val key: String,
        val keptSource: String,
        val suppressedSource: String,
    ) : DictCandidateEvent

    /** 跨词典同释义去重：释义文本与更早来源完全相同，被压掉；记下归属分组键与来源。 */
    data class SenseSuppressed(
        val key: String,
        val sourceId: String,
        val senseText: String,
    ) : DictCandidateEvent

    /** 超候选上限被截断：记下被截分组键与来源，供上层按需展开。 */
    data class CandidateTruncated(
        val key: String,
        val sourceId: String,
    ) : DictCandidateEvent

    /** 整批拒绝：记下原因与出问题的原始词名（可能为 `null` / 空白）。 */
    data class Rejected(val reason: String, val offendingName: String?) : DictCandidateEvent
}

/**
 * 候选聚合结论（sealed 五态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 五态互斥：
 * - [Empty]：输入候选集为空；
 * - [Merged]：合并成功，含存活候选数与被压候选条数；
 * - [AllDuplicates]：整批全部为重复词名（每个归一键均出现 ≥2 次，无单现键），携带重复键；
 * - [Capped]：合并后存活候选超 [DictCandidateLimits.MAX_CANDIDATES]，按首现次序截断；
 * - [Rejected]：存在非法候选（空名 / 超长名 / 负释义条数），整批拒绝，逐条带原因。
 */
sealed interface DictCandidateState {

    /**
     * 空态：输入候选集为空。带原因，不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
    ) : DictCandidateState

    /**
     * 已合并态：至少存在一个单现 / 新词条键。
     *
     * @param candidates 合并去重后的存活候选，次序为分组键首现次序（稳定，不依赖 hash 序）
     * @param candidateCount 存活候选条数，与 [candidates] 长度一致
     * @param suppressedCount 同名合并中被压掉的候选条数（不含释义级去重，释义去重见事件）
     * @param events 全过程留痕事件清单
     */
    data class Merged(
        val candidates: List<MergedCandidate>,
        val candidateCount: Int,
        val suppressedCount: Int,
        val events: List<DictCandidateEvent>,
    ) : DictCandidateState

    /**
     * 全部重复态：非空输入，但每个归一词名键都出现 ≥2 次，整批是重复投递。
     *
     * @param duplicateKeys 重复键清单（归一后写法），按首现次序
     * @param candidates 合并去重后的存活候选，回查重复词仍可取胜者释义
     * @param suppressedCount 同名合并中被压掉的候选条数
     * @param events 全过程留痕事件清单
     */
    data class AllDuplicates(
        val duplicateKeys: List<String>,
        val candidates: List<MergedCandidate>,
        val suppressedCount: Int,
        val events: List<DictCandidateEvent>,
    ) : DictCandidateState

    /**
     * 超上限截断态：合并后存活候选超过 [DictCandidateLimits.MAX_CANDIDATES]，
     * 按首现次序保留前 N 条，其余进事件留痕。
     *
     * @param candidates 截断后保留的候选
     * @param totalCount 截断前存活候选总数
     * @param cappedCount 被截断条数
     * @param events 全过程留痕事件清单（含逐条 [DictCandidateEvent.CandidateTruncated]）
     */
    data class Capped(
        val candidates: List<MergedCandidate>,
        val totalCount: Int,
        val cappedCount: Int,
        val events: List<DictCandidateEvent>,
    ) : DictCandidateState

    /**
     * 拒绝态：存在非法候选，整批不做合并；逐条记下标，交上游修正数据源，不猜意图、不降级。
     *
     * @param reason 整批拒绝原因概述
     * @param offenses 逐条非法记录（来源标识 / 原始词名 / 具体原因）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<RejectionOffense>,
    ) : DictCandidateState
}

/** 拒绝逐条记录：定位到出问题的候选来源与原始词名，供上游核对脏数据。 */
data class RejectionOffense(
    val sourceId: String,
    val rawName: String?,
    val reason: String,
)

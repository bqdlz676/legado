package io.legado.app.ui.dict

/**
 * 词典候选去重与排序判定的输入快照、命中层级、拒绝原因码与 sealed 结论定义
 * （纯 Kotlin，不碰平台 / 视图类型，不联网、不读词典源）。
 *
 * 为什么存在：查词候选在上游聚合之后、展示待选列表之前，需要在纯函数层把
 * 「同词条去重留最高权重 → 按命中层级与权重排序 → 超上限截断留痕」钉成可穷尽的
 * 结论分支。空查询、纯空白查询、空白词条、负权重、非正上限这些边界若用布尔加
 * 可空字段承载，会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态
 * 穷尽分支，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义输入、结论、层级与原因码；去重排序规则见 [DictRankPlanner]。
 * 查询归一（全半角 / 繁简 / 首尾空白）由上游 `DictQueryNormalizer` 负责，本件入参
 * query 视为已归一，不再二次折叠。
 */

/**
 * 待排序候选快照：一条词典匹配项的纯数据字段。
 *
 * @property headword 命中文面；与查询词同口径，不挂富文本 / 视图对象 / 词典源引用
 * @property weight 候选权重；同族内权重高者靠前，取值约定非负，负值落拒绝态
 */
data class DictRankCandidate(
    val headword: String,
    val weight: Int,
)

/**
 * 命中层级：候选词面相对查询词的匹配档位；排序时层级优先于权重。
 */
enum class DictRankMatchTier {
    /** 完全命中：词面与查询词逐字相等。 */
    EXACT,

    /** 前缀命中：词面以查询词开头，但不完全相等。 */
    PREFIX,

    /** 其余：既不完全相等也不以查询词开头。 */
    OTHER,
}

/**
 * 拒绝原因码：与 [DictRankState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜状态。
 */
enum class DictRankReasonCode {
    /** 空查询：查询串长度为 0，显式拒绝，不产出候选计划。 */
    EMPTY_QUERY,

    /** 纯空白查询：查询串去掉首尾空白后为空（全空格 / 制表符等），显式拒绝。 */
    BLANK_QUERY,

    /** 空白词条：候选词面为空白，属非法候选，整条计划拒绝。 */
    BLANK_HEADWORD,

    /** 负权重：候选权重为负，权重域约定非负，整条计划拒绝。 */
    NEGATIVE_WEIGHT,

    /** 上限非正：候选展示条数上限不大于 0，无法产出计划，显式拒绝。 */
    LIMIT_NON_POSITIVE,
}

/**
 * 排序后候选条目：去重、定级、排序后的单条结果。
 *
 * @property headword 命中文面
 * @property weight 保留下来的最高权重
 * @property tier 命中层级，供展示层分组 / 标注
 */
data class DictRankedCandidate(
    val headword: String,
    val weight: Int,
    val tier: DictRankMatchTier,
)

/**
 * 候选排序结论（sealed 二态：已排定 / 拒绝；调用方按分支穷尽，禁 `null` 兜底）。
 */
sealed interface DictRankState {

    /**
     * 已排定：输入合法，产出去重排序后的候选计划。
     *
     * @property query 归一后的查询词，原样回带供留痕
     * @property candidates 排序后的展示段；超上限时为截断后的前段
     * @property totalCount 去重后候选原始总数；与 [candidates] 长度不一致时 [capped] 为 `true`
     * @property capped `true` 表示去重后总数超展示上限，截断已显式标记，不静默丢候选
     * @property droppedCount 因截断未进入展示段的条数；未截断恒为 0
     */
    data class Planned(
        val query: String,
        val candidates: List<DictRankedCandidate>,
        val totalCount: Int,
        val capped: Boolean,
        val droppedCount: Int,
    ) : DictRankState

    /**
     * 拒绝：输入非法或候选越界；不显式产出计划、不静默降级，原因码与触发词面原样回带。
     *
     * @property query 触发拒绝的查询串（原样回带，供留痕与复算）
     * @property reasonCode 拒绝类别
     * @property reason 可展示的拒绝说明，带上触发数值与口径
     * @property offending 触发拒绝的候选词面；查询 / 上限类拒绝为空串
     */
    data class Rejected(
        val query: String,
        val reasonCode: DictRankReasonCode,
        val reason: String,
        val offending: String,
    ) : DictRankState
}

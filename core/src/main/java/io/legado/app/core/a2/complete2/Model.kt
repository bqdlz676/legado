package io.legado.app.core.a2.complete2

/**
 * 输入补全候选排序内核 · 数据模型（辅助件）。
 *
 * 纯函数纯数据：不持线程、不做 IO、不读文件；三态与车道全部用枚举，不散字符串。
 * 本包与 complete2 之外的任何 a2 包互不 import，拼音转写由上层预算后随 [CompleteEntry] 带入。
 */

/** 匹配车道：全拼前缀 / 首字母前缀 / 标题子串 / 子序列兜底 / 未命中。 */
enum class MatchKind2 {
    /** 全拼前缀命中（候选 pinyin 以查询串起首）。 */
    FULL_PINYIN,

    /** 首字母前缀命中（候选 initials 以查询串起首）。 */
    INITIALS,

    /** 标题或全拼子串命中。 */
    SUBSTRING,

    /** 子序列兜底推定命中（查询字符按序散落在标题中），可靠性弱于子串。 */
    SUBSEQUENCE,

    /** 未命中。 */
    NONE,
}

/**
 * 三态标记：assumed / clamped / invalid，另设 [PLAIN] 作为正常强匹配的中性态。
 *
 * - [PLAIN] 正常强匹配，无推定 / 钳制 / 非法情形。
 * - [ASSUMED] 子序列兜底推定命中，非强匹配，仅供上层降权展示。
 * - [CLAMPED] 候选被上限截断，或权重 / 限额越界被钳回合法区间。
 * - [INVALID] 输入非法（空查询、空候选集、空 id 等），结果不可用于排序。
 */
enum class Mark2 {
    /** 正常强匹配，无推定 / 钳制 / 非法情形。 */
    PLAIN,

    /** 子序列兜底推定命中，非强匹配，仅供上层降权展示。 */
    ASSUMED,

    /** 候选被上限截断，或权重 / 限额越界被钳回合法区间。 */
    CLAMPED,

    /** 输入非法（空查询、空候选集、空 id 等），结果不可用于排序。 */
    INVALID,
}

/**
 * 待排序候选条目（不可变）。
 *
 * @param id 候选稳定标识；空串在排序时丢弃并记 invalid。
 * @param title 原始标题，用于子串 / 子序列匹配。
 * @param pinyin 标题全拼（小写空格分词亦可），由上层预算后带入，本包不做转写。
 * @param initials 标题首字母串（小写），由上层预算后带入。
 */
data class CompleteEntry(
    val id: String,
    val title: String,
    val pinyin: String,
    val initials: String,
)

/** 三路车道权重；负值在打分时钳为 0 并记 clamped。 */
data class ScoreWeights(
    val fullPinyin: Double,
    val initials: Double,
    val substring: Double,
    val subsequence: Double,
) {
    companion object {
        /** 默认权重：全拼最强，首字母次之，子串再次，子序列兜底最弱。 */
        val DEFAULT: ScoreWeights = ScoreWeights(1.0, 0.8, 0.6, 0.4)
    }
}

/**
 * 排序后的单条命中（不可变）。
 *
 * @param lane 命中车道；[mark] 为三态标记；分数越高越靠前。
 */
data class CompleteHit(
    val id: String,
    val title: String,
    val score: Double,
    val lane: MatchKind2,
    val mark: Mark2,
)

/**
 * 一轮排序的只读回执。
 *
 * @param hits 排序并截断后的命中列表。
 * @param totalCandidates 入参候选总数（未去重前）。
 * @param dropped 被截断丢弃的候选条数。
 * @param invalid 本轮输入是否非法；非法时 [hits] 为空。
 */
data class CompleteResult(
    val hits: List<CompleteHit>,
    val totalCandidates: Int,
    val dropped: Int,
    val invalid: Boolean,
)

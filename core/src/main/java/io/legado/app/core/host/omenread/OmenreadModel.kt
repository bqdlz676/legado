package io.legado.app.core.host.omenread

/**
 * 异象识别状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 词条、命中与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：按征兆词表在段落里逐条扫命中，记录起始 / 结束偏移、类别与可信度分（0–100 整数）；
 * 可信度由词条基础分加上下文加成后夹紧到区间内。时间一律 nowMs: Long 入参，不引 java.time。
 */

/**
 * 征兆词表条目。
 *
 * @property lemma 征兆词（在段落中做连续子串匹配）。
 * @property category 异象类别（彗孛 / 陨星 / 日蚀……）。
 * @property baseScore 基础可信度分，0–100。
 */
data class OmenWord(
    val lemma: String,
    val category: String,
    val baseScore: Int,
)

/**
 * 段落中的一条异象命中。
 *
 * @property lemma 命中的征兆词。
 * @property category 异象类别。
 * @property startOffset 命中起始下标（含）。
 * @property endOffset 命中结束下标（不含）。
 * @property confidence 可信度分，0–100 整数。
 */
data class OmenHit(
    val lemma: String,
    val category: String,
    val startOffset: Int,
    val endOffset: Int,
    val confidence: Int,
)

/**
 * 识别结果快照（不可变，外部只读）。
 *
 * @property hits 去重与重叠消解后的命中条目。
 * @property hitCount 命中条目总数。
 * @property scoredCount 可信度达到及格线的条目数。
 * @property analyzedAt 本次识别时间戳（nowMs 入参原样留存）。
 */
data class ReadState(
    val hits: List<OmenHit>,
    val hitCount: Int,
    val scoredCount: Int,
    val analyzedAt: Long,
)

/** 事件封闭集合：识别侧发动作，迁移规则收口在 [OmenreadHost]。 */
sealed interface OmenreadEvent {

    /** 段落文本就绪，携带本次分析时间戳。 */
    data class Analyze(val text: String, val nowMs: Long) : OmenreadEvent

    /** 征兆词表缺失 / 无法装载，落 Failed。 */
    data class LexiconMissing(val reason: String) : OmenreadEvent

    /** 复位：清空命中与统计，回 Empty。 */
    data object Reset : OmenreadEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 词表缺失；[DEGRADED] 有重叠命中被消解。 */
enum class ReadMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有重叠命中被舍弃；[Empty] 零有效命中；
 * [Failed] 词表缺失，携带可读原因。
 */
enum class ReadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

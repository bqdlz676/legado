package io.legado.app.core.host.transpair

/**
 * 句对对齐模型（纯 JVM 纯数据：只有字符串与整数，不持有任何 UI / 平台类型；
 * 本包独立声明自己的句、配对与未配对清单，不引用其他 host 包）。
 */

/**
 * 一句原文对一句译文的配对记录，双方各自保留切句后的原文与下标。
 *
 * @property sourceIndex 原文句下标。
 * @property targetIndex 译文句下标。
 * @property source 配对的原文句（含句尾标点）。
 * @property target 配对的译文句（含句尾标点）。
 */
data class SentencePair(
    val sourceIndex: Int,
    val targetIndex: Int,
    val source: String,
    val target: String,
)

/**
 * 一次对齐的只读结果：已配对清单与两侧未配对清单，连同句数与配对数。
 *
 * @property pairs 按下标顺序排列的句对清单。
 * @property unpairedSource 原文侧未能配上译文的句子。
 * @property unpairedTarget 译文侧未能配上原文的句子。
 * @property sourceCount 原文切出的句子总数。
 * @property targetCount 译文切出的句子总数。
 * @property pairedCount 成功配对的句数。
 */
data class PairReport(
    val pairs: List<SentencePair>,
    val unpairedSource: List<String>,
    val unpairedTarget: List<String>,
    val sourceCount: Int,
    val targetCount: Int,
    val pairedCount: Int,
)

/** 对齐判定标记：OK 两侧句数一致；UNEQUAL 句数不等；EMPTY 两侧均无句子；INVALID 输入非法。 */
enum class PairMark {

    OK,
    UNEQUAL,
    EMPTY,
    INVALID,
}

/**
 * 一次对齐回执：对齐结果 + 标记 + 可读原因；非法时清单归零，原因非空。
 *
 * @property report 计算出的对齐快照。
 * @property mark 判定标记。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class PairOutcome(
    val report: PairReport,
    val mark: PairMark,
    val reason: String,
)

/**
 * 对齐状态机输入事件封闭集合。
 *
 * 视觉层只把「原文句串 + 译文句串 + 时间戳」翻译成这些事件；
 * 切句与配对规则全部收口在 [TranspairHost]，外部不得就地改句对。
 */
sealed interface PairEvent {

    /** 喂入一次原文句串与译文句串，请求对齐；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Align(
        val source: String,
        val target: String,
        val nowMs: Long,
    ) : PairEvent

    /** 复位：回到无句子的初始态；累计统计不清零。 */
    data object Reset : PairEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PairStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

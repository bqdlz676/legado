package io.legado.app.core.host.transstack

/**
 * 译文栈模型（纯 JVM 纯数据：只有字符串与整数，不持有任何 UI / 平台类型；
 * 本包独立声明自己的引擎条目、排序条目与合并结果，不引用其他 host 包）。
 */

/**
 * 单个引擎对同一段原文给出的候选译文。
 *
 * @property engine 引擎标识（非空串）。
 * @property text 引擎译文文本。
 * @property score 置信分，口径 0–100，分值越高越可信。
 */
data class EngineEntry(
    val engine: String,
    val text: String,
    val score: Int,
)

/**
 * 排序去重后留在栈上的一条译文：名次、来源引擎、文本与置信分。
 *
 * @property rank 名次，从 1 开始。
 * @property engine 来源引擎标识。
 * @property text 译文文本。
 * @property score 置信分。
 */
data class StackEntry(
    val rank: Int,
    val engine: String,
    val text: String,
    val score: Int,
)

/**
 * 一次合并的只读结果：排序去重后的栈、首选译文、去重条数、是否并列与来源标记序列。
 *
 * @property entries 按置信分降序排列的栈上条目。
 * @property winnerEngine 首选译文的来源引擎。
 * @property winnerText 首选译文文本。
 * @property winnerScore 首选译文置信分。
 * @property deduped 因文本与已有条目完全相同而被剔除的候选条数。
 * @property tie 前两名置信分相同则为 true，表示存在并列。
 * @property sourceMarks 名次序列上的引擎标记，便于上层按来源回查。
 */
data class StackResult(
    val entries: List<StackEntry>,
    val winnerEngine: String,
    val winnerText: String,
    val winnerScore: Int,
    val deduped: Int,
    val tie: Boolean,
    val sourceMarks: List<String>,
)

/** 栈判定标记：OK 无去重无并列；DEDUP 有重复文本被剔除；TIE 前两名并列；EMPTY 无候选；INVALID 输入非法。 */
enum class StackMark {

    OK,
    DEDUP,
    TIE,
    EMPTY,
    INVALID,
}

/**
 * 一次合并回执：合并结果 + 标记 + 可读原因；非法时结果归零位，原因非空。
 *
 * @property result 计算出的合并快照。
 * @property mark 判定标记。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class StackOutcome(
    val result: StackResult,
    val mark: StackMark,
    val reason: String,
)

/**
 * 译文栈状态机输入事件封闭集合。
 *
 * 视觉层只把「段落键 + 各引擎候选 + 时间戳」翻译成这些事件；
 * 排序、去重与并列判定全部收口在 [TransstackHost]，外部不得就地改栈序。
 */
sealed interface StackEvent {

    /** 喂入一段原文的全部引擎候选，请求合并入栈；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Push(
        val paragraphKey: String,
        val entries: List<EngineEntry>,
        val nowMs: Long,
    ) : StackEvent

    /** 复位：回到空栈初始态；累计统计不清零。 */
    data object Reset : StackEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class StackStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

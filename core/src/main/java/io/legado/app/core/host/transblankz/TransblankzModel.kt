package io.legado.app.core.host.transblankz

/**
 * 翻译空态模型（纯 JVM 纯数据：只有字符串与整数，不持有任何 UI / 平台类型；
 * 本包独立声明自己的空态种类、文案键与建议，不引用其他 host 包）。
 */

/** 空态种类：NONE 无空态；SOURCE_EMPTY 原文为空；TARGET_EMPTY 译文为空；ENGINE_ALL_FAILED 引擎全部失败。 */
enum class BlankKind {

    NONE,
    SOURCE_EMPTY,
    TARGET_EMPTY,
    ENGINE_ALL_FAILED,
}

/**
 * 一次空态判定的只读报告：种类、文案键、建议与计数快照。
 *
 * @property kind 判定出的空态种类。
 * @property copyKey 上层取文案的键；NONE 时为空串。
 * @property suggestion 给用户的操作建议；NONE 时为空串。
 * @property sourceChars 原文字符数（空白按 0 计）。
 * @property targetChars 译文字符数（空白按 0 计）。
 * @property failedEngines 本次失败的引擎数量。
 * @property totalEngines 本次参与翻译的引擎总数。
 * @property nowMs 入参时间戳，不取系统钟。
 */
data class BlankReport(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val sourceChars: Int,
    val targetChars: Int,
    val failedEngines: Int,
    val totalEngines: Int,
    val nowMs: Long,
)

/** 空态判定标记：OK 无空态；SOURCE 原文为空；TARGET 译文为空；ENGINE 引擎全失败；INVALID 输入非法。 */
enum class BlankMark {

    OK,
    SOURCE,
    TARGET,
    ENGINE,
    INVALID,
}

/**
 * 一次判定回执：空态报告 + 标记 + 可读原因；非法时报告归零位，原因非空。
 *
 * @property report 计算出的空态快照。
 * @property mark 判定标记。
 * @property reason 拦截原因；正常通过为空串。
 */
data class BlankOutcome(
    val report: BlankReport,
    val mark: BlankMark,
    val reason: String,
)

/**
 * 空态状态机输入事件封闭集合。
 *
 * 视觉层只把「原文 + 译文 + 失败引擎清单 + 引擎总数 + 时间戳」翻译成这些事件；
 * 空态归类与文案选取全部收口在 [TransblankzHost]，外部不得就地改建议文案。
 */
sealed interface BlankEvent {

    /** 喂入一次翻译现场，请求判定空态；[nowMs] 为入参时间戳，不取系统钟。 */
    data class Inspect(
        val source: String,
        val target: String,
        val failedEngines: List<String>,
        val totalEngines: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到无现场初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

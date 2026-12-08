package io.legado.app.core.host.guttermargin

/**
 * 版心留白输入模型：画布宽高、目标每行字数、字号。
 *
 * nowMs 为调用时刻由外层注入的时间戳（毫秒），本包不读取任何时钟 API，
 * 也不做日期换算；时间字段仅留作结果追溯与埋点对照。
 */
data class GutterMarginModel(
    val canvasWidth: Long,
    val canvasHeight: Long,
    val targetChars: Int,
    val fontSize: Int,
    val nowMs: Long
)

/**
 * 测算结果四态：就绪 / 降级 / 空态 / 失败。
 *
 * 禁止用 null 兜底：任何一种不可测算的情形都落到下面具名状态之一，
 * 调用方按分支取 Stats 或理由字符串，不做空判断之外的猜测。
 */
sealed class GutterMarginState {

    /** 目标字数在画布内排得下，版心与边距按目标字数给出。 */
    data class Ready(val stats: GutterMarginStats) : GutterMarginState()

    /** 目标行宽吃满或超出画布，按画布可容字数收缩排版，左右留白归零。 */
    data class Degraded(val stats: GutterMarginStats, val reason: String) : GutterMarginState()

    /** 画布窄于一字，或字号为零，字宽本身无法测量。 */
    data class Empty(val reason: String) : GutterMarginState()

    /** 几何参数非法：宽高非正、目标字数非正等。 */
    data class Failed(val reason: String) : GutterMarginState()
}

package io.legado.app.core.host.doublank

/**
 * 句读空态输入：textLen 原文字数，markCount 已标注数，limit 允许上限。
 * 为什么要三个量：空态可能是"没原文""还没标注""标注太多"，三者提示完全不同。
 */
data class DoublankInput(
    val textLen: Int,
    val markCount: Int,
    val limit: Int
)

/**
 * 空态结果四态，禁 null。
 * Ready 装配出文案与动作；Degraded 只能给文字不能给插画；
 * Empty 不需要空态；Failed 入参非法。
 */
sealed class DoublankResult {
    data class Ready(
        val titleKey: String,
        val bodyKey: String,
        val actionKey: String,
        val kind: String
    ) : DoublankResult()

    data class Degraded(
        val titleKey: String,
        val bodyKey: String
    ) : DoublankResult()

    data class Empty(
        val reasonKey: String
    ) : DoublankResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : DoublankResult()
}

/** 空态种类常量，壳层据此选图与埋点。 */
object DoublankKind {
    const val NO_TEXT = "no_text"
    const val NO_MARK = "no_mark"
    const val OVER_LIMIT = "over_limit"
    const val NONE = "none"
}

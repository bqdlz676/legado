package io.legado.app.core.host.marginblank

/**
 * 页边批注空态输入（纯整数口径，禁浮点）。
 * noteCount 当前批注数；pageHeight 页高；anchorY 锚点坐标；anchorSeen 是否真的收到锚点；
 * nowMs 时刻由壳层传入，内核不读系统时钟。
 * 为什么 anchorSeen 单独传：没有锚点时不能拿 anchorY 去判越界，否则默认 0 会误报。
 */
data class MarginblankInput(
    val noteCount: Int,
    val pageHeight: Int,
    val anchorY: Int,
    val anchorSeen: Boolean,
    val nowMs: Long
)

/**
 * 空态结果四态，禁 null 兜底。
 * Ready 给出文案键与建议动作键；Degraded 两类空态同时命中，只给通用文案；
 * Empty 不属于空态，交给正常渲染；Failed 入参非法。
 */
sealed class MarginblankResult {

    /** Ready：kind 固定取空态种类之一，copyKey 主文案，suggestionKey 下一步建议。 */
    data class Ready(
        val copyKey: String,
        val suggestionKey: String,
        val kind: String,
        val nowMs: Long
    ) : MarginblankResult()

    /** Degraded：多类空态撞车，缺细分建议，reasonKey 记录撞车原因。 */
    data class Degraded(
        val copyKey: String,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginblankResult()

    /** Empty：有批注、页高正常、锚点在界内，不该显示空态。 */
    data class Empty(
        val reasonKey: String,
        val nowMs: Long
    ) : MarginblankResult()

    /** Failed：入参非法，code 区分类别。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginblankResult()
}

/** 空态种类，取值固定，不许扩展成自由字符串。 */
object MarginblankKind {
    const val NO_NOTE = "no_note"
    const val PAGE_ZERO = "page_zero"
    const val ANCHOR_OOB = "anchor_oob"
    const val NONE = "none"
}

/** 文案键与错误码集中处。 */
object MarginblankKey {
    const val CODE_COUNT_NEGATIVE = 1
    const val CODE_PAGE_NEGATIVE = 2
    const val KEY_COUNT_NEGATIVE = "marginblank.count_negative"
    const val KEY_PAGE_NEGATIVE = "marginblank.page_negative"
    const val KEY_NOT_BLANK = "marginblank.not_blank"
    const val KEY_COLLISION = "marginblank.reason_collision"
    const val KEY_BOTH_EMPTY = "marginblank.both_empty"
    const val KEY_NO_NOTE_TITLE = "marginblank.no_note_title"
    const val KEY_NO_NOTE_SUGGEST = "marginblank.suggest_add_note"
    const val KEY_PAGE_ZERO_TITLE = "marginblank.page_zero_title"
    const val KEY_PAGE_ZERO_SUGGEST = "marginblank.suggest_reflow"
    const val KEY_ANCHOR_OOB_TITLE = "marginblank.anchor_oob_title"
    const val KEY_ANCHOR_OOB_SUGGEST = "marginblank.suggest_reanchor"
    const val KEY_ACTION_NONE = "marginblank.action_none"
}

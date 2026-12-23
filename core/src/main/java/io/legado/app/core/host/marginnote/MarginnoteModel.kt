package io.legado.app.core.host.marginnote

/**
 * 批注摆放输入（纯整数几何，禁浮点）。
 * anchorY 锚点纵向坐标；pageHeight 页高；noteHeight 注文本所需高度；
 * topReserve/bottomReserve 上下留白；nowMs 调用时刻由壳层传入，内核不读系统时钟。
 * 为什么 nowMs 走入参：埋点快照要可复现，内核一旦自取时钟，单测就无法固定时间。
 */
data class MarginnoteInput(
    val anchorY: Int,
    val pageHeight: Int,
    val noteHeight: Int,
    val topReserve: Int,
    val bottomReserve: Int,
    val nowMs: Long
)

/**
 * 摆放结果四态，禁 null 兜底。
 * Ready 坐标与可用高度齐备；Degraded 两侧都放不下完整注文，高度被钳到方向内最大值；
 * Empty 注文高度为 0，没有需要摆放的内容；Failed 入参非法。
 */
sealed class MarginnoteResult {

    /** Ready：注文本落在锚点上方或下方，flipped 表示是否向上翻转。 */
    data class Ready(
        val anchorY: Int,
        val noteTopY: Int,
        val noteBottomY: Int,
        val availMaxHeight: Int,
        val flipped: Boolean,
        val nowMs: Long
    ) : MarginnoteResult()

    /** Degraded：完整高度两侧均不可容纳，clampedHeight 为钳制后高度，preferredBelow 为优选方向。 */
    data class Degraded(
        val anchorY: Int,
        val noteTopY: Int,
        val noteBottomY: Int,
        val clampedHeight: Int,
        val preferredBelow: Boolean,
        val nowMs: Long
    ) : MarginnoteResult()

    /** Empty：注文高度为 0，壳层不应绘制注文框。 */
    data class Empty(
        val reasonKey: String,
        val nowMs: Long
    ) : MarginnoteResult()

    /** Failed：入参非法，code 区分非法类别，reasonKey 给壳层兜底文案。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val nowMs: Long
    ) : MarginnoteResult()
}

/** 文案键与常量集中处，取值固定，不许散落到壳层另造一套。 */
object MarginnoteKey {
    const val GAP = 24
    const val CODE_NEGATIVE = 1
    const val CODE_PAGE_ZERO = 2
    const val CODE_RESERVE_OVER = 3
    const val CODE_ANCHOR_OOB = 4
    const val KEY_NEGATIVE = "marginnote.negative"
    const val KEY_PAGE_ZERO = "marginnote.page_zero"
    const val KEY_RESERVE_OVER = "marginnote.reserve_over"
    const val KEY_ANCHOR_OOB = "marginnote.anchor_oob"
    const val KEY_NOTE_ZERO = "marginnote.note_zero"
}

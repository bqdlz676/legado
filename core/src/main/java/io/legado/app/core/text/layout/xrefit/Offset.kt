package io.legado.app.core.text.layout.xrefit

/**
 * 两落点之间的跨章页偏移结果。
 *
 * @property deltaPages 页序差（目标页 − 源页）；任一端缺页序时为 null，不给假数。
 * @property sameChapter 两端同章；同章只算章内页差。
 * @property crossChapter 两端跨章；页序差按全书连续页序累计，章长表由分页层注入。
 * @property backward 目标章早于源章：反向引用，允许成立，偏移照算。
 * @property partial 任一端缺页序（[Target.chapterOnly] 或页序为负）；算不出就返 null。
 */
data class OffsetResult(
    val deltaPages: Int?,
    val sameChapter: Boolean,
    val crossChapter: Boolean,
    val backward: Boolean,
    val partial: Boolean,
)

/**
 * 跨章 / 页偏移算术：只做章页坐标差，不翻页、不重排。
 *
 * 〔口径〕pageIndex 视为全书连续页序；同章返章内页差，跨章返连续页序之差。
 * 反向引（目标章更早）允许存在，标 [OffsetResult.backward]，偏移照算。缺页序一端
 * 即整体标 partial 并返 null——坐标不全时宁可不报，也不拿章序凑页差。
 */
object Offset {

    /**
     * 算两落点偏移。
     *
     * @param from 源落点。
     * @param to 目标落点。
     */
    fun offset(from: Target, to: Target): OffsetResult {
        val pageMissing = from.pageIndex < 0 || to.pageIndex < 0
        if (pageMissing) {
            return OffsetResult(
                deltaPages = null,
                sameChapter = false,
                crossChapter = false,
                backward = false,
                partial = true,
            )
        }

        val sameChapter = from.chapterIndex == to.chapterIndex
        val backward = to.chapterIndex < from.chapterIndex
        val delta = to.pageIndex - from.pageIndex
        return OffsetResult(
            deltaPages = delta,
            sameChapter = sameChapter,
            crossChapter = !sameChapter,
            backward = backward,
            partial = false,
        )
    }
}

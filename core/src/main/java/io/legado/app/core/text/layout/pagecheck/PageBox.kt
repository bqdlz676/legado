package io.legado.app.core.text.layout.pagecheck

/**
 * 成品页体检：页面盒。
 *
 * 为什么只做几何判定：本层是整页排版算完后的最后一关自检；脏输入（尺寸 ≤0）不参与打分，
 * 直接标 [invalid] 跳过体检，避免脏页把越界、孤行等统计带偏。本件只出标记，不重排。
 *
 * @property pageW 纸面宽（px）。
 * @property pageH 纸面高（px）。
 * @property contentW 版心宽（px）。
 * @property contentH 版心高（px）。
 */
data class PageBox(
    val pageW: Float,
    val pageH: Float,
    val contentW: Float,
    val contentH: Float,
) {

    /** 任一尺寸 ≤0：脏输入，该页跳过体检，不参与打分。 */
    private val dirty: Boolean
        get() = pageW <= 0f || pageH <= 0f || contentW <= 0f || contentH <= 0f

    /**
     * 版心比纸还大（宽或高超纸面）：同样判 [invalid]，另留 [oversize] 痕交上层重排。
     * 脏输入优先归 [invalid]，不再重复标 oversize，避免一页挂两个互相打架的口径。
     */
    val oversize: Boolean
        get() = !dirty && (contentW > pageW || contentH > pageH)

    /** 脏输入或版心超纸面均归无效；超纸面另由 [oversize] 留痕。 */
    val invalid: Boolean
        get() = dirty || oversize
}

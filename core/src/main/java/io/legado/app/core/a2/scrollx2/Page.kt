package io.legado.app.core.a2.scrollx2

import kotlin.math.abs

/** 翻页判定结果：越阈翻页带方向；未越阈回弹；参数非法单列。 */
sealed interface PageOutcome {

    /**
     * 越过翻页阈。
     *
     * @param forward 方向符号；正负口径由上层坐标系定，本层只记录拖拽距离的正负
     */
    data class Flip(val forward: Boolean) : PageOutcome

    /** 未越阈，回弹回当前页。 */
    object SpringBack : PageOutcome

    /** 页高或比例非法，不做翻页判定。 */
    object Invalid : PageOutcome
}

/**
 * 翻页判定：位移超页高比例阈值才翻页，否则回弹。
 *
 * 为什么取比例而不是固定像素：页高随屏幕字号与排版变，固定像素在大字页上太灵敏、
 * 小字页上太迟钝；按页高比例判定，跟手程度在各排版下一致。
 */
object Page {

    /** 默认翻页比例：页高的 1/3。低于此值像误触，高于此值跟手迟钝；1/3 是阅读器常见起手口径。 */
    const val DEFAULT_FLIP_RATIO = 1.0 / 3.0

    /**
     * 判定一次拖拽是否翻页。
     *
     * @param pageHeight 当前页高；<=0 判 invalid
     * @param dragDistance 拖拽位移（带方向符号）
     * @param ratio 翻页阈比例；必须在 (0,1)，否则判 invalid
     */
    fun decide(
        pageHeight: Double,
        dragDistance: Double,
        ratio: Double = DEFAULT_FLIP_RATIO,
    ): PageOutcome {
        if (pageHeight <= 0.0) return PageOutcome.Invalid
        if (ratio <= 0.0 || ratio >= 1.0) return PageOutcome.Invalid
        val threshold = pageHeight * ratio
        if (abs(dragDistance) < threshold) return PageOutcome.SpringBack
        return PageOutcome.Flip(forward = dragDistance > 0.0)
    }
}

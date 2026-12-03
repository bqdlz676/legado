package io.legado.app.ui.book.read.ink

import kotlin.math.abs

/**
 * 横排滑动翻页手势纯判定（R17：手势随排版方向，与书类型无关）。
 *
 * 口径：
 *  - 竖排模式不接滑动翻页（走右下角掀角通道），任何滑动位移返回 null；
 *  - 横排模式：横向拖拽为主轴，累计位移绝对值超
 *    [ReaderLayoutPolicy.SLIDE_THRESHOLD_PX] 才判方向；向左滑（dx < 0）→ [EdgeDirection.Next]，
 *    向右滑（dx > 0）→ [EdgeDirection.Prev]；
 *  - 纵向拖拽 / 位移不足 / 非法数值（NaN / Inf）返回 null，不翻页、不抛异常。
 *
 * 本件只做标量判定，不挂 PointerInput / View 监听；事件采集在 Compose 遮罩层，
 * 与既有 [GestureRouter] 点按通道共用同一 [ReaderShellHost.turnPage] 出口，不另写翻页裁决。
 */
object SlideGestureClassifier {

    /**
     * @param dx 拖拽累计位移 x（松手时相对按下点，px；负 = 向左滑）。
     * @param dy 拖拽累计位移 y（px）。
     * @param mode 当前排版方向。
     * @param thresholdPx 翻页阈值 px；非正回落默认阈值。
     */
    fun classify(
        dx: Float,
        dy: Float,
        mode: ReaderLayoutMode,
        thresholdPx: Float = ReaderLayoutPolicy.SLIDE_THRESHOLD_PX,
    ): EdgeDirection? {
        if (mode != ReaderLayoutMode.Horizontal) return null
        if (!dx.isFinite() || !dy.isFinite()) return null
        val threshold = if (thresholdPx > 0f) {
            thresholdPx
        } else {
            ReaderLayoutPolicy.SLIDE_THRESHOLD_PX
        }
        if (abs(dx) < threshold) return null
        // 纵向分量压过横向：视为纵向滚动意图，不横向翻页。
        if (abs(dy) > abs(dx)) return null
        return if (dx < 0f) EdgeDirection.Next else EdgeDirection.Prev
    }
}

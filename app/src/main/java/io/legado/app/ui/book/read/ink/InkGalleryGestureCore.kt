package io.legado.app.ui.book.read.ink

/**
 * 图集浮层手势的纯 JVM 裁决件（对账「左右滑翻张 / 双指捏合缩放」体验缺口）。
 *
 * 职责边界：
 *  - 只裁决「滑动累计位移是否够翻张、翻向哪张」与「捏合倍率叠加后钳到哪一档」；
 *    不引用 View / Context / Compose 状态 / Bitmap / 加载器，不注册任何手势检测器；
 *  - 手势采集（拖动累计、捏合倍率回调）归浮层 Compose 面（[InkImageGalleryOverlay]），
 *    状态改写归 [InkImageGalleryState]（翻张经 `next()` / `prev()`，缩放经 `zoomTo()`）；
 *  - 越界 / 单图 / 空图集一律不出翻张意图；缩放倍率钳在状态机给定的上下限内。
 *
 * 口径：
 *  - 翻张不循环：首张右滑、末张左滑均判 [GalleryNavIntent.None]，序号不回绕、不出负数；
 *  - 单图（refs.size == 1）与空图集静止不响应；
 *  - 缩放叠乘增量倍率后钳制；非正倍率兜底为不改动当前档。
 */

/** 图集翻张意图。 */
enum class GalleryNavIntent {
    /** 不翻张（未过阈值 / 到头 / 单图空图集）。 */
    None,

    /** 翻上一张（右滑）。 */
    Prev,

    /** 翻下一张（左滑）。 */
    Next,
}

object InkGalleryGestureCore {

    /** 默认翻张滑动阈值（px）；浮层按屏幕密度换算后传入，本常量仅作兜底口径。 */
    const val DEFAULT_SWIPE_THRESHOLD_PX = 48f

    /**
     * 裁决一次水平拖动结束后的翻张意图。
     *
     * @param accumulatedDx 拖动累计水平位移（px）：右滑为正，左滑为负。
     * @param thresholdPx 触发翻张的最小位移（px）；非正数视为不响应。
     * @param hasPrev 状态机当前是否有上一张（`InkImageGalleryState.hasPrev`）。
     * @param hasNext 状态机当前是否有下一张（`InkImageGalleryState.hasNext`）。
     * @param singleOrEmpty 图集是否为单图 / 空图集；是则一律不响应翻张。
     */
    fun swipeIntent(
        accumulatedDx: Float,
        thresholdPx: Float,
        hasPrev: Boolean,
        hasNext: Boolean,
        singleOrEmpty: Boolean,
    ): GalleryNavIntent {
        if (singleOrEmpty) return GalleryNavIntent.None
        if (thresholdPx <= 0f) return GalleryNavIntent.None
        if (accumulatedDx > thresholdPx) {
            return if (hasPrev) GalleryNavIntent.Prev else GalleryNavIntent.None
        }
        if (accumulatedDx < -thresholdPx) {
            return if (hasNext) GalleryNavIntent.Next else GalleryNavIntent.None
        }
        return GalleryNavIntent.None
    }

    /**
     * 在当前倍率上叠加一次捏合增量倍率，钳在 [minScale]..[maxScale]。
     *
     * @param current 当前倍率（来自 `InkImageGalleryState.scale`）。
     * @param zoomChange 本次捏合增量倍率（>1 放大，<1 缩小；来自变换手势回调）。
     * @param minScale 倍率下限（`InkImageGalleryState.MIN_SCALE`）。
     * @param maxScale 倍率上限（`InkImageGalleryState.MAX_SCALE`）。
     * @return 钳制后的目标倍率；`zoomChange` 非正时保持当前档。
     */
    /**
     * 双击切换目标倍率：已放大 → 回到 1f（原始尺寸）；未放大 → 到 [doubleTapScale]。
     *
     * @param current 当前倍率。
     * @param doubleTapScale 双击放大目标倍率（由调用侧按状态机上限决定）。
     */
    fun doubleTapTarget(current: Float, doubleTapScale: Float): Float =
        if (current > 1f) 1f else doubleTapScale

    /**
     * 缩放态平移：把本次位移叠加到已有偏移，并按「图片超出视口的余量」钳制。
     *
     * 口径：`scale <= 1f` 时任何平移都归零（未放大就没有可看的余量，避免松手后图跑出屏幕）；
     * 放大后单轴可移动余量 = `视口边长 × (scale − 1) / 2`（图片居中缩放，两侧各溢出一半）。
     *
     * @param current 当前偏移（px，正为右/下）。
     * @param delta 本次位移（px）。
     * @param viewportPx 该轴视口边长（px）；非正数视为不可动，回零。
     * @param scale 当前缩放倍率。
     */
    fun panOffset(current: Float, delta: Float, viewportPx: Float, scale: Float): Float {
        if (scale <= 1f || viewportPx <= 0f) return 0f
        val limit = viewportPx * (scale - 1f) / 2f
        return (current + delta).coerceIn(-limit, limit)
    }

    fun clampZoom(current: Float, zoomChange: Float, minScale: Float, maxScale: Float): Float {
        val base = current.coerceIn(minScale, maxScale)
        val factor = if (zoomChange > 0f) zoomChange else 1f
        return (base * factor).coerceIn(minScale, maxScale)
    }
}

package io.legado.app.ui.image

import kotlin.math.min

/**
 * WB284 · 图片双击缩放锚点纯函数裁决器（无状态、无平台依赖，JVM 单测可直调）。
 *
 * 为什么存在：[ImageZoomAnchorState] 只钉出口形状与阈值；本件把可迁移规则收成一组纯函数——
 * 尺寸 / 倍率 / 锚点三道校验序、以点击点为不动点的锚定反算、可视区平移夹取与方向标记、
 * 内容小于视口居中不放大、回落倍率为 1 时平移归零。函数不改入参、不持可变字段、不读系统时钟，
 * 调用方拿到新帧后丢弃旧帧；同输入幂等复现同一结论。
 *
 * 边界口径：倍率非正、尺寸非法、锚点越界一律返回 [ImageZoomAnchorState.Rejected]，不静默改写
 * 输入；目标倍率超上限夹取到 [ImageZoomAnchorLimits.MAX_SCALE] 并记夹取标记；夹取命中的边写入
 * [ImageZoomAnchorEdge] 集合，不在函数内部吞方向。
 *
 * 纯性约束：只引 `kotlin.math`；不 `import android.*` / `androidx.*`；不读系统；几何换算不引外部库。
 */
object ImageZoomAnchorResolver {

    // ─────────────────────────── 公开入口 ───────────────────────────

    /**
     * 布局适配：按短边等比把内容收进视口；内容宽高均未超视口时按基准倍率 1.0 居中，不放大。
     *
     * @return [ImageZoomAnchorState.Fitted]（内容大于视口）/ [ImageZoomAnchorState.FitsSmall]
     *         （内容小于视口）；尺寸非法返回 [ImageZoomAnchorState.Rejected]。
     */
    fun fit(content: ImageZoomAnchorSize, viewport: ImageZoomAnchorSize): ImageZoomAnchorState {
        if (!content.isValid()) {
            return ImageZoomAnchorState.Rejected(
                reason = ImageZoomAnchorRejectReason.CONTENT_SIZE_INVALID,
                detail = "内容尺寸 ${content.width}×${content.height} 非正有限，无图可放。",
            )
        }
        if (!viewport.isValid()) {
            return ImageZoomAnchorState.Rejected(
                reason = ImageZoomAnchorRejectReason.VIEWPORT_SIZE_INVALID,
                detail = "视口尺寸 ${viewport.width}×${viewport.height} 非正有限，无可视区可放。",
            )
        }

        if (content.width <= viewport.width && content.height <= viewport.height) {
            val frame = ImageZoomAnchorFrame(
                scale = ImageZoomAnchorLimits.BASE_SCALE,
                offsetX = (viewport.width - content.width) / 2.0,
                offsetY = (viewport.height - content.height) / 2.0,
                content = content,
                viewport = viewport,
            )
            return ImageZoomAnchorState.FitsSmall(frame)
        }

        val fitScale = min(viewport.width / content.width, viewport.height / content.height)
        val frame = ImageZoomAnchorFrame(
            scale = fitScale,
            offsetX = (viewport.width - content.width * fitScale) / 2.0,
            offsetY = (viewport.height - content.height * fitScale) / 2.0,
            content = content,
            viewport = viewport,
        )
        return ImageZoomAnchorState.Fitted(frame)
    }

    /**
     * 双击裁决：当前未放大则以 ([tapX], [tapY]) 为锚放大一步；当前已放大则退回基准适配帧。
     *
     * 校验序（确定序，先命中先拒绝，不回退、不静默降级）：当前帧取出 → 倍率闸 → 锚点闸 → 方向裁决。
     * 当前已是拒绝态则原样返回，不二次改写。
     *
     * @return [ImageZoomAnchorState.ZoomedAtAnchor] / [ImageZoomAnchorState.FallbackToFit]；
     *         校验未过返回对应拒绝分支。
     */
    fun doubleTap(
        current: ImageZoomAnchorState,
        tapX: Double,
        tapY: Double,
    ): ImageZoomAnchorState {
        val frame = frameOf(current) ?: return current

        if (!frame.scale.isFinite() || frame.scale <= 0.0) {
            return ImageZoomAnchorState.Rejected(
                reason = ImageZoomAnchorRejectReason.SCALE_NON_POSITIVE,
                detail = "当前倍率 ${frame.scale} 非正有限，锚点反算无分母，未静默改写。",
            )
        }
        if (!tapX.isFinite() || !tapY.isFinite() ||
            tapX < -ImageZoomAnchorLimits.BOUND_EPS ||
            tapX > frame.viewport.width + ImageZoomAnchorLimits.BOUND_EPS ||
            tapY < -ImageZoomAnchorLimits.BOUND_EPS ||
            tapY > frame.viewport.height + ImageZoomAnchorLimits.BOUND_EPS
        ) {
            return ImageZoomAnchorState.Rejected(
                reason = ImageZoomAnchorRejectReason.ANCHOR_OUT_OF_BOUNDS,
                detail = "点击点 ($tapX, $tapY) 越出视口 " +
                    "0..${frame.viewport.width}×0..${frame.viewport.height}，未按最近点落位。",
            )
        }

        // 已放大 → 回落基准；未放大 → 锚点放大一步。
        if (frame.scale > ImageZoomAnchorLimits.BASE_SCALE + ImageZoomAnchorLimits.BOUND_EPS) {
            return fallbackToFit(frame)
        }
        return zoomAtAnchor(frame, tapX, tapY)
    }

    /**
     * 事件归约：[ImageZoomAnchorEvent.LayoutFit] 走适配；[ImageZoomAnchorEvent.DoubleTap] 走双击裁决。
     * 纯函数，同输入同结论，重复裁决幂等。
     */
    fun reduce(
        state: ImageZoomAnchorState,
        event: ImageZoomAnchorEvent,
    ): ImageZoomAnchorState = when (event) {
        is ImageZoomAnchorEvent.LayoutFit -> fit(event.content, event.viewport)
        is ImageZoomAnchorEvent.DoubleTap -> doubleTap(state, event.tapX, event.tapY)
    }

    // ─────────────────────────── 私有规则 ───────────────────────────

    /** 取出各帧态携带的视口帧；拒绝态无帧可迁，返回 null 由调用方原样保留。 */
    private fun frameOf(state: ImageZoomAnchorState): ImageZoomAnchorFrame? = when (state) {
        is ImageZoomAnchorState.Fitted -> state.frame
        is ImageZoomAnchorState.FitsSmall -> state.frame
        is ImageZoomAnchorState.ZoomedAtAnchor -> state.frame
        is ImageZoomAnchorState.FallbackToFit -> state.frame
        is ImageZoomAnchorState.Rejected -> null
    }

    /**
     * 锚点放大：目标倍率 = 当前倍率 × [ImageZoomAnchorLimits.DOUBLE_TAP_ZOOM_FACTOR]，超上限夹取到
     * [ImageZoomAnchorLimits.MAX_SCALE] 并记夹取标记；随后锚定反算与边界夹取。
     */
    private fun zoomAtAnchor(
        frame: ImageZoomAnchorFrame,
        tapX: Double,
        tapY: Double,
    ): ImageZoomAnchorState {
        val rawTarget = frame.scale * ImageZoomAnchorLimits.DOUBLE_TAP_ZOOM_FACTOR
        var target = rawTarget
        var clampedScale = false
        if (target > ImageZoomAnchorLimits.MAX_SCALE) {
            target = ImageZoomAnchorLimits.MAX_SCALE
            clampedScale = true
        }

        val anchored = anchorFrame(frame, tapX, tapY, target)
        val clamped = clampFrame(anchored)
        return ImageZoomAnchorState.ZoomedAtAnchor(
            frame = clamped.frame,
            clampedScale = clampedScale,
            edges = clamped.edges,
        )
    }

    /**
     * 回落基准：回到内容 / 视口尺寸决定的适配帧。基准倍率为 1.0（内容小于视口）时平移归零，
     * [ImageZoomAnchorState.FallbackToFit.resetTranslation] 置 true；适配帧带居中偏移时不归零。
     */
    private fun fallbackToFit(frame: ImageZoomAnchorFrame): ImageZoomAnchorState {
        return when (val base = fit(frame.content, frame.viewport)) {
            is ImageZoomAnchorState.FitsSmall -> ImageZoomAnchorState.FallbackToFit(
                frame = frame.copy(
                    scale = ImageZoomAnchorLimits.BASE_SCALE,
                    offsetX = 0.0,
                    offsetY = 0.0,
                ),
                resetTranslation = true,
            )
            is ImageZoomAnchorState.Fitted -> ImageZoomAnchorState.FallbackToFit(
                frame = base.frame,
                resetTranslation = false,
            )
            is ImageZoomAnchorState.Rejected -> base
            is ImageZoomAnchorState.ZoomedAtAnchor,
            is ImageZoomAnchorState.FallbackToFit -> base
        }
    }

    /**
     * 锚定反算：锚点下内容坐标在新旧倍率下保持同一位置。
     *
     * 内容坐标 = (锚点屏幕坐标 − 旧偏移) / 旧倍率；新偏移 = 锚点屏幕坐标 − 内容坐标 × 新倍率。
     */
    private fun anchorFrame(
        frame: ImageZoomAnchorFrame,
        tapX: Double,
        tapY: Double,
        newScale: Double,
    ): ImageZoomAnchorFrame {
        val contentX = (tapX - frame.offsetX) / frame.scale
        val contentY = (tapY - frame.offsetY) / frame.scale
        return frame.copy(
            scale = newScale,
            offsetX = tapX - contentX * newScale,
            offsetY = tapY - contentY * newScale,
        )
    }

    /** 夹取结果：夹后帧 + 命中的贴边方向集合；未命中边集合为空。 */
    private data class Clamped(
        val frame: ImageZoomAnchorFrame,
        val edges: Set<ImageZoomAnchorEdge>,
    )

    /**
     * 平移边界夹取：可视宽 ≤ 视口宽时水平居中且不标水平边；否则偏移钳在 [viewportW − visibleW, 0]，
     * 命中上界记 [ImageZoomAnchorEdge.LEFT]，命中下界记 [ImageZoomAnchorEdge.RIGHT]；垂直方向同理。
     */
    private fun clampFrame(frame: ImageZoomAnchorFrame): Clamped {
        val edges = mutableSetOf<ImageZoomAnchorEdge>()
        var offsetX = frame.offsetX
        var offsetY = frame.offsetY
        val eps = ImageZoomAnchorLimits.BOUND_EPS

        if (frame.visibleWidth <= frame.viewport.width + eps) {
            offsetX = (frame.viewport.width - frame.visibleWidth) / 2.0
        } else {
            val lowerX = frame.viewport.width - frame.visibleWidth
            offsetX = frame.offsetX.coerceIn(lowerX, 0.0)
            if (offsetX >= -eps) edges += ImageZoomAnchorEdge.LEFT
            if (offsetX <= lowerX + eps) edges += ImageZoomAnchorEdge.RIGHT
        }

        if (frame.visibleHeight <= frame.viewport.height + eps) {
            offsetY = (frame.viewport.height - frame.visibleHeight) / 2.0
        } else {
            val lowerY = frame.viewport.height - frame.visibleHeight
            offsetY = frame.offsetY.coerceIn(lowerY, 0.0)
            if (offsetY >= -eps) edges += ImageZoomAnchorEdge.TOP
            if (offsetY <= lowerY + eps) edges += ImageZoomAnchorEdge.BOTTOM
        }

        return Clamped(frame.copy(offsetX = offsetX, offsetY = offsetY), edges)
    }
}

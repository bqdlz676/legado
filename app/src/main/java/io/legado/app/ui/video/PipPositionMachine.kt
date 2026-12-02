package io.legado.app.ui.video

/**
 * 画中画窗口位置与吸附的纯函数裁决器（不接播放器实例、不碰平台窗口 / 显示度量类型）。
 *
 * 〔为什么需要本文件〕所有「矩形 × 屏幕尺寸 → 钳回 / 吸附 / 原位 / 拒绝」的几何裁决收口在
 * [evaluate]：越界平移钳回并保留最小可见边距（不缩放、不静默丢弃窗口），距边落入阈值则吸附对齐；
 * 非法几何输入返回 [PipPositionState.Rejected] 并携带原因码。接线层只翻译事件与执行
 * [PipPositionAction]，不得自改位置规则。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、不读系统时钟；同一 `(rect, screenWidth,
 * screenHeight)` 多次裁决必得同一结果。吸附优先级固定为「左右优先于上下」，同级并列取距离更近者、
 * 距离并列取固定次序（左先于右、上先于下），结果不依赖任何 hash 序。非法输入不抛异常。
 */
object PipPositionMachine {

    /**
     * 纯函数裁决：窗口矩形在给定屏幕尺寸下的最终位置状态。
     *
     * 裁决顺序固定：屏幕尺寸合法性 → 矩形有限性 → 宽高非正 → 超小窗口 → 钳回屏内 → 吸附对齐。
     * 任一前置校验失败即返回 [PipPositionState.Rejected]，不再进入后续几何计算。
     *
     * @param rect 待裁决窗口矩形（拖拽层上报，未做钳制）
     * @param screenWidth 屏幕可用宽度（像素，须为有限正数）
     * @param screenHeight 屏幕可用高度（像素，须为有限正数）
     */
    fun evaluate(
        rect: PipRect,
        screenWidth: Double,
        screenHeight: Double,
    ): PipPositionState {
        val screenInvalid = !screenWidth.isFinite() || !screenHeight.isFinite() ||
            screenWidth <= 0.0 || screenHeight <= 0.0
        if (screenInvalid) {
            return PipPositionState.Rejected(
                PipRejectReason.IllegalScreenSize(
                    "屏幕尺寸非法：宽=$screenWidth 高=$screenHeight（须为有限正数）",
                ),
            )
        }
        if (!rect.isFinite) {
            return PipPositionState.Rejected(
                PipRejectReason.NonFiniteRect(
                    "矩形坐标含 NaN / Inf：left=${rect.left} top=${rect.top} " +
                        "width=${rect.width} height=${rect.height}",
                ),
            )
        }
        if (rect.width <= 0.0) {
            return PipPositionState.Rejected(
                PipRejectReason.NonPositiveWidth("窗口宽度非正：width=${rect.width}"),
            )
        }
        if (rect.height <= 0.0) {
            return PipPositionState.Rejected(
                PipRejectReason.NonPositiveHeight("窗口高度非正：height=${rect.height}"),
            )
        }
        if (rect.width < PipPositionPolicy.MIN_WINDOW_WIDTH_PX ||
            rect.height < PipPositionPolicy.MIN_WINDOW_HEIGHT_PX
        ) {
            return PipPositionState.Rejected(
                PipRejectReason.WindowTooSmall(
                    "窗口小于最小尺寸：${rect.width}×${rect.height}，" +
                        "最小 ${PipPositionPolicy.MIN_WINDOW_WIDTH_PX}×" +
                        "${PipPositionPolicy.MIN_WINDOW_HEIGHT_PX}",
                ),
            )
        }

        val clamped = clampToScreen(rect, screenWidth, screenHeight)
        val wasOutOfBounds = isOutOfBounds(rect, screenWidth, screenHeight)
        val snapped = snapToEdge(rect, clamped, screenWidth, screenHeight)

        return when (snapped) {
            null -> if (wasOutOfBounds) {
                PipPositionState.ClampedBack(original = rect, clamped = clamped)
            } else {
                PipPositionState.Located(clamped)
            }

            else -> PipPositionState.Snapped(edge = snapped.edge, rect = snapped.rect)
        }
    }

    /**
     * 状态机归并：当前态 + 事件 → 下一态与动作。拒绝时保留入参原态，动作带拒绝原因；
     * 其余分支按 [evaluate] 结果落地对应动作。
     */
    fun reduce(
        state: PipPositionState,
        event: PipPositionEvent,
    ): PipPositionResult = when (event) {
        is PipPositionEvent.DragEnded -> {
            val next = evaluate(event.rect, event.screenWidth, event.screenHeight)
            val action = actionOf(next)
            val retained = if (next is PipPositionState.Rejected) state else next
            PipPositionResult(next = retained, action = action)
        }
    }

    /** 按裁决状态归并出接线层动作；拒绝态动作携带原因码。 */
    private fun actionOf(state: PipPositionState): PipPositionAction = when (state) {
        is PipPositionState.Located -> PipPositionAction.ApplyRect(state.rect)
        is PipPositionState.Snapped -> PipPositionAction.SnapTo(state.edge, state.rect)
        is PipPositionState.ClampedBack ->
            PipPositionAction.ClampTo(state.original, state.clamped)

        is PipPositionState.Rejected -> PipPositionAction.Rejected(state.reason)
    }

    /**
     * 钳回屏内：左 / 上坐标按最小可见边距钳到合法区间；窗口宽高不变（平移不缩放）。
     * 窗口宽 / 高超过屏幕可用余量时，区间下界兜底为边距值，避免上下界倒挂。
     */
    private fun clampToScreen(
        rect: PipRect,
        screenWidth: Double,
        screenHeight: Double,
    ): PipRect {
        val margin = PipPositionPolicy.MIN_VISIBLE_MARGIN_PX
        val maxLeft = (screenWidth - margin - rect.width).coerceAtLeast(margin)
        val maxTop = (screenHeight - margin - rect.height).coerceAtLeast(margin)
        val left = rect.left.coerceIn(margin, maxLeft)
        val top = rect.top.coerceIn(margin, maxTop)
        return rect.copy(left = left, top = top)
    }

    /** 原矩形是否越过屏内安全区（任一边距小于最小可见边距即视为越界）。 */
    private fun isOutOfBounds(
        rect: PipRect,
        screenWidth: Double,
        screenHeight: Double,
    ): Boolean {
        val margin = PipPositionPolicy.MIN_VISIBLE_MARGIN_PX
        return rect.left < margin ||
            rect.top < margin ||
            rect.right > screenWidth - margin ||
            rect.bottom > screenHeight - margin
    }

    /**
     * 吸附裁决：先横向后纵向（左右优先于上下）；间隙为负（窗口已越出该侧）的边不参与吸附，
     * 越界窗口只钳回、不贴边。同一轴向两边间隙都在阈值内时取更近者，间隙并列取固定次序
     * （左先于右、上先于下）。未落入任何阈值返回 null。对齐矩形以钳后矩形为基准平移。
     */
    private fun snapToEdge(
        original: PipRect,
        clamped: PipRect,
        screenWidth: Double,
        screenHeight: Double,
    ): SnappedTarget? {
        val threshold = PipPositionPolicy.SNAP_THRESHOLD_PX
        val gapLeft = original.left
        val gapRight = screenWidth - original.right
        val gapTop = original.top
        val gapBottom = screenHeight - original.bottom

        val horizontal = when {
            near(gapLeft, threshold) && near(gapRight, threshold) ->
                if (gapRight < gapLeft) SnapEdge.RIGHT else SnapEdge.LEFT

            near(gapLeft, threshold) -> SnapEdge.LEFT
            near(gapRight, threshold) -> SnapEdge.RIGHT
            else -> null
        }
        if (horizontal != null) {
            return SnappedTarget(horizontal, alignHorizontal(clamped, horizontal, screenWidth))
        }

        val vertical = when {
            near(gapTop, threshold) && near(gapBottom, threshold) ->
                if (gapBottom < gapTop) SnapEdge.BOTTOM else SnapEdge.TOP

            near(gapTop, threshold) -> SnapEdge.TOP
            near(gapBottom, threshold) -> SnapEdge.BOTTOM
            else -> null
        }
        if (vertical != null) {
            return SnappedTarget(vertical, alignVertical(clamped, vertical, screenHeight))
        }
        return null
    }

    /** 间隙在 [0, 阈值] 内才算贴边候选；负间隙（越出屏幕）不吸附。 */
    private fun near(gap: Double, threshold: Double): Boolean = gap in 0.0..threshold

    /** 横向对齐：左贴左边距 / 右贴右边距；纵向坐标保持不变。 */
    private fun alignHorizontal(
        rect: PipRect,
        edge: SnapEdge,
        screenWidth: Double,
    ): PipRect {
        val margin = PipPositionPolicy.MIN_VISIBLE_MARGIN_PX
        return when (edge) {
            SnapEdge.LEFT -> rect.copy(left = margin)
            SnapEdge.RIGHT -> rect.copy(left = screenWidth - margin - rect.width)
            else -> rect
        }
    }

    /** 纵向对齐：上贴上边距 / 下贴下边距；横向坐标保持不变。 */
    private fun alignVertical(
        rect: PipRect,
        edge: SnapEdge,
        screenHeight: Double,
    ): PipRect {
        val margin = PipPositionPolicy.MIN_VISIBLE_MARGIN_PX
        return when (edge) {
            SnapEdge.TOP -> rect.copy(top = margin)
            SnapEdge.BOTTOM -> rect.copy(top = screenHeight - margin - rect.height)
            else -> rect
        }
    }

    /** 吸附裁决内部结果：目标边 + 对齐后矩形；仅在机器私有面传递。 */
    private data class SnappedTarget(
        val edge: SnapEdge,
        val rect: PipRect,
    )
}

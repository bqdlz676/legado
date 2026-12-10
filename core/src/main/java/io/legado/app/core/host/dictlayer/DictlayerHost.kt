package io.legado.app.core.host.dictlayer

/**
 * 取词浮层定位宿主（纯 JVM，无渲染、无 IO、无系统时钟、无协程）。
 *
 * 定位口径：
 * - 水平：浮层中心对齐选中区水平中心；左缘先按「中心 − 半宽」取值，再夹进
 *   `[0, screenWidth − panelWidth]`；浮层宽于屏面时左缘贴 0。
 * - 垂直：默认朝下，上缘 = 选中下缘 + [GAP]；下方容纳不下整层则翻转到上方，
 *   下缘 = 选中上缘 − [GAP]，并把上缘夹进 `[0, screenHeight − panelHeight]`。
 * - 空间双侧不足时仍按上方优先落位，坐标贴边，标记降级；非法尺寸与越界矩形
 *   直接进 Failed 态，锚点归零位，不做兜底猜测。
 */
class DictlayerHost {

    private val recorder = DictlayerStatsRecorder()

    private var initialized = false
    private var anchorXClamped: Boolean = false
    private var anchorYClamped: Boolean = false
    private var last: LayerPlacement = LayerPlacement(
        anchor = LayerAnchor(0, 0, LayerOrientation.Below, false),
        mark = LayerMark.OK,
        reason = "",
    )

    /**
     * 投递一个定位事件，返回迁移回执。
     * 为什么事件收口在这一个入口：校验、水平居中夹边与上下翻转只此一处改内部锚点，
     * 外部不就地改坐标，保证 Ready/Degraded/Empty/Failed 四态与朝向判定口径一致。
     */
    fun accept(event: LayerEvent): LayerPlacement = when (event) {
        is LayerEvent.Place -> place(
            event.rect,
            event.screenWidth,
            event.screenHeight,
            event.panelWidth,
            event.panelHeight,
        )
        is LayerEvent.Reset -> onReset()
    }

    /**
     * 按选中矩形与屏面、浮层尺寸计算锚点；非法输入返回 INVALID 回执，锚点归零。
     */
    fun place(
        rect: SelRect,
        screenWidth: Int,
        screenHeight: Int,
        panelWidth: Int,
        panelHeight: Int,
    ): LayerPlacement {
        recorder.recordPlacement()
        val invalidReason = validate(rect, screenWidth, screenHeight, panelWidth, panelHeight)
        if (invalidReason.isNotEmpty()) {
            recorder.recordInvalid()
            initialized = true
            last = LayerPlacement(
                anchor = LayerAnchor(0, 0, LayerOrientation.Below, false),
                mark = LayerMark.INVALID,
                reason = invalidReason,
            )
            return last
        }
        val anchor = computeAnchor(rect, screenWidth, screenHeight, panelWidth, panelHeight)
        if (anchorXClamped || anchorYClamped) {
            recorder.recordClamped()
        }
        val mark = when {
            anchor.flipped -> LayerMark.FLIPPED
            anchorXClamped || anchorYClamped -> LayerMark.CLAMPED
            else -> LayerMark.OK
        }
        initialized = true
        last = LayerPlacement(anchor = anchor, mark = mark, reason = "")
        return last
    }

    /** 当前定位只读回执。 */
    fun state(): LayerPlacement = last

    /** 当前宿主显式状态。 */
    fun stage(): LayerStage = when {
        !initialized -> LayerStage.Empty
        last.mark == LayerMark.INVALID -> LayerStage.Failed
        last.anchor.flipped || anchorXClamped || anchorYClamped -> LayerStage.Degraded
        else -> LayerStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DictlayerStats = recorder.snapshot()

    private fun onReset(): LayerPlacement {
        initialized = false
        anchorXClamped = false
        anchorYClamped = false
        last = LayerPlacement(
            anchor = LayerAnchor(0, 0, LayerOrientation.Below, false),
            mark = LayerMark.OK,
            reason = "",
        )
        return last
    }

    private fun validate(
        rect: SelRect,
        screenWidth: Int,
        screenHeight: Int,
        panelWidth: Int,
        panelHeight: Int,
    ): String {
        if (screenWidth <= 0) return "screen width non-positive"
        if (screenHeight <= 0) return "screen height non-positive"
        if (panelWidth <= 0) return "panel width non-positive"
        if (panelHeight <= 0) return "panel height non-positive"
        if (rect.left < 0 || rect.top < 0) return "rect origin out of screen"
        if (rect.right < rect.left || rect.bottom < rect.top) return "rect inverted"
        if (rect.right > screenWidth || rect.bottom > screenHeight) return "rect out of screen"
        return ""
    }

    private fun computeAnchor(
        rect: SelRect,
        screenWidth: Int,
        screenHeight: Int,
        panelWidth: Int,
        panelHeight: Int,
    ): LayerAnchor {
        val centerX = (rect.left + rect.right) / 2
        val rawX = centerX - panelWidth / 2
        val maxX = (screenWidth - panelWidth).coerceAtLeast(0)
        val x = rawX.coerceIn(0, maxX)
        anchorXClamped = x != rawX

        val belowY = rect.bottom + GAP
        val belowFits = belowY + panelHeight <= screenHeight
        if (belowFits) {
            recorder.recordBelow()
            val maxY = (screenHeight - panelHeight).coerceAtLeast(0)
            val y = belowY.coerceIn(0, maxY)
            anchorYClamped = y != belowY
            return LayerAnchor(x = x, y = y, orientation = LayerOrientation.Below, flipped = false)
        }
        recorder.recordFlip()
        recorder.recordAbove()
        val rawAboveY = rect.top - GAP - panelHeight
        val maxY = (screenHeight - panelHeight).coerceAtLeast(0)
        val y = rawAboveY.coerceIn(0, maxY)
        anchorYClamped = y != rawAboveY
        return LayerAnchor(x = x, y = y, orientation = LayerOrientation.Above, flipped = true)
    }

    private companion object {
        /** 浮层与选中区之间的竖向间隔（整数像素）。 */
        const val GAP = 8
    }
}

package io.legado.app.ui.association

import kotlin.math.abs
import kotlin.math.min

/**
 * 关系图视口 · 缩放平移纯函数策略（无状态、无平台依赖，JVM 单测可直调）。
 *
 * 为什么存在：[ZoomPanState] 只钉出口形状与阈值；本件把可迁移规则收成一组纯函数——
 * 倍率区间校验、焦点锚定反算、内容边界钳制与方向标记、内容居中小、捏合结束档位吸附、
 * 同输入幂等。函数不改入参、不持可变字段，调用方拿到新帧后丢弃旧帧。
 *
 * 边界口径：倍率越界与尺寸非法一律返回 [ZoomPanState.Rejected]，不静默改写输入；
 * 钳制命中的边写入 [PanEdge] 集合，不在函数内部吞方向。
 */
object ZoomPanPolicy {

    // ─────────────────────────── 公开入口 ───────────────────────────

    /**
     * 适配全图：按短边等比把内容收进屏幕；内容小于屏幕时按基准倍率 1.0 居中，不产生平移偏移。
     *
     * @return [ZoomPanState.Fit]；尺寸非法时返回 [ZoomPanState.Rejected]（[ZoomPanRejectReason.CONTENT_SIZE_INVALID]）。
     */
    fun fit(content: ViewportSize, screen: ViewportSize): ZoomPanState {
        invalidSize(content, screen)?.let { return it }

        val rawFit = min(screen.width / content.width, screen.height / content.height)
        val scale = clampLayoutScale(min(rawFit, 1.0))
        val frame = centerFrame(content, screen, scale)
        return ZoomPanState.Fit(frame)
    }

    /**
     * 焦点缩放：以屏幕坐标 ([focusX], [focusY]) 为锚迁移到 [targetScale]，锚点下的内容点保持不动。
     *
     * 锚定反算：先由旧帧反算锚点下内容坐标，再按新倍率回推平移量，保证同一内容点仍落在锚点。
     *
     * @return 迁移后的 [ZoomPanState.Zoomed] / [ZoomPanState.AtBoundary]；当前已拒绝则原样返回；
     *         倍率越界或非有限返回 [ZoomPanState.Rejected]（[ZoomPanRejectReason.SCALE_OUT_OF_RANGE]）。
     */
    fun zoom(
        current: ZoomPanState,
        focusX: Double,
        focusY: Double,
        targetScale: Double,
    ): ZoomPanState {
        val frame = frameOf(current) ?: return current
        rejectScale(targetScale)?.let { return it }

        val anchored = anchorFrame(frame, focusX, focusY, targetScale)
        return settle(anchored)
    }

    /**
     * 平移：在当前帧上叠加位移 ([dx], [dy])，超出内容边界时钳到边界并显式标记贴边方向。
     *
     * @return 未贴边返回 [ZoomPanState.Zoomed]；贴边返回 [ZoomPanState.AtBoundary]；当前已拒绝则原样返回。
     */
    fun pan(current: ZoomPanState, dx: Double, dy: Double): ZoomPanState {
        val frame = frameOf(current) ?: return current

        val raw = frame.copy(offsetX = frame.offsetX + dx, offsetY = frame.offsetY + dy)
        return settle(raw)
    }

    /**
     * 捏合开始：冻结当前帧进入 [ZoomPanState.Pinching]；当前已拒绝则原样返回。
     */
    fun pinchStart(current: ZoomPanState): ZoomPanState {
        val frame = frameOf(current) ?: return current
        return ZoomPanState.Pinching(frame)
    }

    /**
     * 捏合更新：双指过程中以 ([focusX], [focusY]) 为锚更新到 [scale]，结果仍留在捏合态。
     *
     * @return [ZoomPanState.Pinching]；倍率越界返回 [ZoomPanState.Rejected]；当前已拒绝则原样返回。
     */
    fun pinchUpdate(
        current: ZoomPanState,
        focusX: Double,
        focusY: Double,
        scale: Double,
    ): ZoomPanState {
        val frame = frameOf(current) ?: return current
        rejectScale(scale)?.let { return it }

        val anchored = anchorFrame(frame, focusX, focusY, scale)
        val clamped = clampFrame(anchored)
        return ZoomPanState.Pinching(clamped.frame)
    }

    /**
     * 捏合结束：抬手，当前倍率吸附到最近一档（[ZoomPanLimits.SNAP_LEVELS]），以屏幕中心为锚落位。
     *
     * @return 吸附后的 [ZoomPanState.Zoomed] / [ZoomPanState.AtBoundary]；当前已拒绝则原样返回。
     */
    fun pinchEnd(current: ZoomPanState): ZoomPanState {
        val frame = frameOf(current) ?: return current

        val snapped = snapScale(frame.scale)
        val focusX = frame.screen.width / 2.0
        val focusY = frame.screen.height / 2.0
        val anchored = anchorFrame(frame, focusX, focusY, snapped)
        return settle(anchored)
    }

    /**
     * 档位吸附：返回与 [scale] 距离最近的吸附档；距多档等近时取较低档（保守放大）。
     */
    fun snapScale(scale: Double): Double {
        var best = ZoomPanLimits.SNAP_LEVELS.first()
        var bestGap = abs(scale - best)
        for (level in ZoomPanLimits.SNAP_LEVELS) {
            val gap = abs(scale - level)
            if (gap < bestGap - ZoomPanLimits.BOUND_EPS) {
                best = level
                bestGap = gap
            }
        }
        return best
    }

    // ─────────────────────────── 私有规则 ───────────────────────────

    /** 取出各帧态携带的视口帧；拒绝态无帧可迁，返回 null 由调用方原样保留。 */
    private fun frameOf(state: ZoomPanState): ViewportFrame? = when (state) {
        is ZoomPanState.Fit -> state.frame
        is ZoomPanState.Zoomed -> state.frame
        is ZoomPanState.AtBoundary -> state.frame
        is ZoomPanState.Pinching -> state.frame
        is ZoomPanState.Rejected -> null
    }

    /** 尺寸校验：内容与屏幕都必须为正有限；任一非法即返回拒绝，不进适配与缩放。 */
    private fun invalidSize(content: ViewportSize, screen: ViewportSize): ZoomPanState.Rejected? {
        if (!content.isValid() || !screen.isValid()) {
            return ZoomPanState.Rejected(
                reason = ZoomPanRejectReason.CONTENT_SIZE_INVALID,
                detail = "内容尺寸 ${content.width}×${content.height} 或屏幕尺寸 " +
                    "${screen.width}×${screen.height} 非正有限，无图可放。",
            )
        }
        return null
    }

    /** 倍率校验：非有限或落在 [MIN, MAX] 之外即拒绝；不静默钳改到边界值。 */
    private fun rejectScale(scale: Double): ZoomPanState.Rejected? {
        if (!scale.isFinite() || scale < ZoomPanLimits.MIN_SCALE || scale > ZoomPanLimits.MAX_SCALE) {
            return ZoomPanState.Rejected(
                reason = ZoomPanRejectReason.SCALE_OUT_OF_RANGE,
                detail = "目标倍率 $scale 超出区间 " +
                    "[${ZoomPanLimits.MIN_SCALE}..${ZoomPanLimits.MAX_SCALE}]，未静默改写。",
            )
        }
        return null
    }

    /** 布局倍率归一：适配全图这类系统默认倍率允许收进硬区间，与用户手势越界拒绝口径分开。 */
    private fun clampLayoutScale(scale: Double): Double =
        scale.coerceIn(ZoomPanLimits.MIN_SCALE, ZoomPanLimits.MAX_SCALE)

    /** 内容小于等于屏幕宽高时按几何中心生成居中帧；偏移为居中量，不产生拖拽平移。 */
    private fun centerFrame(content: ViewportSize, screen: ViewportSize, scale: Double): ViewportFrame {
        val visibleW = content.width * scale
        val visibleH = content.height * scale
        return ViewportFrame(
            scale = scale,
            offsetX = (screen.width - visibleW) / 2.0,
            offsetY = (screen.height - visibleH) / 2.0,
            content = content,
            screen = screen,
        )
    }

    /**
     * 焦点锚定反算：锚点下内容坐标在新旧倍率下保持同一位置。
     *
     * 内容坐标 = (锚点屏幕坐标 − 旧偏移) / 旧倍率；新偏移 = 锚点屏幕坐标 − 内容坐标 × 新倍率。
     */
    private fun anchorFrame(
        frame: ViewportFrame,
        focusX: Double,
        focusY: Double,
        newScale: Double,
    ): ViewportFrame {
        val contentX = (focusX - frame.offsetX) / frame.scale
        val contentY = (focusY - frame.offsetY) / frame.scale
        return frame.copy(
            scale = newScale,
            offsetX = focusX - contentX * newScale,
            offsetY = focusY - contentY * newScale,
        )
    }

    /** 钳制结果：钳后帧 + 命中的贴边方向集合；未命中边集合为空。 */
    private data class Clamped(val frame: ViewportFrame, val edges: Set<PanEdge>)

    /**
     * 平移边界钳制：可视宽 ≤ 屏幕宽时水平居中且不标水平边；否则偏移钳在 [screenW − visibleW, 0]，
     * 命中上界记 [PanEdge.LEFT]，命中下界记 [PanEdge.RIGHT]；垂直方向同理记 TOP / BOTTOM。
     */
    private fun clampFrame(frame: ViewportFrame): Clamped {
        val edges = mutableSetOf<PanEdge>()
        var offsetX = frame.offsetX
        var offsetY = frame.offsetY

        if (frame.visibleWidth <= frame.screen.width + ZoomPanLimits.BOUND_EPS) {
            offsetX = (frame.screen.width - frame.visibleWidth) / 2.0
        } else {
            val lowerX = frame.screen.width - frame.visibleWidth
            offsetX = frame.offsetX.coerceIn(lowerX, 0.0)
            if (offsetX >= -ZoomPanLimits.BOUND_EPS) edges += PanEdge.LEFT
            if (offsetX <= lowerX + ZoomPanLimits.BOUND_EPS) edges += PanEdge.RIGHT
        }

        if (frame.visibleHeight <= frame.screen.height + ZoomPanLimits.BOUND_EPS) {
            offsetY = (frame.screen.height - frame.visibleHeight) / 2.0
        } else {
            val lowerY = frame.screen.height - frame.visibleHeight
            offsetY = frame.offsetY.coerceIn(lowerY, 0.0)
            if (offsetY >= -ZoomPanLimits.BOUND_EPS) edges += PanEdge.TOP
            if (offsetY <= lowerY + ZoomPanLimits.BOUND_EPS) edges += PanEdge.BOTTOM
        }

        return Clamped(frame.copy(offsetX = offsetX, offsetY = offsetY), edges)
    }

    /** 钳制后按是否贴边落态：无贴边走已缩放，有贴边走触边界。 */
    private fun settle(frame: ViewportFrame): ZoomPanState {
        val clamped = clampFrame(frame)
        return if (clamped.edges.isEmpty()) {
            ZoomPanState.Zoomed(clamped.frame)
        } else {
            ZoomPanState.AtBoundary(clamped.frame, clamped.edges)
        }
    }
}

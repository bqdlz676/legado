package io.legado.app.ui.main

/**
 * 抽屉拖拽开合判定归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（与状态件 [DrawerDragState] 配套）：
 *  - 换算：松手位移按抽屉宽归一到开合占比；位移先夹到 [−width, width] 并以
 *    [DrawerClampReport] 回报方向，禁静默夹取；
 *  - 判定：收起态下拉开占比 ≥ [thresholdRatio]，或同向速度 > [flickVelocityPxPerSec]
 *    → 展开；展开态下推回占比 ≥ 阈值，或反向速度 < −速度阈值 → 收起；否则回弹原相位；
 *  - 方向反转：速度符号与位移符号相反（同向零速度除外）→ 显式拒绝，不按速度加成收口；
 *  - 拒绝：抽屉宽非正、位移为零、标量越界、同手势重复提交、无在拖手势、非有限值，
 *    各落封闭拒绝分支，不抛裸异常、不返回 `null`、不静默降级；
 *  - 确定性：同输入两次归约逐字段一致；无 IO、无时钟、无随机、不依赖集合遍历序与
 *    hash 序，入参不改写。
 */
object DrawerDragJudger {

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * @param thresholdRatio 开合判定阈值占比，必须落在 (0, 1) 开区间
     * @param flickVelocityPxPerSec 速度加成阈值（px/s，同向超过即甩动达标），必须 ≥ 0
     */
    fun reduce(
        state: DrawerDragState,
        event: DrawerDragEvent,
        thresholdRatio: Float = DrawerDragState.DEFAULT_OPEN_THRESHOLD_RATIO,
        flickVelocityPxPerSec: Float = DrawerDragState.DEFAULT_FLICK_VELOCITY_PX_PER_SEC,
    ): DrawerDragState = when (event) {
        is DrawerDragEvent.DragStart ->
            start(state, event, thresholdRatio, flickVelocityPxPerSec)
        is DrawerDragEvent.DragUpdate ->
            update(state, event, thresholdRatio, flickVelocityPxPerSec)
        is DrawerDragEvent.DragRelease ->
            release(state, event, thresholdRatio, flickVelocityPxPerSec)
        DrawerDragEvent.DragCancel ->
            DrawerDragState.Idle(currentPhase(state))
    }

    /**
     * 顺序归约一串事件：被拒绝的事件按规则落拒绝态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(
        initial: DrawerDragState,
        events: List<DrawerDragEvent>,
        thresholdRatio: Float = DrawerDragState.DEFAULT_OPEN_THRESHOLD_RATIO,
        flickVelocityPxPerSec: Float = DrawerDragState.DEFAULT_FLICK_VELOCITY_PX_PER_SEC,
    ): DrawerDragState {
        var current = initial
        for (event in events) {
            current = reduce(current, event, thresholdRatio, flickVelocityPxPerSec)
        }
        return current
    }

    /** 按下：先校验标量、抽屉宽与手势重复，通过后进拖拽中态。 */
    private fun start(
        state: DrawerDragState,
        event: DrawerDragEvent.DragStart,
        thresholdRatio: Float,
        flickVelocityPxPerSec: Float,
    ): DrawerDragState {
        validateScalars(thresholdRatio, flickVelocityPxPerSec, state)?.let { return it }
        if (!event.drawerWidthPx.isFinite()) {
            return reject(DrawerRejectReason.VALUE_NOT_FINITE, state)
        }
        if (event.drawerWidthPx <= 0f) {
            return reject(DrawerRejectReason.WIDTH_NOT_POSITIVE, state)
        }
        if (state is DrawerDragState.Dragging) {
            return reject(DrawerRejectReason.DUPLICATE_GESTURE, state)
        }
        return DrawerDragState.Dragging(
            phase = currentPhase(state),
            gestureId = event.gestureId,
            drawerWidthPx = event.drawerWidthPx,
            displacementPx = 0f,
            velocityPxPerSec = 0f,
        )
    }

    /**
     * 滑动更新：校验在拖手势、标识一致与自洽性后，刷新拖拽中位移与速度；不落开合结论。
     */
    private fun update(
        state: DrawerDragState,
        event: DrawerDragEvent.DragUpdate,
        thresholdRatio: Float,
        flickVelocityPxPerSec: Float,
    ): DrawerDragState {
        validateScalars(thresholdRatio, flickVelocityPxPerSec, state)?.let { return it }
        val dragging = activeDragging(state) ?: return reject(
            DrawerRejectReason.GESTURE_NOT_ACTIVE,
            state,
        )
        if (event.gestureId != dragging.gestureId) {
            return reject(DrawerRejectReason.DUPLICATE_GESTURE, state)
        }
        if (!event.displacementPx.isFinite() || !event.velocityPxPerSec.isFinite()) {
            return reject(DrawerRejectReason.VALUE_NOT_FINITE, state)
        }
        if (event.displacementPx == 0f) {
            return reject(DrawerRejectReason.DISPLACEMENT_ZERO, state)
        }
        if (opposes(event.displacementPx, event.velocityPxPerSec)) {
            return reject(DrawerRejectReason.VELOCITY_OPPOSES_DISPLACEMENT, state)
        }
        val clamp = clampDisplacement(event.displacementPx, dragging.drawerWidthPx)
        return dragging.copy(
            displacementPx = clamp.clamped,
            velocityPxPerSec = event.velocityPxPerSec,
        )
    }

    /**
     * 松手判定：校验 → 夹取位移并回报 → 按原相位算方向占比 → 占比过阈值或同向甩动
     * 达标则收口展开 / 收起，否则回弹原相位。
     */
    private fun release(
        state: DrawerDragState,
        event: DrawerDragEvent.DragRelease,
        thresholdRatio: Float,
        flickVelocityPxPerSec: Float,
    ): DrawerDragState {
        validateScalars(thresholdRatio, flickVelocityPxPerSec, state)?.let { return it }
        val dragging = activeDragging(state) ?: return reject(
            DrawerRejectReason.GESTURE_NOT_ACTIVE,
            state,
        )
        if (event.gestureId != dragging.gestureId) {
            return reject(DrawerRejectReason.DUPLICATE_GESTURE, state)
        }
        if (!event.displacementPx.isFinite() || !event.velocityPxPerSec.isFinite()) {
            return reject(DrawerRejectReason.VALUE_NOT_FINITE, state)
        }
        if (event.displacementPx == 0f) {
            return reject(DrawerRejectReason.DISPLACEMENT_ZERO, state)
        }
        if (opposes(event.displacementPx, event.velocityPxPerSec)) {
            return reject(DrawerRejectReason.VELOCITY_OPPOSES_DISPLACEMENT, state)
        }
        val clamp = clampDisplacement(event.displacementPx, dragging.drawerWidthPx)
        val fraction = fractionOf(dragging.phase, clamp.clamped, dragging.drawerWidthPx)
        val byDrag = fraction >= thresholdRatio
        val byFlick = when (dragging.phase) {
            DrawerPhase.CLOSED -> event.velocityPxPerSec > flickVelocityPxPerSec
            DrawerPhase.OPEN -> event.velocityPxPerSec < -flickVelocityPxPerSec
        }
        val decision = when {
            dragging.phase == DrawerPhase.CLOSED && (byDrag || byFlick) ->
                DrawerDecision.OPEN
            dragging.phase == DrawerPhase.OPEN && (byDrag || byFlick) ->
                DrawerDecision.CLOSE
            else -> DrawerDecision.SPRING_BACK
        }
        val phaseAfter = when (decision) {
            DrawerDecision.OPEN -> DrawerPhase.OPEN
            DrawerDecision.CLOSE -> DrawerPhase.CLOSED
            DrawerDecision.SPRING_BACK -> dragging.phase
        }
        return DrawerDragState.Resolved(
            decision = decision,
            phaseAfter = phaseAfter,
            gestureId = dragging.gestureId,
            fraction = fraction,
            clamp = clamp,
        )
    }

    /**
     * 标量闸：阈值比例须为有限值且落在 (0, 1) 开区间；速度下限须为有限值且 ≥ 0。
     * 任一不过落 [DrawerRejectReason.THRESHOLD_RATIO_OUT_OF_RANGE]，不兜底成默认标量。
     */
    private fun validateScalars(
        thresholdRatio: Float,
        flickVelocityPxPerSec: Float,
        state: DrawerDragState,
    ): DrawerDragState.Rejected? {
        val ratioOk = thresholdRatio.isFinite() && thresholdRatio > 0f && thresholdRatio < 1f
        val velocityOk = flickVelocityPxPerSec.isFinite() && flickVelocityPxPerSec >= 0f
        if (!ratioOk || !velocityOk) {
            return reject(DrawerRejectReason.THRESHOLD_RATIO_OUT_OF_RANGE, state)
        }
        return null
    }

    /** 取在拖快照；非拖拽中态返回 null，交调用方落 [DrawerRejectReason.GESTURE_NOT_ACTIVE]。 */
    private fun activeDragging(state: DrawerDragState): DrawerDragState.Dragging? =
        state as? DrawerDragState.Dragging

    /** 速度方向是否与位移反向：两者同号或速度为零为自洽，异号即反向。 */
    private fun opposes(displacement: Float, velocity: Float): Boolean =
        (displacement > 0f && velocity < 0f) || (displacement < 0f && velocity > 0f)

    /** 按原相位算方向占比：收起态取拉开占比，展开态取推回占比；反方向记 0。 */
    private fun fractionOf(phase: DrawerPhase, clamped: Float, width: Float): Float =
        when (phase) {
            DrawerPhase.CLOSED -> clamped.coerceAtLeast(0f) / width
            DrawerPhase.OPEN -> (-clamped).coerceAtLeast(0f) / width
        }

    /** 位移夹取到 [−width, width]：越界原值原样留痕，方向随回报留痕。 */
    private fun clampDisplacement(
        displacement: Float,
        width: Float,
    ): DrawerClampReport = when {
        displacement > width ->
            DrawerClampReport(displacement, width, DrawerClampReason.ABOVE_WIDTH)
        displacement < -width ->
            DrawerClampReport(displacement, -width, DrawerClampReason.BELOW_NEGATIVE_WIDTH)
        else -> DrawerClampReport(displacement, displacement, DrawerClampReason.NONE)
    }

    /** 取当前相位：拒绝态回溯拒绝前快照，不把拒绝前位置当现役相位。 */
    private fun currentPhase(state: DrawerDragState): DrawerPhase = when (state) {
        is DrawerDragState.Idle -> state.phase
        is DrawerDragState.Dragging -> state.phase
        is DrawerDragState.Resolved -> state.phaseAfter
        is DrawerDragState.Rejected -> currentPhase(state.stateBefore)
    }

    /** 拒绝态构造：原因码 + 拒绝前快照原样保留。 */
    private fun reject(
        reason: DrawerRejectReason,
        stateBefore: DrawerDragState,
    ): DrawerDragState.Rejected = DrawerDragState.Rejected(reason, stateBefore)
}

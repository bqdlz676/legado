package io.legado.app.core.ink

import kotlin.math.abs

/**
 * 双指缩放边界纯函数裁决器（core 侧纯 JVM，零视觉依赖）。
 *
 * 〔干什么〕承接 [ZoomBoundState] 的封闭类型：按固定校验序对一步捏合 / 平移做裁决——
 * 配置闸 → 当前因子闸 → 倍率闸 → 锚点闸 → 因子夹取 → 锚点保持换算 → 平移闸；任一闸未过即落
 * 对应 sealed 拒绝分支，非法原值随结论回显，不静默夹取、不裸抛、不留空白态。几何换算只引
 * `kotlin.math`，不引外部几何库；不持有可变成员、不读系统时钟。
 *
 * 〔校验序〕拒绝分支顺序固定，便于 B 段接线按序留痕；同一份输入逐次复现同一结论。
 * core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */
object ZoomBoundFitter {

    /**
     * 配置闸：上下限倒挂或档位非法落 [ZoomBoundResult.Rejected.ConfigInverted]。
     *
     * 合法口径：minZoom / maxZoom / maxPan / maxCoordinate 有限且 > 0；anchorMargin 有限
     * 且 ≥ 0；minZoom ≤ maxZoom。
     */
    fun checkConfig(config: ZoomBoundConfig): ZoomBoundResult.Rejected.ConfigInverted? {
        val boundsOk = config.minZoom.isFinite() && config.maxZoom.isFinite() &&
            config.minZoom > 0f && config.maxZoom > 0f && config.minZoom <= config.maxZoom
        val othersOk = config.maxPan.isFinite() && config.maxPan > 0f &&
            config.anchorMargin.isFinite() && config.anchorMargin >= 0f &&
            config.maxCoordinate.isFinite() && config.maxCoordinate > 0f
        if (!boundsOk || !othersOk) {
            return ZoomBoundResult.Rejected.ConfigInverted(config.minZoom, config.maxZoom)
        }
        return null
    }

    /** 当前因子闸：非有限或 ≤ 0 落 [ZoomBoundResult.Rejected.ZoomFactorNonPositive]。 */
    fun checkZoom(zoom: Float): ZoomBoundResult.Rejected.ZoomFactorNonPositive? {
        if (!zoom.isFinite() || zoom <= 0f) {
            return ZoomBoundResult.Rejected.ZoomFactorNonPositive(zoom)
        }
        return null
    }

    /**
     * 倍率闸：倍率非有限 / ≤ 0，或越出 [1/MAX_STEP_RATIO, MAX_STEP_RATIO] 步长档，
     * 落 [ZoomBoundResult.Rejected.MultiplierOutOfRange]。
     */
    fun checkMultiplier(multiplier: Float): ZoomBoundResult.Rejected.MultiplierOutOfRange? {
        val ratio = ZoomBoundConfig.MAX_STEP_RATIO
        val lower = 1f / ratio
        if (!multiplier.isFinite() || multiplier <= 0f ||
            multiplier > ratio || multiplier < lower
        ) {
            return ZoomBoundResult.Rejected.MultiplierOutOfRange(multiplier, ratio)
        }
        return null
    }

    /**
     * 锚点闸：锚点 / 画布尺寸非有限，坐标越出 [0, maxCoordinate]，或落在
     * [margin, 画布尺寸 − margin] 闭区间之外，落 [ZoomBoundResult.Rejected.AnchorOutOfCanvas]。
     */
    fun checkAnchor(
        anchorX: Float,
        anchorY: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        config: ZoomBoundConfig,
    ): ZoomBoundResult.Rejected.AnchorOutOfCanvas? {
        val margin = config.anchorMargin
        val finiteOk = anchorX.isFinite() && anchorY.isFinite() &&
            canvasWidth.isFinite() && canvasHeight.isFinite() &&
            canvasWidth > 0f && canvasHeight > 0f
        if (!finiteOk) {
            return ZoomBoundResult.Rejected.AnchorOutOfCanvas(
                anchorX, anchorY, canvasWidth, canvasHeight, margin,
            )
        }
        val inCanvas = anchorX >= margin && anchorX <= canvasWidth - margin &&
            anchorY >= margin && anchorY <= canvasHeight - margin &&
            anchorX <= config.maxCoordinate && anchorY <= config.maxCoordinate
        if (!inCanvas) {
            return ZoomBoundResult.Rejected.AnchorOutOfCanvas(
                anchorX, anchorY, canvasWidth, canvasHeight, margin,
            )
        }
        return null
    }

    /** 平移闸：候选平移任一轴非有限或越出 ±maxPan，落 [ZoomBoundResult.Rejected.PanOutOfRange]。 */
    fun checkPan(
        panX: Float,
        panY: Float,
        maxPan: Float,
    ): ZoomBoundResult.Rejected.PanOutOfRange? {
        if (!panX.isFinite() || !panY.isFinite() ||
            abs(panX) > maxPan || abs(panY) > maxPan
        ) {
            return ZoomBoundResult.Rejected.PanOutOfRange(panX, panY, maxPan)
        }
        return null
    }

    /**
     * 因子夹取：目标因子压入 [minZoom, maxZoom] 闭区间，回带夹取方向与越界残余量。
     *
     * @return 生效因子、是否贴上 / 下限、残余量（越出边界的绝对值；未夹取为 0）。
     */
    fun clampZoom(
        target: Float,
        minZoom: Float,
        maxZoom: Float,
    ): ZoomClamp {
        val clampedUpper = target > maxZoom
        val clampedLower = target < minZoom
        val value = when {
            clampedUpper -> maxZoom
            clampedLower -> minZoom
            else -> target
        }
        val residual = when {
            clampedUpper -> target - maxZoom
            clampedLower -> minZoom - target
            else -> 0f
        }
        return ZoomClamp(value, clampedUpper, clampedLower, residual)
    }

    /** 因子夹取结果：生效值 + 方向标记 + 残余量。 */
    data class ZoomClamp(
        val value: Float,
        val clampedUpper: Boolean,
        val clampedLower: Boolean,
        val residual: Float,
    )

    /**
     * 锚点保持换算：捏合焦点在视口中保持不动。
     *
     * 视口坐标 v = 画布坐标 · z + 平移；锚点画布坐标 (ax, ay) 在旧因子下的视口坐标保持不变，
     * 故新平移 t′ = t − a · (z′ − z)。返回更新后的 (panX, panY)，不改动锚点本身。
     */
    fun keepAnchorPan(
        oldZoom: Float,
        newZoom: Float,
        anchorX: Float,
        anchorY: Float,
        oldPanX: Float,
        oldPanY: Float,
    ): Pair<Float, Float> {
        val factorDelta = newZoom - oldZoom
        return Pair(
            oldPanX - anchorX * factorDelta,
            oldPanY - anchorY * factorDelta,
        )
    }

    /**
     * 居中换算结果（sealed）：合法尺寸返回居中平移；尺寸非法落 [InvalidDimensions]，
     * 不静默给 0 平移兜底。
     */
    sealed interface ZoomCenter {

        /** 居中平移量：把画布几何中心对齐视口几何中心。 */
        data class Centered(val panX: Float, val panY: Float) : ZoomCenter

        /** 尺寸 / 因子非法：任一维度非有限、≤ 0，或缩放因子非正；原值回显。 */
        data class InvalidDimensions(
            val zoom: Float,
            val canvasWidth: Float,
            val canvasHeight: Float,
            val viewportWidth: Float,
            val viewportHeight: Float,
        ) : ZoomCenter
    }

    /**
     * 居中换算：给定因子下让画布居中所需平移量 t = (视口 − 画布 · z) / 2。
     *
     * 尺寸 / 因子任一非法落 [ZoomCenter.InvalidDimensions]；合法返回对称居中平移。
     */
    fun centerPan(
        zoom: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        viewportWidth: Float,
        viewportHeight: Float,
    ): ZoomCenter {
        val ok = zoom.isFinite() && zoom > 0f &&
            canvasWidth.isFinite() && canvasHeight.isFinite() &&
            canvasWidth > 0f && canvasHeight > 0f &&
            viewportWidth.isFinite() && viewportHeight.isFinite() &&
            viewportWidth > 0f && viewportHeight > 0f
        if (!ok) {
            return ZoomCenter.InvalidDimensions(
                zoom, canvasWidth, canvasHeight, viewportWidth, viewportHeight,
            )
        }
        return ZoomCenter.Centered(
            panX = (viewportWidth - canvasWidth * zoom) / 2f,
            panY = (viewportHeight - canvasHeight * zoom) / 2f,
        )
    }
}

/**
 * 缩放边界状态机迁移器：纯函数迁移，输入旧状态 + 事件 + 配置，输出新状态；不读时钟、不持可变态。
 */
object ZoomBoundMachine {

    /**
     * 初装：先过配置闸与当前因子闸；通过落空闲态，否则落阻塞态（拒绝原因随结论留痕）。
     */
    fun initial(
        snapshot: ZoomBoundSnapshot,
        config: ZoomBoundConfig = ZoomBoundConfig.Default,
    ): ZoomMachineState {
        checkConfigThenZoom(snapshot, config)?.let { return ZoomMachineState.Blocked(it) }
        return ZoomMachineState.Idle(snapshot)
    }

    /**
     * 按事件迁移：
     * - [ZoomBoundEvent.PinchStart]：进入活动态，顶压计数清零；
     * - [ZoomBoundEvent.PinchStep]：走完整捏合裁决序；
     * - [ZoomBoundEvent.PanStep]：只做平移闸；
     * - [ZoomBoundEvent.Release]：顶压方向与计数清零，回落空闲态；阻塞态保持阻塞。
     */
    fun transition(
        state: ZoomMachineState,
        event: ZoomBoundEvent,
        config: ZoomBoundConfig = ZoomBoundConfig.Default,
    ): ZoomMachineState = when (event) {
        is ZoomBoundEvent.PinchStart -> when (state) {
            is ZoomMachineState.Blocked -> state
            is ZoomMachineState.Idle -> ZoomMachineState.Active(state.snapshot, ZoomBoundHold.NONE, 0)
            is ZoomMachineState.Active -> ZoomMachineState.Active(state.snapshot, ZoomBoundHold.NONE, 0)
        }

        is ZoomBoundEvent.PinchStep -> when (state) {
            is ZoomMachineState.Blocked -> state
            is ZoomMachineState.Idle ->
                applyPinch(state.snapshot, event, config, ZoomBoundHold.NONE, 0)
            is ZoomMachineState.Active ->
                applyPinch(state.snapshot, event, config, state.hold, state.pressureCount)
        }

        is ZoomBoundEvent.PanStep -> when (state) {
            is ZoomMachineState.Blocked -> state
            is ZoomMachineState.Idle -> applyPan(state.snapshot, event, config)
            is ZoomMachineState.Active -> applyPan(state.snapshot, event, config)
        }

        ZoomBoundEvent.Release -> when (state) {
            is ZoomMachineState.Blocked -> state
            is ZoomMachineState.Idle -> ZoomMachineState.Idle(state.snapshot)
            is ZoomMachineState.Active -> ZoomMachineState.Idle(state.snapshot)
        }
    }

    /** 捏合步进裁决：固定序过闸后夹取、锚点保持换算、平移闸，回活动态或阻塞态。 */
    private fun applyPinch(
        snapshot: ZoomBoundSnapshot,
        step: ZoomBoundEvent.PinchStep,
        config: ZoomBoundConfig,
        previousHold: ZoomBoundHold,
        previousCount: Int,
    ): ZoomMachineState {
        val rejected = checkConfigThenZoom(snapshot, config)
            ?: ZoomBoundFitter.checkMultiplier(step.multiplier)
            ?: ZoomBoundFitter.checkAnchor(
                step.anchorX, step.anchorY,
                snapshot.canvasWidth, snapshot.canvasHeight, config,
            )
        rejected?.let { return ZoomMachineState.Blocked(it) }

        val clamp = ZoomBoundFitter.clampZoom(
            target = snapshot.zoom * step.multiplier,
            minZoom = config.minZoom,
            maxZoom = config.maxZoom,
        )
        val (keptX, keptY) = ZoomBoundFitter.keepAnchorPan(
            oldZoom = snapshot.zoom,
            newZoom = clamp.value,
            anchorX = step.anchorX,
            anchorY = step.anchorY,
            oldPanX = snapshot.panX,
            oldPanY = snapshot.panY,
        )
        val candidatePanX = keptX + step.panDeltaX
        val candidatePanY = keptY + step.panDeltaY
        ZoomBoundFitter.checkPan(candidatePanX, candidatePanY, config.maxPan)?.let {
            return ZoomMachineState.Blocked(it)
        }

        val hold = when {
            clamp.clampedUpper -> ZoomBoundHold.UPPER
            clamp.clampedLower -> ZoomBoundHold.LOWER
            else -> ZoomBoundHold.NONE
        }
        val pressure = when {
            hold == ZoomBoundHold.NONE -> 0
            previousHold == hold -> previousCount + 1
            else -> 1
        }
        val nextSnapshot = snapshot.copy(
            zoom = clamp.value,
            panX = candidatePanX,
            panY = candidatePanY,
            anchorX = step.anchorX,
            anchorY = step.anchorY,
        )
        return ZoomMachineState.Active(
            snapshot = nextSnapshot,
            hold = hold,
            pressureCount = pressure,
        )
    }

    /** 平移步进裁决：配置 / 因子闸过后只校平移量，不改因子与锚点。 */
    private fun applyPan(
        snapshot: ZoomBoundSnapshot,
        step: ZoomBoundEvent.PanStep,
        config: ZoomBoundConfig,
    ): ZoomMachineState {
        checkConfigThenZoom(snapshot, config)?.let { return ZoomMachineState.Blocked(it) }
        val candidatePanX = snapshot.panX + step.deltaX
        val candidatePanY = snapshot.panY + step.deltaY
        ZoomBoundFitter.checkPan(candidatePanX, candidatePanY, config.maxPan)?.let {
            return ZoomMachineState.Blocked(it)
        }
        return ZoomMachineState.Active(
            snapshot = snapshot.copy(panX = candidatePanX, panY = candidatePanY),
            hold = ZoomBoundHold.NONE,
            pressureCount = 0,
        )
    }

    /** 公共前置闸：配置闸 → 当前因子闸；任一未过返回对应拒绝分支。 */
    private fun checkConfigThenZoom(
        snapshot: ZoomBoundSnapshot,
        config: ZoomBoundConfig,
    ): ZoomBoundResult.Rejected? =
        ZoomBoundFitter.checkConfig(config)
            ?: ZoomBoundFitter.checkZoom(snapshot.zoom)

    private fun ZoomMachineState.hold(): ZoomBoundHold = when (this) {
        is ZoomMachineState.Active -> hold
        else -> ZoomBoundHold.NONE
    }

    private fun ZoomMachineState.pressure(): Int = when (this) {
        is ZoomMachineState.Active -> pressureCount
        else -> 0
    }
}

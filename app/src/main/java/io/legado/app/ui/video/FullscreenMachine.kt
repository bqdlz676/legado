package io.legado.app.ui.video

/**
 * 播放器全屏与横竖屏切换的纯函数裁决器（不接播放器实例、不碰 Activity / Window / 传感器类型）。
 *
 * 〔为什么需要本文件〕所有「态 × 事件 → 下一态 + 应执行动作」的裁决收口在 [reduce]：进全屏默认
 * 转横屏、退全屏回内嵌竖屏、锁定态忽略传感器仅放行显式按钮 / 手势、传感器反转在抑制窗口内不回切、
 * 同态请求返回稳态不重复切换、非法目标 / 组合显式拒绝、在途切换再次请求按规则抑制、同一输入幂等。
 * 接线层只翻译事件与执行 [FullscreenAction]，不得自改状态。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局；同一 `(state, event)` 多次归并必得同一结果。
 * 时间值由事件入参 `atMs` 注入，本件不读系统时钟。非法输入不抛异常，返回拒绝态 / [FullscreenAction.Rejected]。
 */
object FullscreenMachine {

    /** 初始态：内嵌竖屏、未锁定、尚无切换时间戳。 */
    fun initial(): FullscreenState =
        FullscreenState.Stable(
            screen = ScreenState.EMBEDDED_PORTRAIT,
            locked = false,
            lastChangeAtMs = 0L,
        )

    /**
     * 纯函数归并：当前态 + 事件 → 下一态与应执行动作。
     *
     * 非法组合返回 [FullscreenAction.Rejected]，[FullscreenResult.next] 保持入参原态；本函数不抛任何异常。
     */
    fun reduce(state: FullscreenState, event: FullscreenEvent): FullscreenResult = when (state) {
        is FullscreenState.Rejected -> onFrozen(state, event)
        is FullscreenState.Stable -> onStable(state, event)
        is FullscreenState.Transitioning -> onTransitioning(state, event)
        is FullscreenState.Suppressing -> onSuppressing(state, event)
    }

    /** 稳态：锁定 / 解锁单独裁决，其余布局请求走通用裁决。 */
    private fun onStable(state: FullscreenState.Stable, event: FullscreenEvent): FullscreenResult =
        when (event) {
            is FullscreenEvent.Lock -> onLock(state.screen, state.locked, state.lastChangeAtMs, event)
            is FullscreenEvent.Unlock -> onUnlock(state.screen, state.locked, state.lastChangeAtMs, event)
            else -> decide(state.screen, state.locked, state.lastChangeAtMs, event)
        }

    /** 在途切换：除落地完成通知外，其余请求一律按在途规则抑制，不重复起切。 */
    private fun onTransitioning(
        state: FullscreenState.Transitioning,
        event: FullscreenEvent,
    ): FullscreenResult {
        if (event is FullscreenEvent.TransitionComplete) {
            val settled = FullscreenState.Stable(
                screen = state.to,
                locked = state.locked,
                lastChangeAtMs = state.startedAtMs,
            )
            return FullscreenResult(settled, FullscreenAction.Keep)
        }
        val reason = SuppressReason.DuringTransition(state.from, state.to)
        return FullscreenResult(state, FullscreenAction.Suppressed(reason))
    }

    /** 抑制态：显式按钮 / 手势不被吞，直接裁决；传感器按窗口是否超时决定回切或继续抑制。 */
    private fun onSuppressing(
        state: FullscreenState.Suppressing,
        event: FullscreenEvent,
    ): FullscreenResult {
        if (event is FullscreenEvent.TransitionComplete) {
            return FullscreenResult(state, FullscreenAction.Keep)
        }
        if (event is FullscreenEvent.Lock) {
            return onLock(state.retained, state.locked, state.suppressedAtMs, event)
        }
        if (event is FullscreenEvent.Unlock) {
            return onUnlock(state.retained, state.locked, state.suppressedAtMs, event)
        }
        if (event.source == EventSource.SENSOR) {
            return onSuppressedSensor(state, event)
        }
        return decide(state.retained, state.locked, state.suppressedAtMs, event)
    }

    /** 冻结拒绝态：保留触发前布局，后续事件不再改变状态，直到接线层重新初始化。 */
    private fun onFrozen(
        state: FullscreenState.Rejected,
        event: FullscreenEvent,
    ): FullscreenResult {
        if (event is FullscreenEvent.TransitionComplete) {
            return FullscreenResult(state, FullscreenAction.Keep)
        }
        return FullscreenResult(state, FullscreenAction.Rejected(state.reason))
    }

    /** 通用布局裁决：进入 / 退出全屏、朝向切换、直接布局请求，含锁定忽略与抖动抑制。 */
    private fun decide(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
        event: FullscreenEvent,
    ): FullscreenResult = when (event) {
        is FullscreenEvent.EnterFullscreen -> onEnterFullscreen(current, locked, event)
        is FullscreenEvent.ExitFullscreen -> onExitFullscreen(current, locked, event)
        is FullscreenEvent.Orient -> onOrient(current, locked, baselineMs, event)
        is FullscreenEvent.RequestLayout -> onRequestLayout(current, locked, baselineMs, event)
        is FullscreenEvent.Lock,
        is FullscreenEvent.Unlock,
        is FullscreenEvent.TransitionComplete -> FullscreenResult(
            FullscreenState.Stable(current, locked, baselineMs),
            FullscreenAction.Keep,
        )
    }

    /** 进入全屏：已在全屏则同态保持；默认目标全屏横屏。 */
    private fun onEnterFullscreen(
        current: ScreenState,
        locked: Boolean,
        event: FullscreenEvent.EnterFullscreen,
    ): FullscreenResult {
        if (current.isFullscreen) {
            return keep(current, locked, event.atMs)
        }
        val target = FullscreenPolicy.DEFAULT_ENTER_FULLSCREEN
        return transition(current, target, event.source, event.atMs, locked)
    }

    /** 退出全屏：已在内嵌则同态保持；默认回落内嵌竖屏。 */
    private fun onExitFullscreen(
        current: ScreenState,
        locked: Boolean,
        event: FullscreenEvent.ExitFullscreen,
    ): FullscreenResult {
        if (current.isEmbedded) {
            return keep(current, locked, event.atMs)
        }
        val target = FullscreenPolicy.DEFAULT_EXIT_FULLSCREEN
        return transition(current, target, event.source, event.atMs, locked)
    }

    /** 朝向切换：锁定态忽略传感器；同朝向幂等；传感器反向在窗口内进抑制态。 */
    private fun onOrient(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
        event: FullscreenEvent.Orient,
    ): FullscreenResult {
        if (locked && event.source == EventSource.SENSOR) {
            val reason = SuppressReason.LockedSensorIgnored("锁定态忽略传感器朝向事件")
            return FullscreenResult(
                FullscreenState.Stable(current, locked, baselineMs),
                FullscreenAction.Suppressed(reason),
            )
        }
        val desired = current.withOrientation(event.orientation)
            ?: return rejectTarget(current, locked, "目标朝向无法映射到布局：$current")
        if (desired == current) {
            return keep(current, locked, baselineMs)
        }
        if (event.source == EventSource.SENSOR && isReverse(current, event.orientation)) {
            val elapsed = event.atMs - baselineMs
            if (elapsed > 0L && elapsed < FullscreenPolicy.JITTER_WINDOW_MS) {
                return suppressJitter(current, event.orientation, event.source, event.atMs, locked, elapsed)
            }
        }
        return transition(current, desired, event.source, event.atMs, locked)
    }

    /** 直接布局请求：标记位目标拒绝；维度组合校验；其余规则同朝向切换。 */
    private fun onRequestLayout(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
        event: FullscreenEvent.RequestLayout,
    ): FullscreenResult {
        if (event.requested == ScreenState.LOCKED_CURRENT) {
            return rejectTarget(current, locked, "禁止把锁定标记位作为布局目标")
        }
        if (event.requested == current) {
            return keep(current, locked, baselineMs)
        }
        val comboFault = validateCombo(current, event.requested)
        if (comboFault != null) {
            return rejectCombo(current, locked, comboFault)
        }
        if (locked && event.source == EventSource.SENSOR) {
            val reason = SuppressReason.LockedSensorIgnored("锁定态忽略传感器布局事件")
            return FullscreenResult(
                FullscreenState.Stable(current, locked, baselineMs),
                FullscreenAction.Suppressed(reason),
            )
        }
        val desired = event.requested
        if (event.source == EventSource.SENSOR && isReverse(current, desired.orientation)) {
            val elapsed = event.atMs - baselineMs
            if (elapsed > 0L && elapsed < FullscreenPolicy.JITTER_WINDOW_MS) {
                return suppressJitter(current, desired.orientation!!, event.source, event.atMs, locked, elapsed)
            }
        }
        return transition(current, desired, event.source, event.atMs, locked)
    }

    /** 锁定当前朝向；已锁定则幂等保持。 */
    private fun onLock(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
        event: FullscreenEvent.Lock,
    ): FullscreenResult {
        if (locked) {
            return keep(current, locked, baselineMs)
        }
        val next = FullscreenState.Stable(current, locked = true, lastChangeAtMs = baselineMs)
        return FullscreenResult(next, FullscreenAction.SetLocked(true))
    }

    /** 解除朝向锁定；未锁定则幂等保持。 */
    private fun onUnlock(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
        event: FullscreenEvent.Unlock,
    ): FullscreenResult {
        if (!locked) {
            return keep(current, locked, baselineMs)
        }
        val next = FullscreenState.Stable(current, locked = false, lastChangeAtMs = baselineMs)
        return FullscreenResult(next, FullscreenAction.SetLocked(false))
    }

    /** 抑制态下的传感器回调：窗口内继续抑制，超窗仍指反向则受理回切。 */
    private fun onSuppressedSensor(
        state: FullscreenState.Suppressing,
        event: FullscreenEvent,
    ): FullscreenResult {
        val orientation = when (event) {
            is FullscreenEvent.Orient -> event.orientation
            is FullscreenEvent.RequestLayout -> event.requested.orientation
            else -> null
        } ?: return FullscreenResult(state, FullscreenAction.Keep)
        val elapsed = event.atMs - state.suppressedAtMs
        if (orientation != state.pending) {
            return FullscreenResult(state, FullscreenAction.Keep)
        }
        if (elapsed < FullscreenPolicy.JITTER_WINDOW_MS) {
            val reason = SuppressReason.JitterReverse(elapsed, FullscreenPolicy.JITTER_WINDOW_MS)
            return FullscreenResult(state, FullscreenAction.Suppressed(reason))
        }
        val desired = state.retained.withOrientation(state.pending)
            ?: return rejectTarget(state.retained, state.locked, "抑制超窗后目标朝向无法映射")
        return transition(state.retained, desired, state.source, event.atMs, state.locked)
    }

    /** 组合校验：同维度换朝向、内嵌 ↔ 全屏跨维度均合法；无朝向的目标判非法组合。 */
    private fun validateCombo(
        current: ScreenState,
        requested: ScreenState,
    ): String? {
        if (requested.orientation == null) {
            return "目标态 $requested 无有效朝向，无法与 $current 构成合法组合"
        }
        val sameDimension = current.isFullscreen == requested.isFullscreen
        val crossDimension = current.isEmbedded && requested.isFullscreen ||
            current.isFullscreen && requested.isEmbedded
        return if (sameDimension || crossDimension) {
            null
        } else {
            "当前 $current 与目标 $requested 的全屏 / 内嵌维度无法构成合法进出"
        }
    }

    /** 是否为当前朝向的反向切换。 */
    private fun isReverse(current: ScreenState, target: Orientation?): Boolean {
        val currentOrientation = current.orientation ?: return false
        return target != null && currentOrientation != target
    }

    /** 受理一次切换：进入在途态，动作交给接线层落地目标布局。 */
    private fun transition(
        current: ScreenState,
        target: ScreenState,
        source: EventSource,
        atMs: Long,
        locked: Boolean,
    ): FullscreenResult {
        val next = FullscreenState.Transitioning(
            from = current,
            to = target,
            source = source,
            startedAtMs = atMs,
            locked = locked,
        )
        return FullscreenResult(next, FullscreenAction.ApplyLayout(target))
    }

    /** 同态保持：落回稳态，动作不变。 */
    private fun keep(
        current: ScreenState,
        locked: Boolean,
        baselineMs: Long,
    ): FullscreenResult = FullscreenResult(
        FullscreenState.Stable(current, locked, baselineMs),
        FullscreenAction.Keep,
    )

    /** 抖动抑制：保留当前布局，登记待回切朝向与抑制时刻。 */
    private fun suppressJitter(
        current: ScreenState,
        pending: Orientation,
        source: EventSource,
        atMs: Long,
        locked: Boolean,
        elapsedMs: Long,
    ): FullscreenResult {
        val next = FullscreenState.Suppressing(
            retained = current,
            pending = pending,
            suppressedAtMs = atMs,
            source = source,
            locked = locked,
        )
        val reason = SuppressReason.JitterReverse(elapsedMs, FullscreenPolicy.JITTER_WINDOW_MS)
        return FullscreenResult(next, FullscreenAction.Suppressed(reason))
    }

    /** 目标态非法拒绝：保留触发前布局与锁定标记。 */
    private fun rejectTarget(
        current: ScreenState,
        locked: Boolean,
        detail: String,
    ): FullscreenResult {
        val reason = FullscreenRejectReason.InvalidTarget(detail)
        val next = FullscreenState.Rejected(reason, current, locked)
        return FullscreenResult(next, FullscreenAction.Rejected(reason))
    }

    /** 维度组合非法拒绝：保留触发前布局与锁定标记。 */
    private fun rejectCombo(
        current: ScreenState,
        locked: Boolean,
        detail: String,
    ): FullscreenResult {
        val reason = FullscreenRejectReason.IllegalCombo(detail)
        val next = FullscreenState.Rejected(reason, current, locked)
        return FullscreenResult(next, FullscreenAction.Rejected(reason))
    }
}

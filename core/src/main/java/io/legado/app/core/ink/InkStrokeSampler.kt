package io.legado.app.core.ink

import kotlin.math.hypot

/**
 * 落墨轨迹采样纯函数裁决器（core 侧纯 JVM：只做点列准入、双阈值抽稀与速度派生笔宽，
 * 不引 Android / ui 类型，不抛检查异常，所有边界进 [StrokeState] sealed 分支）。
 *
 * 〔口径〕状态推进由 [transition] 完成：旧状态 + 事件 + 配置 → 新状态，同一入参逐次复现同一结果，
 * 不持有可变成员、不读系统时钟。抽稀两道独立闸门：间距小于 [StrokeConfig.minSpacing] 或时间间隔
 * 小于 [StrokeConfig.minIntervalMs] 的触点即丢弃；两道都达阈值才保留。笔宽按与上一保留点的速度
 * 反比给出，只算数值标量，不做绘制。
 *
 * 〔校验顺序〕配置闸 → 非有限值闸 → 压感区间闸 → 时间倒退闸 → 停顿超时闸 → 双阈值抽稀闸 →
 * 超点数闸 → 派生笔宽并入列。非法输入原值随失败 / 终端态回显，不静默夹取、不裸抛、不留空白态。
 */
object InkStrokeSampler {

    /**
     * 状态迁移入口：按事件把旧状态推进到下一封闭结论。
     *
     * @param state 当前状态；首传 [StrokeState.Idle]。
     * @param event 触发事件；起笔 / 移动 / 抬笔 / 超时四选一。
     * @param config 采样阈值与笔宽系数；非法配置落 [StrokeState.Failed] 的 [StrokeFailureReason.CONFIG_INVALID]。
     * @return 迁移后的 [StrokeState] 六分支之一；终端态收到无关事件原样返回，不二次包装。
     */
    fun transition(
        state: StrokeState,
        event: StrokeEvent,
        config: StrokeConfig = StrokeConfig.Default,
    ): StrokeState {
        if (!isConfigValid(config)) {
            return StrokeState.Failed(
                reason = StrokeFailureReason.CONFIG_INVALID,
                detail = "采样配置非法：间距 / 间隔 / 上限 / 笔宽 / 系数越界或非有限，原值未被采纳",
                retained = retainedOf(state),
            )
        }
        return when (event) {
            is StrokeEvent.Begin -> onBegin(state)
            is StrokeEvent.Move -> onMove(state, event, config)
            is StrokeEvent.Lift -> onLift(state)
            is StrokeEvent.Timeout -> onTimeout(state, event)
        }
    }

    // ---- 事件分支 ----

    /** 起笔：未开始态进入采样中；已在采 / 已收口 / 终端态原样返回，重复起笔不重置已采点列。 */
    private fun onBegin(state: StrokeState): StrokeState = when (state) {
        is StrokeState.Idle -> StrokeState.Sampling(emptyList())
        else -> state
    }

    /** 抬笔：采样中态收口为完成态；完成态重复抬笔幂等；未开始即抬笔落失败态；终端态原样返回。 */
    private fun onLift(state: StrokeState): StrokeState = when (state) {
        is StrokeState.Idle -> StrokeState.Failed(
            reason = StrokeFailureReason.NOT_STARTED,
            detail = "未收到起笔事件即抬笔，无点列可收口",
            retained = emptyList(),
        )

        is StrokeState.Sampling -> StrokeState.Completed(state.points)

        is StrokeState.Completed -> state

        else -> state
    }

    /** 超时：采样中且已有保留点时落超时结束态；空笔 / 完成态 / 终端态原样返回。 */
    private fun onTimeout(state: StrokeState, event: StrokeEvent.Timeout): StrokeState = when (state) {
        is StrokeState.Sampling -> {
            if (state.points.isEmpty()) {
                state
            } else {
                val last = state.points.last()
                val gapMs = event.timestampMs - last.timestampMs
                StrokeState.TimedOut(
                    points = state.points,
                    lastTimestampMs = last.timestampMs,
                    gapMs = gapMs,
                )
            }
        }

        else -> state
    }

    /** 移动：按准入与抽稀闸处理；未起笔落失败态，完成态追加落失败态，终端态原样返回。 */
    private fun onMove(state: StrokeState, event: StrokeEvent.Move, config: StrokeConfig): StrokeState =
        when (state) {
            is StrokeState.Idle -> StrokeState.Failed(
                reason = StrokeFailureReason.NOT_STARTED,
                detail = "未起笔即收到移动触点 (${event.x}, ${event.y})",
                retained = emptyList(),
            )

            is StrokeState.Completed -> StrokeState.Failed(
                reason = StrokeFailureReason.AFTER_LIFT,
                detail = "抬笔完成后禁止追加触点，被拒点 (${event.x}, ${event.y})",
                retained = state.points,
            )

            is StrokeState.Sampling -> appendPoint(state, event, config)

            else -> state
        }

    // ---- 触点准入与抽稀 ----

    /**
     * 单点准入流水线：非有限 → 压感区间 → 时间倒退 → 停顿超时 → 双阈值抽稀 → 超点数 → 派生笔宽入列。
     * 任一闸未过即落对应终端 / 失败分支，已采点列原样保留。
     */
    private fun appendPoint(
        state: StrokeState.Sampling,
        event: StrokeEvent.Move,
        config: StrokeConfig,
    ): StrokeState {
        val retained = state.points

        // 非有限值闸：坐标 / 压感任一 NaN / ±Inf 拒收，距离与速度无法在其上保持确定性。
        if (!event.x.isFinite() || !event.y.isFinite() || !event.pressure.isFinite()) {
            return StrokeState.Failed(
                reason = StrokeFailureReason.NON_FINITE_INPUT,
                detail = "触点坐标 / 压感非有限：x=${event.x}, y=${event.y}, pressure=${event.pressure}",
                retained = retained,
            )
        }

        // 压感区间闸：压感须 ∈ [0,1]，越界不静默钳位，随失败态回显原值。
        if (event.pressure < 0f || event.pressure > 1f) {
            return StrokeState.Failed(
                reason = StrokeFailureReason.PRESSURE_OUT_OF_RANGE,
                detail = "压感越界：pressure=${event.pressure}，不在 [0,1]",
                retained = retained,
            )
        }

        val last = retained.lastOrNull()

        // 时间倒退闸：时间戳须单调不减；早于上一保留点即拒收。
        if (last != null && event.timestampMs < last.timestampMs) {
            return StrokeState.Failed(
                reason = StrokeFailureReason.TIME_REGRESSED,
                detail = "时间倒退：触点 ${event.timestampMs}ms 早于上一保留点 ${last.timestampMs}ms",
                retained = retained,
            )
        }

        // 停顿超时闸：相邻触点间隔超过配置间隙，判该笔悬停结束，本触点不计入。
        if (last != null) {
            val gapMs = event.timestampMs - last.timestampMs
            if (gapMs > config.timeoutGapMs) {
                return StrokeState.TimedOut(
                    points = retained,
                    lastTimestampMs = last.timestampMs,
                    gapMs = gapMs,
                )
            }
        }

        // 双阈值抽稀闸：间距或时间间隔任一道未达阈值即丢弃；首点无条件保留。
        if (last != null) {
            val spacing = hypot(event.x - last.x, event.y - last.y)
            val elapsed = event.timestampMs - last.timestampMs
            val tooClose = spacing < config.minSpacing
            val tooSoon = elapsed < config.minIntervalMs
            if (tooClose || tooSoon) {
                return state
            }
        }

        // 超点数闸：已达上限再来合格点，落拒绝态；上限内已采点列原样保留。
        if (retained.size >= config.maxPoints) {
            return StrokeState.OverLimit(
                retained = retained,
                attemptedCount = 1,
            )
        }

        // 派生笔宽：速度反比，零速度钳到基准宽；宽度恒正有限。
        val width = widthFor(last, event, config)
        val sample = InkStrokeSample(
            x = event.x,
            y = event.y,
            timestampMs = event.timestampMs,
            pressure = event.pressure,
            width = width,
        )
        return StrokeState.Sampling(retained + sample)
    }

    /**
     * 按与上一保留点的速度反比算笔宽：速度归一化到参考档后钳 [0,1]，宽度比例在残余比例与 1 之间。
     * 零速度（dt ≤ 0 或重合）钳到最慢档 → 比例 1，取基准宽；不除零、不出 NaN。
     */
    private fun widthFor(
        last: InkStrokeSample?,
        event: StrokeEvent.Move,
        config: StrokeConfig,
    ): Double {
        if (last == null) {
            return config.baseWidth
        }
        val dt = event.timestampMs - last.timestampMs
        val distance = hypot(event.x - last.x, event.y - last.y).toDouble()
        val speed = if (dt > 0L && distance > 0.0) distance / dt.toDouble() else 0.0
        val normalized = (speed / config.referenceSpeed).coerceIn(0.0, 1.0)
        val ratio = (1.0 - config.speedScale * normalized)
            .coerceIn(config.tipWidthRatio, 1.0)
        return config.baseWidth * ratio
    }

    // ---- 内部工具 ----

    /** 从任意状态取已采点列；终端 / 失败态回显其保留列，未开始态为空表。 */
    private fun retainedOf(state: StrokeState): List<InkStrokeSample> = when (state) {
        is StrokeState.Idle -> emptyList()
        is StrokeState.Sampling -> state.points
        is StrokeState.Completed -> state.points
        is StrokeState.TimedOut -> state.points
        is StrokeState.OverLimit -> state.retained
        is StrokeState.Failed -> state.retained
    }

    /** 配置合法性：阈值非负、笔宽为正有限、系数落在约定区间；任一不满足落配置非法失败态。 */
    private fun isConfigValid(config: StrokeConfig): Boolean {
        if (!config.minSpacing.isFinite() || config.minSpacing < 0f) return false
        if (config.minIntervalMs < 0L) return false
        if (config.maxPoints < 1) return false
        if (config.timeoutGapMs < 0L) return false
        if (!config.baseWidth.isFinite() || config.baseWidth <= 0.0) return false
        if (!config.speedScale.isFinite() || config.speedScale < 0.0 || config.speedScale > 1.0) return false
        if (!config.tipWidthRatio.isFinite() || config.tipWidthRatio <= 0.0 || config.tipWidthRatio > 1.0) return false
        if (!config.referenceSpeed.isFinite() || config.referenceSpeed <= 0.0) return false
        return true
    }
}

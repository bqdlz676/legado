package io.legado.app.ui.perf

/**
 * 帧时预算与掉帧判定 · 纯函数规划器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 职责边界：本件只管「配置守卫、逐帧判定与累计迁移、采样窗口折叠、单帧只读结论」四件事；
 * 粒子密度 / 档位阶梯归 PerfTierParams，spring 与动效时长归 MotionSpec，折展过渡排程归
 * RssFoldTimingPlanner；本件不解析手势相位、不播放动画、不读系统时钟。
 *
 * 守卫顺序（任一闸不过即终结，不再进入迁移分支）：刷新率非法 → 降级阈值越界 → 帧耗时
 * 为负 / NaN → 帧耗时超上限；批量入口另闸「采样窗口为空」。拒绝分支带原因码与细节，
 * 不静默夹取、不回退默认档。
 *
 * 纯度承诺：不读系统时钟、不抛运行时异常、不就地改动入参状态与集合；同一输入两次调用
 * 结论逐字段一致（幂等）。
 */
object FrameBudgetJudger {

    /**
     * 新建跟踪态入口：守卫刷新率档位与降级阈值，通过后产出零计数跟踪态。
     *
     * @param hz 刷新率（每秒帧数；null / ≤0 / 未知档位落刷新率非法拒绝）
     * @param degradeThreshold 连续掉帧降级阈值（闭区间见 [FrameBudgetLimits]）
     */
    fun initial(hz: Int?, degradeThreshold: Int): FrameBudgetState {
        val rate = FrameRefreshRate.fromHz(hz)
            ?: return FrameBudgetState.Rejected(
                reason = FrameBudgetRejectReason.REFRESH_RATE_INVALID,
                detail = "刷新率 $hz 非正或未知：只支持 60 / 90 / 120Hz，配置未生效",
                previous = null,
            )
        if (!validThreshold(degradeThreshold)) {
            return FrameBudgetState.Rejected(
                reason = FrameBudgetRejectReason.DEGRADE_THRESHOLD_OUT_OF_RANGE,
                detail = "降级阈值 $degradeThreshold 越界：须在闭区间 " +
                    "[${FrameBudgetLimits.MIN_DEGRADE_THRESHOLD}, " +
                    "${FrameBudgetLimits.MAX_DEGRADE_THRESHOLD}]，配置未生效",
                previous = null,
            )
        }
        return FrameBudgetState.Tracking(
            config = FrameBudgetConfig(rate, degradeThreshold),
            consecutiveDrops = 0,
            totalFrames = 0,
            droppedFrames = 0,
            degraded = false,
        )
    }

    /**
     * 状态恢复入口：从持久化计数重建跟踪态；连续掉帧数 / 总帧数 / 掉帧总数为负落拒绝。
     *
     * @param config 判定配置
     * @param consecutiveDrops 恢复时连续掉帧数（≥ 0）
     * @param totalFrames 恢复时已判定帧总数（≥ 0）
     * @param droppedFrames 恢复时累计掉帧总数（≥ 0）
     * @param degraded 恢复时降级锁存标记
     */
    fun restore(
        config: FrameBudgetConfig,
        consecutiveDrops: Int,
        totalFrames: Int,
        droppedFrames: Int,
        degraded: Boolean,
    ): FrameBudgetState {
        if (consecutiveDrops < 0 || totalFrames < 0 || droppedFrames < 0) {
            return FrameBudgetState.Rejected(
                reason = FrameBudgetRejectReason.CONSECUTIVE_DROP_NEGATIVE,
                detail = "恢复计数为负：连续 $consecutiveDrops / 总帧 $totalFrames / " +
                    "掉帧 $droppedFrames，计数须非负，状态未重建",
                previous = null,
            )
        }
        return FrameBudgetState.Tracking(
            config = config,
            consecutiveDrops = consecutiveDrops,
            totalFrames = totalFrames,
            droppedFrames = droppedFrames,
            degraded = degraded,
        )
    }

    /**
     * 逐帧迁移入口：守卫本帧耗时后累计计数；拒绝态不被后续帧复活。
     *
     * @param state 当前状态快照
     * @param frameTimeMs 本帧耗时（毫秒；须为非负有限值且不超过上限）
     */
    fun recordFrame(state: FrameBudgetState, frameTimeMs: Float): FrameBudgetState {
        if (state is FrameBudgetState.Rejected) return state
        val tracking = state as FrameBudgetState.Tracking
        return when (val verdict = judge(tracking.config, frameTimeMs)) {
            is FrameBudgetVerdict.Rejected -> FrameBudgetState.Rejected(
                reason = verdict.reason,
                detail = verdict.detail,
                previous = tracking,
            )
            is FrameBudgetVerdict.OnTime -> tracking.copy(
                consecutiveDrops = 0,
                totalFrames = tracking.totalFrames + 1,
            )
            is FrameBudgetVerdict.Dropped -> {
                val consecutive = tracking.consecutiveDrops + 1
                val degraded = tracking.degraded ||
                    consecutive >= tracking.config.degradeThreshold
                tracking.copy(
                    consecutiveDrops = consecutive,
                    totalFrames = tracking.totalFrames + 1,
                    droppedFrames = tracking.droppedFrames + 1,
                    degraded = degraded,
                )
            }
        }
    }

    /**
     * 采样窗口折叠入口：按入参顺序逐帧迁移；窗口为空落采样窗口空拒绝；任一帧守卫未过，
     * 整批终结并落对应拒绝态，不静默跳过脏帧。
     *
     * @param state 当前状态快照
     * @param frameTimes 本窗口帧耗时序列（毫秒；纯数据，不被本函数改写）
     */
    fun evaluateWindow(
        state: FrameBudgetState,
        frameTimes: List<Float>,
    ): FrameBudgetState {
        if (frameTimes.isEmpty()) {
            return FrameBudgetState.Rejected(
                reason = FrameBudgetRejectReason.SAMPLE_WINDOW_EMPTY,
                detail = "采样窗口为空：无帧耗时可判定，未产生累计结论",
                previous = state,
            )
        }
        var current = state
        for (frameTime in frameTimes) {
            current = recordFrame(current, frameTime)
            if (current is FrameBudgetState.Rejected) return current
        }
        return current
    }

    /**
     * 单帧只读判定：不迁移累计状态；帧耗时守卫未过落 [FrameBudgetVerdict.Rejected]。
     *
     * @param config 判定配置
     * @param frameTimeMs 本帧耗时（毫秒）
     */
    fun judge(config: FrameBudgetConfig, frameTimeMs: Float): FrameBudgetVerdict {
        if (frameTimeMs.isNaN() || frameTimeMs < 0f) {
            return FrameBudgetVerdict.Rejected(
                reason = FrameBudgetRejectReason.FRAME_TIME_NEGATIVE,
                detail = "帧耗时 $frameTimeMs 非法：须为非负有限值，本帧未计入",
            )
        }
        if (frameTimeMs > FrameBudgetLimits.MAX_FRAME_MS) {
            return FrameBudgetVerdict.Rejected(
                reason = FrameBudgetRejectReason.FRAME_TIME_OVER_LIMIT,
                detail = "帧耗时 $frameTimeMs ms 超上限 " +
                    "${FrameBudgetLimits.MAX_FRAME_MS} ms：判上游脏数据，本帧未计入",
            )
        }
        val budget = config.refreshRate.budgetMs
        return if (frameTimeMs > budget) {
            FrameBudgetVerdict.Dropped(
                budgetMs = budget,
                frameTimeMs = frameTimeMs,
                overMs = frameTimeMs - budget,
            )
        } else {
            FrameBudgetVerdict.OnTime(budgetMs = budget, frameTimeMs = frameTimeMs)
        }
    }

    /** 降级阈值合法口径：闭区间 [MIN, MAX]。 */
    private fun validThreshold(threshold: Int): Boolean =
        threshold >= FrameBudgetLimits.MIN_DEGRADE_THRESHOLD &&
            threshold <= FrameBudgetLimits.MAX_DEGRADE_THRESHOLD
}

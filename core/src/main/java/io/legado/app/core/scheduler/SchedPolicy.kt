package io.legado.app.core.scheduler

/**
 * 调度决策纯函数：任务类型 + 快照 → [SchedDecision]。
 *
 * 规则口径（回源 §6.0 PERF-SCHED-01）：
 * 1. 阅读首帧任何阶段放行；
 * 2. 可见 3D 仅在 [ForegroundPhase.THREE_D_VISIBLE] 绘，其余阶段停绘；
 * 3. 后台预下载/解压只在阅读稳态或 3D 可见、且 WiFi + 充电 + 空闲三条件齐备时放行；
 * 4. 启动/翻页/转场/不可见阶段后台让路；
 * 5. 输入缺失或决策异常：后台一律暂停保前台，不抛异常（kill switch 兜底口径）。
 *
 * 本对象不持状态、不读全局变量；同输入两次判定结果一致。
 */
object SchedPolicy {

    /** 纯判定入口；任何异常不外抛，缺失/异常输入走最保守暂停。 */
    fun decide(kind: TaskKind, ctx: SchedContext): SchedDecision = try {
        decideUnsafe(kind, ctx)
    } catch (_: Throwable) {
        // 决策自身异常即 kill switch 触发点：后台暂停，前台关键任务保留放行。
        if (kind.isBackground) {
            SchedDecision(Verdict.PAUSE, SchedReason.KILL_SWITCH)
        } else {
            SchedDecision(Verdict.ALLOW, SchedReason.FOREGROUND_CRITICAL)
        }
    }

    private fun decideUnsafe(kind: TaskKind, ctx: SchedContext): SchedDecision = when (kind) {
        TaskKind.READER_FIRST_FRAME ->
            SchedDecision(Verdict.ALLOW, SchedReason.FOREGROUND_CRITICAL)

        TaskKind.VISIBLE_3D -> decideVisible3d(ctx)

        TaskKind.BG_PRELOAD, TaskKind.BG_UNZIP -> decideBackground(ctx)
    }

    private fun decideVisible3d(ctx: SchedContext): SchedDecision {
        val phase = ctx.phase ?: return SchedDecision(Verdict.PAUSE, SchedReason.MISSING_INPUT)
        return when (phase) {
            ForegroundPhase.THREE_D_VISIBLE ->
                SchedDecision(
                    Verdict.ALLOW,
                    SchedReason.VISIBLE,
                    preempts = setOf(TaskKind.BG_PRELOAD, TaskKind.BG_UNZIP),
                )

            // 启动/翻页/转场/稳态/不可见：3D 不在屏，停绘。
            else -> SchedDecision(Verdict.PAUSE, SchedReason.HIDDEN_STOP_DRAW)
        }
    }

    private fun decideBackground(ctx: SchedContext): SchedDecision {
        // 输入缺失：最保守暂停，不猜网络/充电/空闲。
        if (!ctx.inputsComplete) {
            return SchedDecision(Verdict.PAUSE, SchedReason.MISSING_INPUT)
        }
        val phase = ctx.phase!!
        // 启动/翻页/转场/不可见：后台让路。
        when (phase) {
            ForegroundPhase.LAUNCH_FIRST_FRAME,
            ForegroundPhase.PAGE_TURN,
            ForegroundPhase.TRANSITION,
            ForegroundPhase.THREE_D_INVISIBLE,
            -> return SchedDecision(Verdict.PAUSE, SchedReason.PHASE_YIELD)

            ForegroundPhase.READ_STEADY,
            ForegroundPhase.THREE_D_VISIBLE,
            -> Unit
        }
        if (ctx.network != NetworkState.WIFI) {
            return SchedDecision(Verdict.PAUSE, SchedReason.NETWORK_NOT_WIFI)
        }
        if (ctx.charging != true) {
            return SchedDecision(Verdict.PAUSE, SchedReason.NOT_CHARGING)
        }
        if (ctx.idle != true) {
            return SchedDecision(Verdict.PAUSE, SchedReason.NOT_IDLE)
        }
        return SchedDecision(Verdict.ALLOW, SchedReason.READY)
    }
}

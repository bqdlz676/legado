package io.legado.app.core.scheduler

/**
 * PERF-SCHED-01 单一调度器内核（纯 JVM，零线程、零全局单例）。
 *
 * 职责：
 * - 登记任务并按 [SchedPolicy] 产出每条结论；
 * - 后台下载/解压共用一个串行槽，同时最多一个后台重活在跑；
 * - 高优任务抢占时后台让路；阶段转稳态后按结论恢复；
 * - kill switch：调度异常/输入缺失/手动触发时，后台一律暂停保前台，不崩。
 *
 * 本件不启线程：跑与停的动作由接线层按 [SchedEvalResult] 落地。
 */
class SchedKernel {

    private val tasks = LinkedHashMap<String, SchedTask>()

    /** kill switch 是否已触发；触发后后台不再放行（锁存，不自动复位）。 */
    var killSwitchActive: Boolean = false
        private set

    /** 抢占回调：后台被高优/让路暂停时通知接线层（可空；回调异常不外抛）。 */
    var onPreempt: ((task: SchedTask, decision: SchedDecision) -> Unit)? = null

    /** 登记任务；同 id 覆盖旧任务，保留旧状态与进度。 */
    fun submit(id: String, kind: TaskKind) {
        val prior = tasks.remove(id)
        tasks[id] = SchedTask(
            id = id,
            kind = kind,
            state = prior?.state ?: BgState.WAITING,
            progress = prior?.progress ?: 0,
        )
    }

    /** 移除任务（终态任务也可清出）。 */
    fun remove(id: String) {
        tasks.remove(id)
    }

    /** 按 id 取任务快照；不存在返回 null。 */
    fun task(id: String): SchedTask? = tasks[id]

    /** 当前登记任务快照。 */
    fun snapshot(): List<SchedTask> = tasks.values.toList()

    /** 手动触发 kill switch：暂停全部后台，前台任务保留；幂等。 */
    fun triggerKillSwitch() {
        killSwitchActive = true
        tasks.values.filter { it.kind.isBackground }.forEach { it.pause() }
    }

    /**
     * 按快照评估一轮。
     *
     * @param ctx 设备/前台快照。
     * @return 每条任务结论 + 在跑 id 列表 + 是否 kill switch 口径。
     */
    fun evaluate(ctx: SchedContext): SchedEvalResult {
        val decisions = LinkedHashMap<String, SchedDecision>()
        val fault = try {
            evaluateUnsafe(ctx, decisions)
            false
        } catch (_: Throwable) {
            killSwitchActive = true
            true
        }

        if (killSwitchActive || fault) {
            // kill switch 口径：后台全暂停，前台关键任务放行。
            tasks.values.forEach { task ->
                val d = if (task.kind.isBackground) {
                    task.pause()
                    SchedDecision(Verdict.PAUSE, SchedReason.KILL_SWITCH)
                } else {
                    SchedDecision(Verdict.ALLOW, SchedReason.FOREGROUND_CRITICAL)
                }
                decisions[task.id] = d
            }
        }

        val running = tasks.values.filter { it.state == BgState.RUNNING }.map { it.id }
        return SchedEvalResult(decisions, running, killSwitchActive)
    }

    private fun evaluateUnsafe(
        ctx: SchedContext,
        decisions: LinkedHashMap<String, SchedDecision>,
    ) {
        // 第一轮：纯规则结论。
        for (task in tasks.values) {
            decisions[task.id] = SchedPolicy.decide(task.kind, ctx)
        }

        // 第二轮：后台串行槽——规则放行的后台任务最多一个在跑，其余排队。
        val bgAllowed = tasks.values.filter {
            it.kind.isBackground && !it.terminal && decisions[it.id]!!.allowed
        }
        bgAllowed.forEachIndexed { index, task ->
            if (index == 0) {
                applyRun(task, decisions[task.id]!!)
            } else {
                task.pause()
                decisions[task.id] = SchedDecision(Verdict.PAUSE, SchedReason.SERIAL_BUSY)
            }
        }

        // 第三轮：未放行的后台暂停；前台按结论落地。
        for (task in tasks.values) {
            val d = decisions[task.id]!!
            when {
                task.kind.isBackground && !d.allowed ->
                    if (task.pause()) notifyPreempt(task, d)

                !task.kind.isBackground -> applyRun(task, d)
            }
        }
    }

    private fun applyRun(task: SchedTask, d: SchedDecision) {
        if (d.allowed) {
            task.start()
        } else if (task.pause()) {
            notifyPreempt(task, d)
        }
    }

    private fun notifyPreempt(task: SchedTask, d: SchedDecision) {
        runCatching { onPreempt?.invoke(task, d) }
    }
}

/** 一轮评估结果（不可变）。 */
data class SchedEvalResult(
    val decisions: Map<String, SchedDecision>,
    val runningIds: List<String>,
    val killSwitchEngaged: Boolean,
) {
    fun decisionFor(id: String): SchedDecision? = decisions[id]
}

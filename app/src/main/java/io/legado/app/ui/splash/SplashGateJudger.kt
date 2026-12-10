package io.legado.app.ui.splash

/**
 * 启动阶段门控判定器 · 纯函数状态机迁移内核（纯 JVM，无 IO / 时钟 / 随机 / 全局可变态）。
 *
 * 〔职责边界〕本件只做三件事：① 配置守卫（阶段名 / 重复登记 / 依赖缺失 / 成环 / 阈值非正）
 * 与拓扑序编排；② 接收阶段上报并迁移台账；③ 按已耗时出只读放行结论。协程调度、后台初始化
 * 执行、动画收口、Activity 跳转全部归接线层（`App.onCreate` / `ui/welcome`），本件不触碰。
 *
 * 〔守卫固定序〕前置分支命中即收口，不再向下编排：
 * 1. 阈值非正 → [SplashGateRejectReason.TIMEOUT_NON_POSITIVE]；
 * 2. 阶段清单为空 → [SplashGateRejectReason.REQUIRED_STAGE_MISSING]；
 * 3. 阶段名空白 → [SplashGateRejectReason.STAGE_NAME_BLANK]；
 * 4. 阶段 id 重复登记 → [SplashGateRejectReason.DUPLICATE_REPORT]；
 * 5. 依赖指向未登记阶段 → [SplashGateRejectReason.REQUIRED_STAGE_MISSING]；
 * 6. 依赖成环 → [SplashGateRejectReason.DEPENDENCY_CYCLE]；
 * 7. 全过 → [SplashGateState.Active]，台账初始全为 [SplashStageReport.PENDING]。
 *
 * 〔判定固定序〕[decide] 先查超时兜底，再查必需完成放行，余下收口阻塞：
 * 1. 已耗时 ≥ 阈值 → [SplashGateDecision.ReleasedByTimeout]（兜底放行，未决阶段留痕）；
 * 2. 全部必需阶段完成 → [SplashGateDecision.Released]（可选失败不阻塞）；
 * 3. 其余 → [SplashGateDecision.Blocked]（分列未决与失败的必需阶段）。
 *
 * 〔纯度承诺〕已耗时与超时阈值均由入参传入；不读系统时钟、不引 `Random`、不抛运行时异常、
 * 不就地改动入参状态与集合；同一输入两次调用结论逐字段一致（幂等）。
 */
object SplashGateJudger {

    /**
     * 建机入口：守卫阶段配置与依赖拓扑，通过后产出零上报台账。
     *
     * @param defs 阶段登记清单（登记序）；空清单整批拒绝
     * @param timeoutMillis 整体超时兜底阈值 ms，必须 > 0；缺省取 [SplashGateLimits.DEFAULT_TIMEOUT_MILLIS]
     * @return [SplashGateState.Active] 或携带原因的 [SplashGateState.Rejected]
     */
    fun configure(
        defs: List<SplashStageDef>,
        timeoutMillis: Long = SplashGateLimits.DEFAULT_TIMEOUT_MILLIS,
    ): SplashGateState {
        if (timeoutMillis <= 0L) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.TIMEOUT_NON_POSITIVE,
                detail = "超时时长 $timeoutMillis 非正：兜底阈值必须 > 0",
            )
        }
        if (defs.isEmpty()) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.REQUIRED_STAGE_MISSING,
                detail = "阶段清单为空：没有可门控的启动阶段",
            )
        }

        val registered = HashSet<String>()
        defs.forEachIndexed { index, def ->
            if (def.id.isBlank()) {
                return SplashGateState.Rejected(
                    reason = SplashGateRejectReason.STAGE_NAME_BLANK,
                    detail = "序号 $index 的阶段名为空白：阶段名不可为空或纯空白",
                )
            }
            if (!registered.add(def.id)) {
                return SplashGateState.Rejected(
                    reason = SplashGateRejectReason.DUPLICATE_REPORT,
                    detail = "阶段 id 重复登记：${def.id}",
                )
            }
        }

        defs.forEach { def ->
            val missing = def.dependsOn.firstOrNull { it !in registered }
            if (missing != null) {
                return SplashGateState.Rejected(
                    reason = SplashGateRejectReason.REQUIRED_STAGE_MISSING,
                    detail = "阶段 ${def.id} 依赖未登记阶段：$missing",
                )
            }
        }

        val order = topologicalOrderOrNull(defs)
            ?: return SplashGateState.Rejected(
                reason = SplashGateRejectReason.DEPENDENCY_CYCLE,
                detail = "阶段依赖成环：${defs.joinToString { it.id }}",
            )

        val reports = defs.associate { it.id to SplashStageReport.PENDING }
        return SplashGateState.Active(
            registry = defs,
            order = order,
            timeoutMillis = timeoutMillis,
            reports = reports,
        )
    }

    /**
     * 按阶段 id 上报一次结果。
     *
     * @param state 当前门控态；已拒绝态原样透传，不再迁移
     * @param stageId 被上报阶段 id；空白 / 未登记均落拒绝态
     * @param outcome 完成或失败
     * @return 台账迁移后的新态；重复上报落 [SplashGateRejectReason.DUPLICATE_REPORT]
     */
    fun report(
        state: SplashGateState,
        stageId: String,
        outcome: SplashReportOutcome,
    ): SplashGateState {
        if (state is SplashGateState.Rejected) return state
        val active = state as SplashGateState.Active

        if (stageId.isBlank()) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.STAGE_NAME_BLANK,
                detail = "上报阶段名为空白：阶段名不可为空或纯空白",
                previous = active,
            )
        }
        if (stageId !in active.reports) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.REQUIRED_STAGE_MISSING,
                detail = "上报的阶段未登记：$stageId",
                previous = active,
            )
        }
        if (active.reports.getValue(stageId) != SplashStageReport.PENDING) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.DUPLICATE_REPORT,
                detail = "阶段 $stageId 已上报，重复上报被拒",
                previous = active,
            )
        }

        val nextStatus = if (outcome == SplashReportOutcome.COMPLETED) {
            SplashStageReport.COMPLETED
        } else {
            SplashStageReport.FAILED
        }
        return active.copy(reports = active.reports + (stageId to nextStatus))
    }

    /**
     * 按阶段序号上报：序号 < 0 或 ≥ 阶段总数落 [SplashGateRejectReason.STAGE_INDEX_OUT_OF_BOUNDS]，
     * 序号命中后转 [report] 按 id 迁移。
     */
    fun reportAt(
        state: SplashGateState,
        index: Int,
        outcome: SplashReportOutcome,
    ): SplashGateState {
        if (state is SplashGateState.Rejected) return state
        val active = state as SplashGateState.Active
        if (index < 0 || index >= active.registry.size) {
            return SplashGateState.Rejected(
                reason = SplashGateRejectReason.STAGE_INDEX_OUT_OF_BOUNDS,
                detail = "阶段序号 $index 越界：共 ${active.registry.size} 个阶段（合法区间 0..${active.registry.size - 1}）",
                previous = active,
            )
        }
        return report(state, active.registry[index].id, outcome)
    }

    /**
     * 只读判定：按超时兜底 → 必需放行 → 阻塞的固定序出结论，不迁移台账。
     *
     * @param state 当前门控态；已拒绝态出 [SplashGateDecision.Unavailable]
     * @param elapsedMillis 已耗时 ms（入参注入，禁止由本件读取时钟）；< 0 落不可用
     */
    fun decide(state: SplashGateState, elapsedMillis: Long): SplashGateDecision {
        if (state is SplashGateState.Rejected) {
            return SplashGateDecision.Unavailable(state.reason, state.detail)
        }
        if (elapsedMillis < 0L) {
            return SplashGateDecision.Unavailable(
                reason = SplashGateRejectReason.ELAPSED_NEGATIVE,
                detail = "已耗时 $elapsedMillis 为负：时基必须由入参注入且 ≥ 0",
            )
        }
        val active = state as SplashGateState.Active

        val pending = active.registry
            .filter { active.reports.getValue(it.id) != SplashStageReport.COMPLETED }
            .map { it.id }
        if (elapsedMillis >= active.timeoutMillis) {
            return SplashGateDecision.ReleasedByTimeout(
                pending = pending,
                elapsedMillis = elapsedMillis,
                timeoutMillis = active.timeoutMillis,
            )
        }

        val required = active.registry.filter { it.role == SplashStageRole.REQUIRED }
        val pendingRequired = required
            .filter { active.reports.getValue(it.id) == SplashStageReport.PENDING }
            .map { it.id }
        val failedRequired = required
            .filter { active.reports.getValue(it.id) == SplashStageReport.FAILED }
            .map { it.id }
        if (pendingRequired.isEmpty() && failedRequired.isEmpty()) {
            val optionalFailures = active.registry
                .filter { it.role == SplashStageRole.OPTIONAL }
                .filter { active.reports.getValue(it.id) == SplashStageReport.FAILED }
                .map { it.id }
            return SplashGateDecision.Released(
                completedRequired = required.map { it.id },
                ignoredOptionalFailures = optionalFailures,
            )
        }
        return SplashGateDecision.Blocked(
            pendingRequired = pendingRequired,
            failedRequired = failedRequired,
            elapsedMillis = elapsedMillis,
        )
    }

    /**
     * Kahn 拓扑排序：被依赖阶段先出队；入度未能清零即存在环，返回 null。
     */
    private fun topologicalOrderOrNull(defs: List<SplashStageDef>): List<String>? {
        val indegree = defs.associate { it.id to it.dependsOn.size }.toMutableMap()
        val dependents: Map<String, List<String>> = defs
            .flatMap { def -> def.dependsOn.map { dep -> dep to def.id } }
            .groupBy({ it.first }, { it.second })

        val queue = ArrayDeque(indegree.filter { it.value == 0 }.keys)
        val order = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            order += current
            dependents[current].orEmpty().forEach { next ->
                val remaining = indegree.getValue(next) - 1
                indegree[next] = remaining
                if (remaining == 0) queue.add(next)
            }
        }
        return if (order.size == defs.size) order else null
    }
}

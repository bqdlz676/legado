package io.legado.app.core.host.skinstretchstep


/**
 * 分阶宿主：校验张力档位并落阶，不读写外部资源。
 * 幂等约定：同一规格重复判定落同一阶；nowMs 仅留痕，不参与档位计算。
 */
class SkinStretchStepHost {

    private var lastEvent: StretchEvent = StretchEvent.Submitted
    private var stats: SkinStretchStepStats = SkinStretchStepStats.Empty

    /** 判定入口：先拦全空与非有限值，再拦负值，合法张力落阶。 */
    fun judge(spec: StretchSpec, nowMs: Long): StretchState {
        if (spec.hideId.isEmpty() && spec.tensionLevel.isNaN()) {
            lastEvent = StretchEvent.Rejected(StepErrorCode.EMPTY_INPUT)
            stats = stats.copy(rejected = stats.rejected + 1)
            return StretchState.Failed(StepErrorCode.EMPTY_INPUT, "皮号与张力同时缺省")
        }
        if (!isFinite(spec.tensionLevel)) {
            lastEvent = StretchEvent.Rejected(StepErrorCode.NOT_FINITE)
            stats = stats.copy(rejected = stats.rejected + 1)
            return StretchState.Failed(StepErrorCode.NOT_FINITE, "张力含 NaN 或无穷值")
        }
        if (spec.tensionLevel < StretchBoundary.MIN) {
            lastEvent = StretchEvent.Rejected(StepErrorCode.NEGATIVE)
            stats = stats.copy(rejected = stats.rejected + 1)
            return StretchState.Failed(StepErrorCode.NEGATIVE, "张力低于下限，不能入阶")
        }
        val result = classify(spec.tensionLevel)
        stats = recordStage(stats, result.stage)
        stats = stats.copy(judged = stats.judged + 1, lastStage = result.stage.label)
        lastEvent = StretchEvent.Placed(result.stage)
        val moistureBad = spec.moisturePct < 0.0 || spec.moisturePct > 100.0
        return when {
            spec.hideId.isBlank() ->
                // 皮号缺注记不影响落阶，但标注存疑，便于事后追溯补录。
                StretchState.Degraded(spec, result, "皮号缺注记，落阶结果仍可用")
            moistureBad ->
                StretchState.Degraded(spec, result, "含水率越出 0–100，落阶结果仍可用")
            else -> StretchState.Ready(spec, result)
        }
    }

    /** 批量判定：逐条独立收口，顺序与入参一致；单条非法不牵连其余条目。 */
    fun judgeAll(specs: List<StretchSpec>, nowMs: Long): List<StretchState> =
        specs.map { judge(it, nowMs) }

    /** 最近一次事件留痕；初始为 Submitted，不暴露 null。 */
    fun lastEvent(): StretchEvent = lastEvent

    /** 当前统计快照；外部只读。 */
    fun snapshot(): SkinStretchStepStats = stats

    /** 五阶分桶计数一览，按工艺顺序排列，供注记面板直接取用。 */
    fun stageCounts(): List<Pair<StretchStage, Int>> = listOf(
        StretchStage.PICK_HIDE to stats.pick,
        StretchStage.SOAK to stats.soak,
        StretchStage.STRETCH to stats.stretch,
        StretchStage.TAMP to stats.tamp,
        StretchStage.EDGE_NAIL to stats.edgeNail
    )

    /** 档位表快照：五阶与四档边界并列，供面板逐档展示。 */
    fun bandTable(): BandTable = BandTable(
        StretchStage.values().toList(),
        StretchBoundary.ordered()
    )

    /** 工序可否前进：只允许走到下一阶，跨阶或回阶均判否。 */
    fun canAdvance(from: StretchStage, to: StretchStage): Boolean = from.nextStage() == to

    /** 阶段工艺说明直取目录，宿主不自造文案。 */
    fun describeStage(stage: StretchStage): String = StageCatalog.description(stage)

    /** 纯预览落阶：只做档位划分，不写计数与事件，供界面实时反馈。 */
    fun judgePreview(tension: Double): StretchResult = classify(tension)

    /** 档位段数：四档边界切五段，直取边界表口径。 */
    fun boundaryCount(): Int = StretchBoundary.bandCount()

    /** 阶段总数：直取目录口径，宿主不自计数。 */
    fun stageCount(): Int = StageCatalog.count()

    /** 错误码注记直取注记表，宿主不重复书写文案。 */
    fun reasonOf(code: StepErrorCode): String = StepReasonTable.reasonOf(code)

    /** 后继阶直取阶段枚举；末阶返回 null。 */
    fun nextOf(stage: StretchStage): StretchStage? = stage.nextStage()

    /** 五阶说明一览，顺序与工艺顺序一致。 */
    fun allDescriptions(): List<String> = StageCatalog.allLabels().map { label ->
        StageCatalog.description(StretchStage.values().first { it.label == label })
    }

    /** 四档边界值一览，升序排列。 */
    fun boundaryList(): List<Double> = StretchBoundary.ordered()

    /** 五阶工艺顺序名一览，按 order 升序。 */
    fun stageOrderLabels(): List<String> =
        StretchStage.values().sortedBy { it.order }.map { it.label }

    /**
     * 档位划分：四档边界把张力切成五段，区间左闭右开。
     * 归属写死：恰在边界值归高阶（进入更高一阶）。理由：边界是上一阶的完工线，
     * 达到边界即代表上一阶合格、可入下一阶；若归低阶，卡在边界的皮料会在两阶间
     * 反复横跳，工艺注记不稳定。
     */
    private fun classify(t: Double): StretchResult {
        val onB1 = t == StretchBoundary.B1
        val onB2 = t == StretchBoundary.B2
        val onB3 = t == StretchBoundary.B3
        val onB4 = t == StretchBoundary.B4
        return when {
            t < StretchBoundary.B1 -> StretchResult(
                StretchStage.PICK_HIDE, StretchBoundary.MIN, StretchBoundary.B1, false, t,
                StretchStage.PICK_HIDE.nextStage(), "选皮区：检验皮料厚薄与残损",
                StretchStage.PICK_HIDE.isFinal()
            )
            t < StretchBoundary.B2 -> StretchResult(
                StretchStage.SOAK, StretchBoundary.B1, StretchBoundary.B2, onB1, t,
                StretchStage.SOAK.nextStage(), "浸软区：皮料回软待绷",
                StretchStage.SOAK.isFinal()
            )
            t < StretchBoundary.B3 -> StretchResult(
                StretchStage.STRETCH, StretchBoundary.B2, StretchBoundary.B3, onB2, t,
                StretchStage.STRETCH.nextStage(), "上绷区：初步拉张定位",
                StretchStage.STRETCH.isFinal()
            )
            t < StretchBoundary.B4 -> StretchResult(
                StretchStage.TAMP, StretchBoundary.B3, StretchBoundary.B4, onB3, t,
                StretchStage.TAMP.nextStage(), "踩鼓区：张拉匀实",
                StretchStage.TAMP.isFinal()
            )
            else -> StretchResult(
                StretchStage.EDGE_NAIL, StretchBoundary.B4, StretchBoundary.MAX, onB4, t,
                null, "钉边区：收口固定，工艺走完",
                StretchStage.EDGE_NAIL.isFinal()
            )
        }
    }

    /** 按阶累加对应计数桶；五阶互斥，每条结果只进一桶。 */
    private fun recordStage(
        current: SkinStretchStepStats,
        stage: StretchStage
    ): SkinStretchStepStats = when (stage) {
        StretchStage.PICK_HIDE -> current.copy(pick = current.pick + 1)
        StretchStage.SOAK -> current.copy(soak = current.soak + 1)
        StretchStage.STRETCH -> current.copy(stretch = current.stretch + 1)
        StretchStage.TAMP -> current.copy(tamp = current.tamp + 1)
        StretchStage.EDGE_NAIL -> current.copy(edgeNail = current.edgeNail + 1)
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}

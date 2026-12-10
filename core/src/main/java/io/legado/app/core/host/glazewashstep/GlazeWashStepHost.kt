package io.legado.app.core.host.glazewashstep


/**
 * 施釉分阶宿主：把工艺进度量判定到五个烧制阶段之一。
 * 边界归属写死：四档边界值一律归入高阶（右侧阶段）。
 * 理由：边界值已达到上一阶的完工验收线，若归低阶等于把已达标进度判回未达标，
 * 会低估批次工艺成熟度；因此 B1/B2/B3 各归其右侧阶段，B4 之上归入窑。
 * 任何非法入参返回错误码确定对象，禁止抛异常。
 */
object GlazeWashStepHost {

    /** 边界值集合；用于标注“恰好压线”的判定，便于批次复核等值归属。 */
    private val boundaries = listOf(
        StepSpec.BOUNDARY_1,
        StepSpec.BOUNDARY_2,
        StepSpec.BOUNDARY_3,
        StepSpec.BOUNDARY_4
    )

    /** 非法分支兜底结果；阶序占位 CLAY，派生标记留空。 */
    private fun fallback(metric: Double, code: StepErrorCode, note: String): GlazeStepResult =
        GlazeStepResult(
            stageIndex = GlazeStage.CLAY.index,
            stageLabel = GlazeStage.CLAY.label,
            metric = metric,
            boundaryHit = false,
            errorCode = code,
            note = note
        )

    /** 浮点可信校验：NaN / 无穷不参与区间比较。 */
    private fun nonFinite(metric: Double): Boolean = !metric.isFinite()

    /** 量程校验：进度量落在 [RANGE_MIN, RANGE_MAX] 内才允许落阶。 */
    private fun outOfRange(metric: Double): Boolean =
        metric < StepSpec.RANGE_MIN || metric > StepSpec.RANGE_MAX

    /** 是否恰好压在某档边界上；等值比较只用于边界标注，不影响区间归属。 */
    private fun hitsBoundary(metric: Double): Boolean =
        boundaries.any { it == metric }

    /**
     * 落阶核心判定。
     * 区间为左闭右开：[B1, B2)、[B2, B3)、[B3, B4)；
     * B4 及以上归入窑；B1 以下归练泥。边界等值随右侧高阶，见类注释理由。
     */
    private fun stageOf(metric: Double): GlazeStage = when {
        metric < StepSpec.BOUNDARY_1 -> GlazeStage.CLAY
        metric < StepSpec.BOUNDARY_2 -> GlazeStage.THROW
        metric < StepSpec.BOUNDARY_3 -> GlazeStage.TRIM
        metric < StepSpec.BOUNDARY_4 -> GlazeStage.GLAZE
        else -> GlazeStage.KILN
    }

    /** 单条判定主入口；先拦非有限与越界脏量再落阶，避免不可信数值进入区间比较污染阶序结论。 */
    fun classify(metric: Double): GlazeStepResult {
        if (nonFinite(metric)) {
            return fallback(metric, StepErrorCode.NON_FINITE,
                "进度量为 NaN 或无穷大，浮点不可信，未做落阶判定")
        }
        if (outOfRange(metric)) {
            return fallback(metric, StepErrorCode.OUT_OF_RANGE,
                "进度量超出可判定量程，不属于本注记模型覆盖的烧制阶段")
        }

        val stage = stageOf(metric)
        val hit = hitsBoundary(metric)
        val note = when (stage) {
            GlazeStage.CLAY -> "练泥阶：坯料尚在制备，未进入成型工序"
            GlazeStage.THROW -> "拉坯阶：器形初成，壁厚待修整"
            GlazeStage.TRIM -> "修坯阶：器壁定型，待挂釉层"
            GlazeStage.GLAZE -> "施釉阶：釉层挂附中，釉厚在此阶形成"
            GlazeStage.KILN -> "入窑阶：釉层干透，待烧或已入窑烧成"
        } + if (hit) "；本值恰好压线，按规则归入高阶" else ""

        return GlazeStepResult(
            stageIndex = stage.index,
            stageLabel = stage.label,
            metric = metric,
            boundaryHit = hit,
            errorCode = StepErrorCode.OK,
            note = note
        )
    }

    /** 批量分阶：逐条独立判定，单条非法不污染其余条目。 */
    fun classifyAll(metrics: List<Double>): List<GlazeStepResult> =
        metrics.map { classify(it) }

    /** 条目是否可进入批次统计；只有 OK 条目参与阶序分布。 */
    fun isUsable(result: GlazeStepResult): Boolean = result.errorCode == StepErrorCode.OK

    /**
     * 边界归属复核用：给定边界值，返回它按写死规则应归属的阶段。
     * 供测试与批次校验对照，保证“等值归高阶”的口径在代码里可回源。
     */
    fun stageAtBoundary(boundary: Double): GlazeStage = when (boundary) {
        StepSpec.BOUNDARY_1 -> GlazeStage.THROW
        StepSpec.BOUNDARY_2 -> GlazeStage.TRIM
        StepSpec.BOUNDARY_3 -> GlazeStage.GLAZE
        StepSpec.BOUNDARY_4 -> GlazeStage.KILN
        else -> stageOf(boundary)
    }

    /**
     * 阶段内进度位置：返回 0–1，表当前进度量落在本阶区间的何处。
     * 练泥阶以量程下限为起点，入窑阶以第四边界为起点；区间宽度为零时回退 0，避免除零。
     */
    fun progressInStage(metric: Double): Double {
        if (nonFinite(metric) || outOfRange(metric)) return 0.0
        val stage = stageOf(metric)
        val (low, high) = when (stage) {
            GlazeStage.CLAY -> StepSpec.RANGE_MIN to StepSpec.BOUNDARY_1
            GlazeStage.THROW -> StepSpec.BOUNDARY_1 to StepSpec.BOUNDARY_2
            GlazeStage.TRIM -> StepSpec.BOUNDARY_2 to StepSpec.BOUNDARY_3
            GlazeStage.GLAZE -> StepSpec.BOUNDARY_3 to StepSpec.BOUNDARY_4
            GlazeStage.KILN -> StepSpec.BOUNDARY_4 to StepSpec.RANGE_MAX
        }
        val span = high - low
        if (span <= 0.0) return 0.0
        return ((metric - low) / span).coerceIn(0.0, 1.0)
    }

    /** 两条进度量的阶序比较：按阶序编号而非进度量数值比较，同阶内不同进度也算同龄，便于批次先后排序。 */
    fun compareStage(a: Double, b: Double): Int =
        stageOf(a).index.compareTo(stageOf(b).index)

    /** 两阶是否前后相邻；用于批次流转路径核对，跨阶跳步会被标为不相邻。 */
    fun isAdjacent(previous: GlazeStage, next: GlazeStage): Boolean =
        StageFlow.nextOf(previous) == next

    /** 四档边界数值留痕列表；报告与复核统一从这里取边界，不另抄常数。 */
    fun boundaryValues(): List<Double> = boundaries

    /** 是否落后：按阶序先后判定，忽略阶内进度差，避免同阶两条被误判出先后。 */
    fun isBehind(a: Double, b: Double): Boolean =
        stageOf(a).index < stageOf(b).index

    /**
     * 阶段取值带：返回该阶段允许的进度量上下限。
     * 落阶判定与进度位置共用同一套带界，避免两处阈值漂移。
     */
    fun stageBand(stage: GlazeStage): Pair<Double, Double> = when (stage) {
        GlazeStage.CLAY -> StepSpec.RANGE_MIN to StepSpec.BOUNDARY_1
        GlazeStage.THROW -> StepSpec.BOUNDARY_1 to StepSpec.BOUNDARY_2
        GlazeStage.TRIM -> StepSpec.BOUNDARY_2 to StepSpec.BOUNDARY_3
        GlazeStage.GLAZE -> StepSpec.BOUNDARY_3 to StepSpec.BOUNDARY_4
        GlazeStage.KILN -> StepSpec.BOUNDARY_4 to StepSpec.RANGE_MAX
    }
}

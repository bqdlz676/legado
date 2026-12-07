package io.legado.app.core.host.barfitstep

import kotlin.math.isNaN

/**
 * 分阶宿主。
 * 区间约定为左闭右开 [lower, upper)：边界值一律归入低阶（更粗的一档）。
 * 理由：临界件若按精细工序排程，加工余量不足容易返工；归到粗一档先留量，
 * 后续工序再收，工艺上更稳妥。归属在此写死，不在运行时浮动。
 */
class BarfitstepHost {

    /** 四条分阶边界，疏 → 密排列。 */
    fun boundaries(): List<Double> = listOf(
        BOUNDARY_ACCESSORY_RING,
        BOUNDARY_RING_THREAD,
        BOUNDARY_THREAD_DRILL,
        BOUNDARY_DRILL_CUT
    )

    /** 主入口：条距 → 分阶结果；非法入参返回错误码对象，不抛异常。 */
    fun classify(spacing: Double): BarfitstepStepResult {
        val code = validate(spacing)
        if (code != STEP_OK) {
            return BarfitstepStepResult(
                valid = false,
                errorCode = code,
                stageCode = -1,
                stageLabel = "未定阶",
                boundaryHit = false,
                reason = messageOf(code),
                spacing = spacing
            )
        }
        val stage = stageOf(spacing)
        val hit = isBoundary(spacing)
        val reason = when {
            hit -> "条距恰为边界 ${spacing} mm，按左闭右开归低阶「${stage.label}」，先留加工余量再收细。"
            else -> "条距 ${spacing} mm 落入「${stage.label}」档：${stage.description}"
        }
        return BarfitstepStepResult(
            valid = true,
            errorCode = STEP_OK,
            stageCode = stage.code,
            stageLabel = stage.label,
            boundaryHit = hit,
            reason = reason,
            spacing = spacing
        )
    }

    /** 重载：从入参对象进入。 */
    fun classify(input: BarfitstepStepInput): BarfitstepStepResult = classify(input.spacing)

    /** 校验顺序：先 NaN，再零、负，最后区间；NaN 必须最先拦。 */
    internal fun validate(spacing: Double): Int {
        if (spacing.isNaN()) return STEP_ERR_NAN
        if (spacing == 0.0) return STEP_ERR_ZERO
        if (spacing < 0.0) return STEP_ERR_NEG
        if (spacing < STEP_SPACING_MIN || spacing > STEP_SPACING_MAX) return STEP_ERR_RANGE
        return STEP_OK
    }

    /**
     * 落阶：左闭右开，由疏到密逐级比较。
     * 命中上界的件不归入更密一档，保证边界归属与注释写死的口径一致。
     */
    internal fun stageOf(spacing: Double): BarfitstepStage = when {
        spacing >= BOUNDARY_DRILL_CUT -> BarfitstepStage.CUT
        spacing >= BOUNDARY_THREAD_DRILL -> BarfitstepStage.DRILL
        spacing >= BOUNDARY_RING_THREAD -> BarfitstepStage.THREAD
        spacing >= BOUNDARY_ACCESSORY_RING -> BarfitstepStage.RING
        else -> BarfitstepStage.ACCESSORY
    }

    /** 是否恰好落在四条边界之一；浮点等值按边界原值比较，入参来自同一口径。 */
    internal fun isBoundary(spacing: Double): Boolean = boundaries().any { it == spacing }

    /** 错误码到可读注记映射。 */
    fun messageOf(code: Int): String = when (code) {
        STEP_OK -> "已落阶"
        STEP_ERR_NAN -> "条距为 NaN，无法判阶"
        STEP_ERR_NEG -> "条距为负，不构成条距"
        STEP_ERR_ZERO -> "条距为零，竖条重合"
        STEP_ERR_RANGE -> "条距超出可行区间，无法落阶"
        else -> "未知错误码"
    }

    /** 结果压成一行工序注记。 */
    fun describe(result: BarfitstepStepResult): String = when {
        result.valid -> "[${result.stageLabel}] ${result.reason}"
        else -> "未定阶：${result.reason}"
    }

    /** 五档工序按粗到细排列，供排程表整体取用。 */
    fun stageList(): List<BarfitstepStage> = BarfitstepStage.entries.sortedBy { it.code }

    /** 整张分阶表：工序档配四条边界。 */
    fun stageTable(): BarfitstepStageTable = BarfitstepStageTable(stageList(), boundaries())

    /**
     * 邻档细目：取当前档的上一道粗工序与下一道细工序。
     * 阶位 0 无上一道，阶位 4 无下一道，记 null 由上层显示“首道 / 末道”。
     */
    fun buildDetail(result: BarfitstepStepResult): BarfitstepStepDetail {
        val stage = BarfitstepStage.of(result.stageCode)
            ?: return BarfitstepStepDetail(result, null, null, 0.0, 0.0)
        val previous = stageList().firstOrNull { it.code == stage.code - 1 }?.label
        val next = stageList().firstOrNull { it.code == stage.code + 1 }?.label
        return BarfitstepStepDetail(
            base = result,
            previousStageLabel = previous,
            nextStageLabel = next,
            spanLower = stage.lower,
            spanUpper = stage.upper
        )
    }

    /** 批量判阶：逐件走同一分类，非法件保留错误对象，不中断整批。 */
    fun batchClassify(spacings: List<Double>): List<BarfitstepStepResult> =
        spacings.map { classify(it) }

    /**
     * 两档粗细比较：阶位小更粗。前者更粗返回 1，更细返回 -1，持平 0。
     * 非法阶位（-1）按最细处理，避免与有效档混淆。
     */
    fun coarserThan(a: BarfitstepStepResult, b: BarfitstepStepResult): Int =
        b.stageCode.compareTo(a.stageCode)

    /** 本档区间文案：左闭右开，边界归属与判阶口径一致。 */
    fun spanText(stage: BarfitstepStage): String =
        "[${stage.lower}, ${stage.upper}) mm"

    /** 是否粗加工档：阶位不超过粗档上界。 */
    fun isCoarse(stageCode: Int): Boolean = stageCode in 0..COARSE_STAGE_MAX

    /** 是否细加工档：阶位不低于细档下界。 */
    fun isFine(stageCode: Int): Boolean = stageCode >= FINE_STAGE_MIN

    /** 相邻工序过渡：五档之间四道衔接，边界取细档的下界。 */
    fun transitions(): List<BarfitstepTransition> {
        val stages = stageList()
        return stages.zipWithNext { coarse, fine ->
            BarfitstepTransition(
                fromCode = coarse.code,
                fromLabel = coarse.label,
                toCode = fine.code,
                toLabel = fine.label,
                boundary = fine.lower
            )
        }
    }

    /** 条距是否落在指定档区间内；非法档返回 false。 */
    fun spacingInStage(stage: BarfitstepStage, spacing: Double): Boolean =
        spacing >= stage.lower && spacing < stage.upper

    /** 按阶位取下一道工序；已是最细档返回 null。 */
    fun nextStageOf(stageCode: Int): BarfitstepStage? =
        stageList().firstOrNull { it.code == stageCode + 1 }

    /** 一批结果按阶位计数，返回 阶位 → 件数。 */
    fun countByStage(results: List<BarfitstepStepResult>): Map<Int, Int> =
        results.filter { it.valid }.groupingBy { it.stageCode }.eachCount()

    /** 最粗一件：阶位序号最小；空批返回 null。 */
    fun coarsest(results: List<BarfitstepStepResult>): BarfitstepStepResult? =
        results.filter { it.valid }.minByOrNull { it.stageCode }

    /** 最细一件：阶位序号最大；空批返回 null。 */
    fun finest(results: List<BarfitstepStepResult>): BarfitstepStepResult? =
        results.filter { it.valid }.maxByOrNull { it.stageCode }

    /** 整张分阶表压成多行文案，供工序看板展示。 */
    fun describeTable(): String = stageList().joinToString("；") {
        "${it.label} ${spanText(it)}"
    }

    /** 由一批结果生成简报计数。 */
    fun batchReport(results: List<BarfitstepStepResult>): BarfitstepBatchReport {
        val valid = results.filter { it.valid }
        return BarfitstepBatchReport(
            total = results.size,
            validCount = valid.size,
            invalidCount = results.size - valid.size,
            coarseCount = valid.count { isCoarse(it.stageCode) },
            fineCount = valid.count { isFine(it.stageCode) },
            boundaryHitCount = valid.count { it.boundaryHit }
        )
    }
}

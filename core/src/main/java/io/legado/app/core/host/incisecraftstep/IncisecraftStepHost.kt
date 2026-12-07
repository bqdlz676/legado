package io.legado.app.core.host.incisecraftstep

import kotlin.math.abs

/**
 * 刻纹分阶 Host。
 * 纯函数：同一刻深重复落阶结果一致，不维护跨批次状态。
 */
class IncisecraftStepHost {

    companion object {
        /** 刻深上限（毫米）：超过视为录入错误，天然骨面刻不到这个深度。 */
        const val MAX_DEPTH: Double = IncisecraftLimits.MAX_DEPTH
        /** 浮点比较容差：边界判定用，避免 0.2000000001 这类抖动错档。 */
        const val EPS: Double = IncisecraftLimits.EPS
    }

    /** 直接吃原始刻深的重载，便于台账逐条落阶。 */
    fun classifyRaw(depth: Double): IncisecraftStepResult {
        return classify(depth)
    }

    /**
     * 分阶主算路。
     * 校验顺序写死：先非有限值，再负深度，再超上限；通过后才落阶，错误码可复现。
     */
    fun classify(depth: Double): IncisecraftStepResult {
        val check = validate(depth)
        if (check != null) {
            return fail(check.first, check.second)
        }

        val stage = classifyStage(depth)
        val hit = isBoundaryHit(depth)
        return IncisecraftStepResult(
            status = IncisecraftStepCode.OK,
            stageIndex = stage.index,
            stageLabel = stage.label,
            depth = depth,
            bandLower = stage.lower,
            bandUpper = stage.upper,
            hitBoundary = hit,
            message = "落入${stage.label}阶"
        )
    }

    /**
     * 落阶判定链。
     * 链上每档用上界包含（<=），与模型“左开右闭、边界归低阶”的口径一致：
     * 0.20 归开坯、0.60 归粗刻、1.20 归细刻、2.00 归阴刻填色。
     */
    private fun classifyStage(depth: Double): IncisecraftStage {
        return when {
            depth <= IncisecraftStage.ROUGH_BLANK.upper -> IncisecraftStage.ROUGH_BLANK
            depth <= IncisecraftStage.COARSE_CARVE.upper -> IncisecraftStage.COARSE_CARVE
            depth <= IncisecraftStage.FINE_CARVE.upper -> IncisecraftStage.FINE_CARVE
            depth <= IncisecraftStage.INLAY_COLOR.upper -> IncisecraftStage.INLAY_COLOR
            else -> IncisecraftStage.POLISH
        }
    }

    /** 公开落档入口：只返回档位枚举，不附带错误状态，供 Stats 按档分组使用。 */
    fun stageOf(depth: Double): IncisecraftStage? {
        if (!isDepthPlottable(depth)) {
            return null
        }
        return classifyStage(depth)
    }

    /**
     * 边界命中判定：刻深与四档边界之一在容差内相等即为命中。
     * 为什么单独打标：边界件是复核重点，台账需要把它们挑出来人工再看一遍。
     */
    private fun isBoundaryHit(depth: Double): Boolean {
        return IncisecraftStage.BOUNDARIES.any { boundary ->
            abs(depth - boundary) <= EPS
        }
    }

    /** 批量落阶：保持输入次序，非法项以失败结果原样落位，不静默丢件。 */
    fun classifyBatch(depths: List<Double>): List<IncisecraftStepResult> {
        return depths.map { classify(it) }
    }

    /** 批量档名清单：只取有效件档名，非法件留空位，保持与输入等长便于对账。 */
    fun batchLabels(depths: List<Double>): List<String> {
        return depths.map { classify(it).stageLabel }
    }

    /**
     * 两条刻深深浅比较：1 前者深，-1 后者深，0 持平。
     * 用于排活稳定排序；非法件按零深参与比较。
     */
    fun compareDepth(a: IncisecraftStepResult, b: IncisecraftStepResult): Int {
        return a.depth.compareTo(b.depth)
    }

    /** 两档是否相邻：工序流转只能从相邻档推进，跳档需要复核。 */
    fun isAdjacent(a: Int, b: Int): Boolean {
        return kotlin.math.abs(a - b) == 1
    }

    /** 某一档的刻深区间文本：台账展示档位范围时直接取用。 */
    fun stageDepthRange(stage: IncisecraftStage): String {
        return if (stage.upper.isInfinite()) {
            "> ${stage.lower}"
        } else {
            "(${stage.lower}, ${stage.upper}]"
        }
    }

    /** 把结果翻成一句可读说明：界面与日志直接展示，不暴露内部状态码。 */
    fun describe(result: IncisecraftStepResult): String {
        if (!result.isValid) {
            return result.message
        }
        val mark = if (result.hitBoundary) "（边界件）" else ""
        return "${result.stageLabel}｜刻深 ${result.depth}$mark"
    }

    /** 失败结果：阶号回零、区间回零，message 携带判错理由。 */
    private fun fail(code: IncisecraftStepCode, message: String): IncisecraftStepResult {
        return IncisecraftStepResult(
            status = code,
            stageIndex = 0,
            stageLabel = "",
            depth = 0.0,
            bandLower = 0.0,
            bandUpper = 0.0,
            hitBoundary = false,
            message = message
        )
    }

    /** 前置校验：返回错误码与理由；通过回 null。顺序与主算路一致。 */
    private fun validate(depth: Double): Pair<IncisecraftStepCode, String>? {
        if (!depth.isFinite()) {
            return IncisecraftStepCode.NOT_FINITE to "刻深为 NaN 或无穷大，无法落阶"
        }
        if (depth < 0.0) {
            return IncisecraftStepCode.NEGATIVE_DEPTH to "刻深不能为负"
        }
        if (depth > MAX_DEPTH) {
            return IncisecraftStepCode.OVER_LIMIT to "刻深超过 $MAX_DEPTH 毫米上限"
        }
        return null
    }

    /** 供统计与测试回查：刻深是否落在任何一档的合法区间内（不含负深）。 */
    fun isDepthPlottable(depth: Double): Boolean {
        return depth.isFinite() && depth >= 0.0 && depth <= MAX_DEPTH
    }
}

package io.legado.app.core.host.rawlatex

/**
 * 髹涂分阶主机：按干膜厚度落阶，并给出阶位区间、建议遍数与工序前后阶。
 *
 * 边界口径：区间左闭右开，边界值归高阶（见 [RawlatexStage] 注释）。
 * 为什么不抛异常：批量过检时单条坏数据只标记状态，不中断整批。
 */
object RawlatexHost {

    /** 工序阶位总数，固定五阶；用于校验清单与统计分母。 */
    const val STAGE_COUNT: Int = 5

    /** 主入口：厚度 → 落阶产出。 */
    fun classify(thicknessUm: Double): RawlatexOutput {
        if (thicknessUm.isNaN() || thicknessUm.isInfinite()) {
            return fallback(RawlatexStatus.NAN_INPUT, "厚度含 NaN 或无穷大")
        }
        if (thicknessUm < 0.0) {
            return fallback(RawlatexStatus.NEGATIVE, "厚度为负：$thicknessUm μm")
        }
        if (thicknessUm > RawlatexOutput.THICKNESS_UPPER_LIMIT) {
            return fallback(RawlatexStatus.OVERSIZED, "厚度超上限 $thicknessUm μm，需人工复核")
        }

        // 落阶按区间顺序匹配；左闭右开，等于下限即进入该阶。
        val stage = when {
            thicknessUm < RawlatexStage.BASE.highUm -> RawlatexStage.BASE
            thicknessUm < RawlatexStage.MID.highUm -> RawlatexStage.MID
            thicknessUm < RawlatexStage.TOP.highUm -> RawlatexStage.TOP
            thicknessUm < RawlatexStage.POLISH.highUm -> RawlatexStage.POLISH
            else -> RawlatexStage.GOLD
        }

        return RawlatexOutput(
            status = RawlatexStatus.OK,
            stage = stage,
            thicknessUm = thicknessUm,
            bandText = bandTextOf(stage),
            recommendedPasses = stage.recommendedPasses,
            notes = listOf(
                "实测 $thicknessUm μm，落入 ${stage.label} 阶 ${bandTextOf(stage)}",
                "边界值归高阶：恰等于下限即按本阶成膜条件计",
                "表面处置：${stage.surfaceHint}"
            )
        )
    }

    /** 便捷重载：从入参对象落阶。 */
    fun classify(input: RawlatexInput): RawlatexOutput = classify(input.thicknessUm)

    /** 批量落阶：逐条独立判定，坏条目保留状态不中断整批。 */
    fun classifyBatch(inputs: List<RawlatexInput>): List<RawlatexOutput> =
        inputs.map { classify(it.thicknessUm) }

    /** 取某阶的区间文字；GOLD 为开口区间，上限记作 +∞。 */
    fun bandTextOf(stage: RawlatexStage): String {
        val high = if (stage.highUm.isInfinite()) "+∞" else stage.highUm.toString()
        return "[${stage.lowUm}, $high) μm"
    }

    /** 取某阶建议遍数；未知阶回落 0。 */
    fun recommendedPassesOf(stage: RawlatexStage): Int = stage.recommendedPasses

    /** 阶位元信息：工序序号、区间中值与首尾标记。 */
    fun metaOf(stage: RawlatexStage): RawlatexStageMeta {
        val index = RawlatexStage.ORDER.indexOf(stage)
        val mid = if (stage.highUm.isInfinite()) {
            // 开口区间没有上界，中值取下限加一段代表厚度，避免用无穷大做均值。
            stage.lowUm + 60.0
        } else {
            (stage.lowUm + stage.highUm) / 2.0
        }
        return RawlatexStageMeta(
            stage = stage,
            orderIndex = if (index < 0) -1 else index,
            midUm = mid,
            isFirst = stage == RawlatexStage.BASE,
            isLast = stage == RawlatexStage.GOLD
        )
    }

    /** 下一工序阶；描金已是末阶，返回自身避免空指针。 */
    fun nextStage(stage: RawlatexStage): RawlatexStage {
        val index = RawlatexStage.ORDER.indexOf(stage)
        if (index < 0) return RawlatexStage.UNKNOWN
        return RawlatexStage.ORDER.getOrElse(index + 1) { stage }
    }

    /** 上一工序阶；打底已是首阶，返回自身。 */
    fun previousStage(stage: RawlatexStage): RawlatexStage {
        val index = RawlatexStage.ORDER.indexOf(stage)
        if (index <= 0) return if (index == 0) stage else RawlatexStage.UNKNOWN
        return RawlatexStage.ORDER[index - 1]
    }

    /** 两阶先后比较：靠前工序返回负，同阶 0，靠后工序正；未知阶排最后。 */
    fun compare(a: RawlatexStage, b: RawlatexStage): Int {
        val ai = RawlatexStage.ORDER.indexOf(a).let { if (it < 0) Int.MAX_VALUE else it }
        val bi = RawlatexStage.ORDER.indexOf(b).let { if (it < 0) Int.MAX_VALUE else it }
        return ai.compareTo(bi)
    }

    /** 厚度是否贴近任一边界：容差内提示复测，避免边界件误判。 */
    fun isNearBoundary(thicknessUm: Double): Boolean {
        if (thicknessUm.isNaN() || thicknessUm.isInfinite()) return false
        return RawlatexStage.BOUNDARIES.any { boundary ->
            Math.abs(thicknessUm - boundary) <= RawlatexOutput.NEAR_BOUNDARY_TOLERANCE
        }
    }

    /** 按阶位分组：同阶条目归到一组，便于逐阶回看批次构成。 */
    fun groupByStage(items: List<RawlatexOutput>): Map<RawlatexStage, List<RawlatexOutput>> =
        items.groupBy { it.stage }

    /** 阶位完整注记：标签 + 区间 + 处置提示，供清单卡片直接取用。 */
    fun describe(stage: RawlatexStage): String =
        "${stage.label} ${bandTextOf(stage)}｜${stage.surfaceHint}"

    /** 五阶标签按工序次序排列，供表头与图例直接取用。 */
    fun stageLabels(): List<String> =
        RawlatexStage.ORDER.map { it.label }

    /** 阶位与区间文字的对照表，按工序次序排列。 */
    fun bandList(): List<Pair<RawlatexStage, String>> =
        RawlatexStage.ORDER.map { it to bandTextOf(it) }

    /** 统计清单中某一阶的件数；未知阶返回 0。 */
    fun countStage(items: List<RawlatexOutput>, stage: RawlatexStage): Int =
        items.count { it.stage == stage }

    /** 工序进度：阶位序号 / 末阶序号，0.0 为首阶，1.0 为末阶；未知阶回落 0.0。 */
    fun progressOf(stage: RawlatexStage): Double {
        val index = RawlatexStage.ORDER.indexOf(stage)
        if (index < 0 || RawlatexStage.ORDER.size <= 1) return 0.0
        return index.toDouble() / (RawlatexStage.ORDER.size - 1).toDouble()
    }

    /** 产出是否为首阶打底。 */
    fun isFirstStage(out: RawlatexOutput): Boolean = out.stage == RawlatexStage.BASE

    /** 产出是否为末阶描金。 */
    fun isLastStage(out: RawlatexOutput): Boolean = out.stage == RawlatexStage.GOLD

    /** 批量厚度落阶：数值清单逐条判定。 */
    fun classifyAll(thicknesses: List<Double>): List<RawlatexOutput> =
        thicknesses.map { classify(it) }

    /** 厚度是否落在常规有效区间：非负且不超上限；NaN / 无穷判 false。 */
    fun isValidThickness(thicknessUm: Double): Boolean =
        !thicknessUm.isNaN() && !thicknessUm.isInfinite() &&
            thicknessUm >= 0.0 && thicknessUm <= RawlatexOutput.THICKNESS_UPPER_LIMIT

    /** 常规有效区间文字注记，供表单下限提示取用。 */
    fun validRangeText(): String =
        "[0, ${RawlatexOutput.THICKNESS_UPPER_LIMIT}] μm"

    /** 清单建议遍数合计：排产工时粗估用，非法条目遍数按 0 计。 */
    fun totalPasses(items: List<RawlatexOutput>): Int =
        items.sumOf { it.recommendedPasses }

    /** 阶位总数访问器：固定五阶，供外层循环边界取用。 */
    fun stageCount(): Int = STAGE_COUNT

    /** 批量注记：逐条转成可读文字，非法条目标注未定。 */
    fun describeBatch(items: List<RawlatexOutput>): List<String> =
        items.map { out ->
            if (out.usable) describe(out.stage) else "${out.status}：${out.notes.firstOrNull() ?: "未定"}"
        }

    /** 兜底产出：状态 + UNKNOWN 阶位 + 确定文字，保证非 null。 */
    private fun fallback(status: RawlatexStatus, message: String): RawlatexOutput =
        RawlatexOutput(
            status = status,
            stage = RawlatexStage.UNKNOWN,
            thicknessUm = 0.0,
            bandText = "未定",
            recommendedPasses = 0,
            notes = listOf(message)
        )
}

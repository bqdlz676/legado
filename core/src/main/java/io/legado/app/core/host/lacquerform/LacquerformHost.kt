package io.legado.app.core.host.lacquerform

/**
 * 胎体形制估算主机：把测量入参折算成需漆面积、涂刷道数与耗漆量。
 *
 * 口径：漆器髹饰工艺注记，数值为经验估算，不作为采购定额。
 * 为什么不抛异常：调用方多为批量清单，单条坏数据不应中断整批；越界一律走 [LacquerformStatus]。
 * 防除零：所有除法的分母都先与 0 比较，0 时回落确定值，不出现 NaN 与 Infinity。
 */
object LacquerformHost {

    /** 曲面折增系数：满弧面（曲率 1.0）比平面多暴露约 35% 涂刷量。 */
    private const val CURVE_BOOST: Double = 0.35

    /** 单位面积基础用漆量，ml/cm²：对应两道底漆的常规涂布厚度。 */
    private const val BASE_PAINT_PER_CM2: Double = 0.12

    /** 每条外露边角的补漆损耗，ml：边角流挂与收笔多耗的漆。 */
    private const val CORNER_LOSS_ML: Double = 0.05

    /** 曲率达到该阈值时，弧面额外加一道涂刷。 */
    private const val CURVE_PASS_THRESHOLD: Double = 0.5

    /** 边角数达到该阈值时，棱角收边额外加一道涂刷。 */
    private const val CORNER_PASS_THRESHOLD: Int = 4

    /**
     * 主入口：按入参估算胎体用漆。
     *
     * 校验顺序先于计算：先判 NaN / 无穷，再判面积符号与区间，再判曲率与角数；
     * 任一不合法即返回对应状态码，数值回落兜底，不继续做折算。
     * 为什么校验与折算收口在本入口：面积折增、道数上调与耗漆分解只随本入口推进，外部不就地改测量口径，
     * 保证同一入参重复估算结果一致，坏数据落成确定兜底对象而不中断整批。
     */
    fun estimate(input: LacquerformInput): LacquerformOutput {
        val area = input.areaCm2
        val curvature = input.curvature
        val corners = input.cornerCount

        if (area.isNaN() || area.isInfinite() || curvature.isNaN() || curvature.isInfinite()) {
            return fallback(LacquerformStatus.NAN_INPUT, "入参含 NaN 或无穷大，无法折算")
        }
        if (corners < 0) {
            return fallback(LacquerformStatus.INVALID_CORNER_COUNT, "边角数为负：$corners")
        }
        if (curvature < 0.0 || curvature > 1.0) {
            return fallback(LacquerformStatus.INVALID_CURVATURE, "曲面率越界：$curvature，约定 [0,1]")
        }
        if (area < 0.0) {
            return fallback(LacquerformStatus.NEGATIVE_AREA, "胎体面积为负：$area")
        }
        if (area == 0.0) {
            return fallback(LacquerformStatus.ZERO_AREA, "胎体面积为 0，无可涂刷表面")
        }
        if (area < LacquerformOutput.AREA_LOWER_LIMIT) {
            // 极微面积并入零面积口径：小于下限的测量误差大，不参与估算。
            return fallback(LacquerformStatus.ZERO_AREA, "面积低于下限 $area cm²，按零面积兜底")
        }
        if (area > LacquerformOutput.AREA_UPPER_LIMIT) {
            return fallback(LacquerformStatus.OUT_OF_RANGE_AREA, "面积超上限 $area cm²，需拆件核算")
        }

        // 1) 需漆面积：平面面积按曲率加弧面折增；曲率 0 时折增为 0，结果等于原面积。
        val curveBoostArea = area * CURVE_BOOST * curvature
        val coatedArea = area + curveBoostArea

        // 2) 道数：基础两道；弧面过半加一道；棱角达到阈值再加一道；上限封死在 MAX_PASSES。
        var passes = LacquerformOutput.BASE_PASSES
        if (curvature >= CURVE_PASS_THRESHOLD) passes += 1
        if (corners >= CORNER_PASS_THRESHOLD) passes += 1
        if (passes > LacquerformOutput.MAX_PASSES) passes = LacquerformOutput.MAX_PASSES

        // 3) 耗漆量分解：基础涂布 + 道数放大 + 边角补漆；分母基础道数为正整数常量，不存在除零。
        val basePaint = BASE_PAINT_PER_CM2 * coatedArea
        val passFactor = passes.toDouble() / LacquerformOutput.BASE_PASSES.toDouble()
        val passBoost = basePaint * (passFactor - 1.0)
        val cornerLoss = corners * CORNER_LOSS_ML
        val paintVolume = basePaint + passBoost + cornerLoss

        val difficulty = difficultyOf(curvature, corners)
        val breakdown = LacquerformBreakdown(
            basePaintMl = round2(basePaint),
            passBoostMl = round2(passBoost),
            cornerLossMl = round2(cornerLoss),
            curveBoostAreaCm2 = round2(curveBoostArea)
        )

        val notes = listOf(
            "曲面率 ${format(curvature)}，折增 ${format(CURVE_BOOST * curvature)}",
            "道数 $passes（基础 ${LacquerformOutput.BASE_PASSES} 道，弧面/棱角按阈值上调）",
            "边角补漆 ${format(cornerLoss)} ml",
            "难度 ${difficulty.label}"
        )
        return LacquerformOutput(
            status = LacquerformStatus.OK,
            coatedAreaCm2 = round2(coatedArea),
            passes = passes,
            paintVolumeMl = round2(paintVolume),
            difficulty = difficulty,
            breakdown = breakdown,
            notes = notes
        )
    }

    /** 便捷重载：数值直传入参，避免上层先构造模型对象。 */
    fun estimate(areaCm2: Double, curvature: Double, cornerCount: Int): LacquerformOutput =
        estimate(LacquerformInput(areaCm2, curvature, cornerCount))

    /** 批量估算：逐条独立折算，单条坏数据只标记状态，不中断整批。 */
    fun estimateBatch(inputs: List<LacquerformInput>): List<LacquerformOutput> =
        inputs.map { estimate(it) }

    /** 只做校验不落折算：返回状态码，供上层先筛坏件再批量估算。 */
    fun validate(input: LacquerformInput): LacquerformStatus {
        val area = input.areaCm2
        val curvature = input.curvature
        val corners = input.cornerCount
        if (area.isNaN() || area.isInfinite() || curvature.isNaN() || curvature.isInfinite()) {
            return LacquerformStatus.NAN_INPUT
        }
        if (corners < 0) return LacquerformStatus.INVALID_CORNER_COUNT
        if (curvature < 0.0 || curvature > 1.0) return LacquerformStatus.INVALID_CURVATURE
        if (area < 0.0) return LacquerformStatus.NEGATIVE_AREA
        if (area == 0.0 || area < LacquerformOutput.AREA_LOWER_LIMIT) return LacquerformStatus.ZERO_AREA
        if (area > LacquerformOutput.AREA_UPPER_LIMIT) return LacquerformStatus.OUT_OF_RANGE_AREA
        return LacquerformStatus.OK
    }

    /** 单件每道涂刷均摊面积，cm²/道；道数为 0 时回落 0.0，防止除零。 */
    fun areaPerPass(output: LacquerformOutput): Double =
        if (output.passes > 0) output.coatedAreaCm2 / output.passes.toDouble() else 0.0

    /** 难度次序表：从易到难，排产按此序预留工时。 */
    fun difficultyLadder(): List<LacquerformDifficulty> =
        LacquerformDifficulty.values().sortedBy { it.order }

    /**
     * 难度分级：曲率与边角任一达到 HARD 阈值即繁难；达到 NORMAL 阈值为中等；其余简易。
     * 为什么双因子：弧面考验涂刷均匀度，棱角考验收边，二者都影响工时，分开阈值再取高。
     */
    fun difficultyOf(curvature: Double, corners: Int): LacquerformDifficulty = when {
        curvature >= LacquerformOutput.HARD_CURVATURE || corners >= LacquerformOutput.HARD_CORNERS ->
            LacquerformDifficulty.HARD
        curvature >= LacquerformOutput.NORMAL_CURVATURE || corners >= LacquerformOutput.NORMAL_CORNERS ->
            LacquerformDifficulty.NORMAL
        else -> LacquerformDifficulty.EASY
    }

    /** 兜底产出：状态码 + 确定的零值，保证调用方拿到对象而非 null。 */
    private fun fallback(status: LacquerformStatus, message: String): LacquerformOutput =
        LacquerformOutput(
            status = status,
            coatedAreaCm2 = 0.0,
            passes = LacquerformOutput.BASE_PASSES,
            paintVolumeMl = 0.0,
            difficulty = LacquerformDifficulty.EASY,
            breakdown = LacquerformOutput.EMPTY_BREAKDOWN,
            notes = listOf(message)
        )

    /** 保留两位小数：工艺注记到 0.01 cm² / ml 即可，多余位数是伪精度。 */
    private fun round2(value: Double): Double =
        Math.round(value * 100.0) / 100.0

    /** 注记里的数值去尾零，避免出现 0.35000000000000003 这类浮点串。 */
    private fun format(value: Double): String =
        String.format("%.2f", value)
}

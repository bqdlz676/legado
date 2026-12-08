package io.legado.app.core.host.hatweavestep


/**
 * 分阶判定 Host：对篾宽做有限性、区间校验后落入五档之一。
 * 边界归属口径见 [StepLimits]：等于边界值即进高阶（细档）。
 * 任何非法输入返回错误对象，不抛异常、不返回 null。
 */
class HatweavestepHost {

    /** 主入口：先挡非有限与越界，再由宽到窄逐级下沉，命中即返回。
     * 非有限值最前拦，避免 NaN 参与大小比较失真；落阶结果不可变，重复调用等值。 */
    fun classify(input: StepInput): StepResult {
        val width = input.widthMm

        if (!isFinite(width)) {
            // NaN/Inf 不可比较大小，先挡下，避免边界判定失真。
            return fail(StepLimits.CODE_NOT_FINITE, "篾宽非有限值", width)
        }
        if (width < StepLimits.WIDTH_MIN || width > StepLimits.WIDTH_MAX) {
            // 超出手编篾宽尺度的样本不强行归阶，交兜底模块处理。
            return fail(StepLimits.CODE_OUT_OF_RANGE, "篾宽超出手编区间", width)
        }

        val boundaryHit = isBoundary(width)

        return when {
            width > StepLimits.B1 -> stage(StepStage.SPLIT, width, boundaryHit, "宽于 ${"%.1f".format(StepLimits.B1)} mm 粗篾档")
            width > StepLimits.B2 -> stage(StepStage.FRAME, width, boundaryHit, "${StepLimits.B2}–${StepLimits.B1} mm 骨架档")
            width > StepLimits.B3 -> stage(StepStage.LEAF, width, boundaryHit, "${StepLimits.B3}–${StepLimits.B2} mm 夹叶档")
            width > StepLimits.B4 -> stage(StepStage.EDGE, width, boundaryHit, "${StepLimits.B4}–${StepLimits.B3} mm 缝边档")
            else -> stage(StepStage.OIL, width, boundaryHit, "不高于 ${StepLimits.B4} mm 上油整理档")
        }
    }

    /** 批量判定：逐条独立，单条非法不连累其余，结果与入参同序。 */
    fun classifyAll(inputs: List<StepInput>): List<StepResult> {
        return inputs.map { classify(it) }
    }

    /** 是否恰好压在四道边界之一；用于测试与注释显式核对归属口径。 */
    private fun isBoundary(width: Double): Boolean {
        return width == StepLimits.B1 ||
            width == StepLimits.B2 ||
            width == StepLimits.B3 ||
            width == StepLimits.B4
    }

    /** 篾宽极差注记：合法样本里的最宽、最窄与均值，供判断一批料是否整齐。 */
    fun widthSummary(results: List<StepResult>): Triple<Double, Double, Double> {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return Triple(0.0, 0.0, 0.0)
        }
        val widths = valid.map { it.widthMm }
        val min = widths.minOrNull() ?: 0.0
        val max = widths.maxOrNull() ?: 0.0
        val avg = widths.sum() / widths.size
        return Triple(min, max, avg)
    }

    /** 批量报告：汇总一批篾料的判定概况，stages 为五档计数，顺序与阶号对应。 */
    fun batchReport(results: List<StepResult>): StepBatchReport {
        val valid = results.count { it.ok }
        val invalid = results.size - valid
        val stages = listOf(
            results.count { it.stageIndex == 1 },
            results.count { it.stageIndex == 2 },
            results.count { it.stageIndex == 3 },
            results.count { it.stageIndex == 4 },
            results.count { it.stageIndex == 5 }
        )
        return StepBatchReport(
            total = results.size,
            valid = valid,
            invalid = invalid,
            stages = stages
        )
    }

    /** 非法样本的原始下标：返工清单用，下标与入参同序，便于回查原始篾条。 */
    fun invalidIndices(results: List<StepResult>): List<Int> {
        val indices = mutableListOf<Int>()
        for (i in results.indices) {
            if (!results[i].ok) {
                indices.add(i)
            }
        }
        return indices
    }

    /** 组装合法落阶对象。 */
    private fun stage(s: StepStage, width: Double, boundaryHit: Boolean, band: String): StepResult {
        return StepResult(
            ok = true,
            errorCode = StepLimits.CODE_OK,
            errorMessage = "",
            widthMm = width,
            stageIndex = s.index,
            stageLabel = s.label,
            bandLabel = band,
            boundaryHit = boundaryHit
        )
    }

    /** 组装非法兜底对象：stageIndex 退回 0，字段全确定。 */
    private fun fail(code: Int, message: String, width: Double): StepResult {
        return StepResult(
            ok = false,
            errorCode = code,
            errorMessage = message,
            widthMm = width,
            stageIndex = 0,
            stageLabel = "",
            bandLabel = "",
            boundaryHit = false
        )
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}

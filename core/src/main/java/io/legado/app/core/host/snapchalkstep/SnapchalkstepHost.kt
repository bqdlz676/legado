package io.legado.app.core.host.snapchalkstep

/**
 * 弹线分阶宿主：按线径把斗具落入五道工序阶，并复核工序顺序是否单向递进。
 * 不接平台依赖；非法线径返回带错误码的确定结果，阶段字段落默认阶，不抛异常。
 */
class SnapchalkstepHost {

    /**
     * 落阶主入口：输入线径（mm），输出所属工序阶。
     * 归属口径写死：恰在边界值上的线径归低一阶（下标更小的前一道工序）。
     * 理由：线径刚够到上一档下限，穿线条件尚未按上一档完成，按已完成的低阶记阶，
     * 可避免同一根线在两道工序里重复计数。
     */
    fun classify(diameter: Double): SnapchalkstepResult {
        if (!diameter.isFinite()) {
            return fail(SnapchalkstepCode.NON_FINITE, diameter, "线径含 NaN 或无穷")
        }
        if (diameter <= 0.0) {
            return fail(SnapchalkstepCode.NON_POSITIVE, diameter, "线径必须为正数")
        }
        if (diameter > SnapchalkstepConst.MAX_DIAMETER) {
            return fail(SnapchalkstepCode.OVER_LIMIT, diameter, "线径超出本批斗具上限")
        }
        if (diameter < SnapchalkstepConst.MIN_DIAMETER) {
            return fail(SnapchalkstepCode.UNDER_LIMIT, diameter, "线径低于成线下限")
        }

        val stage: SnapchalkstepStage
        val boundaryHit: Boolean
        when {
            diameter <= SnapchalkstepConst.BOUNDARY_1 -> {
                stage = SnapchalkstepStage.DRAW_LINE
                boundaryHit = diameter == SnapchalkstepConst.BOUNDARY_1
            }
            diameter <= SnapchalkstepConst.BOUNDARY_2 -> {
                stage = SnapchalkstepStage.DIP_INK
                boundaryHit = diameter == SnapchalkstepConst.BOUNDARY_2
            }
            diameter <= SnapchalkstepConst.BOUNDARY_3 -> {
                stage = SnapchalkstepStage.SET_STAKE
                boundaryHit = diameter == SnapchalkstepConst.BOUNDARY_3
            }
            diameter <= SnapchalkstepConst.BOUNDARY_4 -> {
                stage = SnapchalkstepStage.SNAP_LINE
                boundaryHit = diameter == SnapchalkstepConst.BOUNDARY_4
            }
            else -> {
                stage = SnapchalkstepStage.STRAIGHTEN
                boundaryHit = false
            }
        }
        val label = "线径 ${round(diameter)} mm 落${stage.label}阶"
        return SnapchalkstepResult(
            diameter = diameter,
            stage = stage,
            stageIndex = stage.index,
            bandLabel = label,
            boundaryHit = boundaryHit,
            errorCode = SnapchalkstepCode.OK,
            note = "落阶完成"
        )
    }

    /**
     * 工序顺序复核：传入一串工序下标，判断是否按取线到校直单向递进。
     * gaps 为相邻两道之间跳过的阶数；出现回跳或原地重复即判无序。
     * 适用条件：下标都在 0–4 之间，越界单独返回 BAD_STAGE_INDEX。
     */
    fun checkSequence(indices: List<Int>): SnapchalkstepSequenceResult {
        for (index in indices) {
            if (SnapchalkstepStage.byIndex(index) == null) {
                return SnapchalkstepSequenceResult(
                    indices = indices,
                    ordered = false,
                    gaps = emptyList(),
                    errorCode = SnapchalkstepCode.BAD_STAGE_INDEX,
                    note = "工序下标越界：$index"
                )
            }
        }
        if (indices.isEmpty()) {
            return SnapchalkstepSequenceResult(
                indices = indices,
                ordered = true,
                gaps = emptyList(),
                errorCode = SnapchalkstepCode.OK,
                note = "空工序链视为有序"
            )
        }

        val gaps = mutableListOf<Int>()
        var ordered = true
        for (cursor in 1 until indices.size) {
            val prev = indices[cursor - 1]
            val next = indices[cursor]
            val gap = next - prev
            gaps.add(gap)
            if (gap <= 0) {
                ordered = false
            }
        }
        val note = if (ordered) "工序链单向递进" else "工序链存在回跳或重复"
        return SnapchalkstepSequenceResult(
            indices = indices,
            ordered = ordered,
            gaps = gaps,
            errorCode = SnapchalkstepCode.OK,
            note = note
        )
    }

    /** 五道工序标签一览，供注记排版按序取用。 */
    fun stageLabels(): List<String> {
        return SnapchalkstepStage.values().map { it.label }
    }

    /**
     * 取某道工序的线径档位边界。
     * 两端闭口径只用于展示：实际等值归属以 classify 的归低阶写死口径为准。
     * 首阶下界取 0，末阶上界取批次上限，避免边界注记出现负无穷。
     */
    fun bandOf(stage: SnapchalkstepStage): SnapchalkstepBand {
        return when (stage) {
            SnapchalkstepStage.DRAW_LINE -> SnapchalkstepBand(
                stage, 0.0, SnapchalkstepConst.BOUNDARY_1, true, true
            )
            SnapchalkstepStage.DIP_INK -> SnapchalkstepBand(
                stage, SnapchalkstepConst.BOUNDARY_1, SnapchalkstepConst.BOUNDARY_2, false, true
            )
            SnapchalkstepStage.SET_STAKE -> SnapchalkstepBand(
                stage, SnapchalkstepConst.BOUNDARY_2, SnapchalkstepConst.BOUNDARY_3, false, true
            )
            SnapchalkstepStage.SNAP_LINE -> SnapchalkstepBand(
                stage, SnapchalkstepConst.BOUNDARY_3, SnapchalkstepConst.BOUNDARY_4, false, true
            )
            SnapchalkstepStage.STRAIGHTEN -> SnapchalkstepBand(
                stage, SnapchalkstepConst.BOUNDARY_4, SnapchalkstepConst.MAX_DIAMETER, false, true
            )
        }
    }

    /** 下一道工序；末阶返回 null，由调用方按终阶处理，不在枚举内抛异常。 */
    fun nextStage(stage: SnapchalkstepStage): SnapchalkstepStage? {
        return SnapchalkstepStage.byIndex(stage.index + 1)
    }

    /** 上一道工序；首阶返回 null，表示已无前置工序。 */
    fun previousStage(stage: SnapchalkstepStage): SnapchalkstepStage? {
        return SnapchalkstepStage.byIndex(stage.index - 1)
    }

    /** 两道工序是否相邻：下标差为 1 即相邻，跨阶跳道不视为相邻。 */
    fun isAdjacent(first: SnapchalkstepStage, second: SnapchalkstepStage): Boolean {
        return kotlin.math.abs(first.index - second.index) == 1
    }

    /** 四道边界值一览，供注记核对归低阶口径。 */
    fun boundaries(): List<Double> {
        return listOf(
            SnapchalkstepConst.BOUNDARY_1,
            SnapchalkstepConst.BOUNDARY_2,
            SnapchalkstepConst.BOUNDARY_3,
            SnapchalkstepConst.BOUNDARY_4
        )
    }

    /** 边界值归一到两位小数展示，避免注记里出现长串浮点尾数。 */
    private fun round(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }

    /** 统一失败结果：阶段落默认取线阶，档位注记写明失败原因。 */
    private fun fail(code: Int, diameter: Double, note: String): SnapchalkstepResult {
        return SnapchalkstepResult(
            diameter = diameter,
            stage = SnapchalkstepStage.DRAW_LINE,
            stageIndex = SnapchalkstepStage.DRAW_LINE.index,
            bandLabel = "无效线径",
            boundaryHit = false,
            errorCode = code,
            note = note
        )
    }
}

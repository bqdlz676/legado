package io.legado.app.core.host.glazeinjectstep

/**
 * 施釉分阶判定宿主。
 * 边界归属写死：恰落在四个边界值上的厚度一律归高阶（上一档）。
 * 理由：边界值已达到上一档的最低厚度，工艺上视为该档已成立；
 * 若归低阶，则同一边界在两次测量间会因舍入来回跳档，判定不稳定。
 */
class GlazeinjectstepHost {

    /**
     * 按釉层厚度判定工序阶。
     * @param thickness 釉层厚度（毫米）
     * @return 固定结果；NaN、无穷、负值返回错误码，不抛异常。
     */
    fun classify(thickness: Double): StepResult {
        // 先拦非有限值：NaN 参与比较会全部落空，直接落到末阶，必须显式拒绝。
        if (!thickness.isFinite()) {
            return StepResult.invalid(thickness, STEP_NONFINITE, "厚度非有限值")
        }
        // 厚度为负在物理上不成立，单独成码，便于统计时与非有限值区分。
        if (thickness < 0.0) {
            return StepResult.invalid(thickness, STEP_NEGATIVE, "厚度为负")
        }

        // 边界命中判定：与四个边界值逐一比对；浮点相等用直接 ==，
        // 因为入参边界值本身由常量给出，不存在中间舍入误差。
        val boundaryHit = thickness == BOUNDARY_BISQUE ||
            thickness == BOUNDARY_GLAZE ||
            thickness == BOUNDARY_GLOST ||
            thickness == BOUNDARY_FINISHED

        // 落阶：区间左闭右开，边界值由 >= 条件归入高阶。
        val stage = when {
            thickness < BOUNDARY_BISQUE -> GlazeStage.GREEN_BODY
            thickness < BOUNDARY_GLAZE -> GlazeStage.BISQUE
            thickness < BOUNDARY_GLOST -> GlazeStage.GLAZING
            thickness < BOUNDARY_FINISHED -> GlazeStage.GLOST
            else -> GlazeStage.FINISHED
        }

        // 下一阶：取阶序后一位；末阶无下一阶，名称留空、余量记无穷。
        val nextStage = GlazeStage.entries.getOrNull(stage.index + 1)
        val nextStageName = nextStage?.stageName ?: ""
        val distanceToNext = if (nextStage != null) {
            nextStage.bandLow - thickness
        } else {
            Double.POSITIVE_INFINITY
        }

        // 工序进度：阶序在五阶中的相对位置，末阶为 1.0，首阶为 0.0。
        val progress = stage.index.toDouble() / (STAGE_COUNT - 1)

        // 区间中值：有限区间取上下限均值；末阶上限为无穷，按下限与前一档宽度估算中值。
        val bandMidpoint = midpointOf(stage)

        return StepResult.ok(
            thickness = thickness,
            stage = stage,
            boundaryHit = boundaryHit,
            nextStageName = nextStageName,
            distanceToNext = distanceToNext,
            progress = progress,
            bandMidpoint = bandMidpoint,
            note = stage.note
        )
    }

    /** 批量判定：逐件调用 [classify]，单件非法不影响其余条目。 */
    fun classifyAll(thicknesses: List<Double>): List<StepResult> =
        thicknesses.map { classify(it) }

    /** 工序注记表：阶序到工艺注记的映射，供详情页与统计层直接取用。 */
    fun stageNotes(): Map<Int, String> =
        GlazeStage.entries.associate { it.index to it.note }

    /** 按阶序取工序；越界回 null，便于调用方显式判空而不靠异常。 */
    fun stageAt(index: Int): GlazeStage? = GlazeStage.entries.getOrNull(index)

    /** 是否处于出窑末阶：供快速筛选成品件。预留，尚未接线：当前经 classify 结果的 stageIndex 判定，本便捷方法未被调用。 */
    fun isFinished(thickness: Double): Boolean =
        classify(thickness).stageIndex == GlazeStage.FINISHED.index

    /** 工序阶总数：与 Model 常量一致，供进度条与分档展示取用。 */
    fun stageCount(): Int = STAGE_COUNT

    /** 末阶工序名：成品出窑阶，供边界文案与统计表头取用。 */
    fun finalStageName(): String = GlazeStage.FINISHED.stageName

    /** 按阶序取工艺注记；越界回 null，便于调用方显式判空。预留，尚未接线：当前经 stageNotes 映射表取注记，本方法未被调用。 */
    fun stageNote(index: Int): String? = stageAt(index)?.note

    /** 区间中值：有限区间取上下限中点；末阶上限无穷，按下限与前档半宽估算。 */
    private fun midpointOf(stage: GlazeStage): Double {
        if (stage.bandHigh.isFinite()) {
            return (stage.bandLow + stage.bandHigh) / 2.0
        }
        val halfWidth = stage.bandLow.coerceAtLeast(BOUNDARY_FINISHED) / 2.0
        return stage.bandLow + halfWidth
    }

    /**
     * 相邻跃迁识别：按入参顺序比较相邻两件的阶序，阶序变化即记一次跃迁。
     * 用途：看一批枕料在工序间的流动方向；同阶相邻不计跃迁。
     */
    fun transitions(thicknesses: List<Double>): List<StageTransition> {
        val results = classifyAll(thicknesses)
        val out = mutableListOf<StageTransition>()
        for (i in 1 until results.size) {
            val prev = results[i - 1]
            val curr = results[i]
            // 两端非法不参与跃迁判断，避免错误码被误读成工序流动。
            if (!prev.valid || !curr.valid) continue
            if (prev.stageIndex != curr.stageIndex) {
                val direction = if (curr.stageIndex > prev.stageIndex) "升阶" else "降阶"
                out.add(
                    StageTransition(
                        fromIndex = prev.stageIndex,
                        toIndex = curr.stageIndex,
                        fromName = prev.stageName,
                        toName = curr.stageName,
                        thickness = curr.thickness,
                        direction = direction
                    )
                )
            }
        }
        return out
    }
}

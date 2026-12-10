package io.legado.app.core.host.gildfinishstep

/**
 * 髹金分阶主机：按灰层厚度判定五阶工序归属。
 * 边界归属写死为「闭下限、开上限」：恰等于边界值的厚度归入高阶工序。
 * 理由：边界厚度已达到下一道工序的最薄验收厚度，按工序递进应进入高阶；
 * 若归低阶，同一厚度会在两道工序之间重复计阶，排产时会出现工序空档。
 */
class GildfinishStepHost {

    /**
     * 判定单条厚度所属工序。
     * @param thickness 灰层厚度（毫米）
     * @return 分阶注记；非法厚度返回错误码对象，不抛异常。
     */
    fun classify(thickness: Double): GildfinishStepModel {
        // 有限性先判：NaN 与无穷值无法比较边界，先拦截以免落入错误分支。
        if (!thickness.isFinite()) {
            return GildfinishStepModel.invalid(thickness,
                GildfinishStepSpec.CODE_NON_FINITE, "厚度不是有限数值，无法分阶")
        }
        // 灰层厚度不可能为负；负厚度视为测量异常，退回错误码。
        if (thickness < 0.0) {
            return GildfinishStepModel.invalid(thickness,
                GildfinishStepSpec.CODE_NEGATIVE, "厚度为负，超出灰层物理范围")
        }
        // 是否命中边界值：仅用于注记说明，不影响归属判定。
        val boundaryHit = isBoundaryValue(thickness)

        // 判定顺序由薄到厚：先比是否低于第一档边界，依次向下。
        // 用「厚度 < 上一档边界」落阶，等于边界时不满足该档判断，自然进入下一高阶。
        return when {
            thickness < GildfinishStepSpec.BOUNDARY_1 -> buildStage(
                thickness, 1, GildfinishStepSpec.STAGE_1,
                GildfinishStepSpec.LOWER_ZERO, GildfinishStepSpec.BOUNDARY_1, boundaryHit
            )
            thickness < GildfinishStepSpec.BOUNDARY_2 -> buildStage(
                thickness, 2, GildfinishStepSpec.STAGE_2,
                GildfinishStepSpec.BOUNDARY_1, GildfinishStepSpec.BOUNDARY_2, boundaryHit
            )
            thickness < GildfinishStepSpec.BOUNDARY_3 -> buildStage(
                thickness, 3, GildfinishStepSpec.STAGE_3,
                GildfinishStepSpec.BOUNDARY_2, GildfinishStepSpec.BOUNDARY_3, boundaryHit
            )
            thickness < GildfinishStepSpec.BOUNDARY_4 -> buildStage(
                thickness, 4, GildfinishStepSpec.STAGE_4,
                GildfinishStepSpec.BOUNDARY_3, GildfinishStepSpec.BOUNDARY_4, boundaryHit
            )
            // 末阶无上限：达到第四档边界及以上即罩油封护，上限记为正无穷仅作口径留存。
            else -> buildStage(
                thickness, 5, GildfinishStepSpec.STAGE_5,
                GildfinishStepSpec.BOUNDARY_4, Double.POSITIVE_INFINITY, boundaryHit
            )
        }
    }

    /** 组装一条合法分阶注记；边界命中时在说明里写明归入高阶的理由。 */
    private fun buildStage(
        thickness: Double,
        index: Int,
        name: String,
        lower: Double,
        upper: Double,
        boundaryHit: Boolean
    ): GildfinishStepModel {
        val note = if (boundaryHit) {
            "厚度恰为边界值，按闭下限口径归入「$name」阶"
        } else {
            "厚度落在 $lower–$upper 毫米区间，归入「$name」阶"
        }
        return GildfinishStepModel(
            thickness = thickness,
            stageIndex = index,
            stageName = name,
            lowerBound = lower,
            upperBound = upper,
            isBoundaryHit = boundaryHit,
            errorCode = GildfinishStepSpec.CODE_OK,
            note = note
        )
    }

    /** 判断厚度是否恰好等于四档边界之一；边界口径与 [GildfinishStepSpec] 保持一致。 */
    fun isBoundaryValue(thickness: Double): Boolean {
        return thickness == GildfinishStepSpec.BOUNDARY_1 ||
            thickness == GildfinishStepSpec.BOUNDARY_2 ||
            thickness == GildfinishStepSpec.BOUNDARY_3 ||
            thickness == GildfinishStepSpec.BOUNDARY_4
    }

    /**
     * 批量分阶：逐条独立判定，单条非法不影响其余条目；空列表返回空表。
     * 适用条件：一批灰层测厚记录同时归阶，便于按工序汇总备料。
     */
    fun batchClassify(thicknesses: List<Double>): List<GildfinishStepModel> {
        // 空列表短路，避免无意义循环。
        if (thicknesses.isEmpty()) return emptyList()
        // 逐条映射到同一判定口径，保证批量与单条结果一致。
        return thicknesses.map { classify(it) }
    }

    /** 取指定阶次的工序名；越界序号返回空串，不抛异常。 */
    fun stageNameOf(index: Int): String {
        return when (index) {
            1 -> GildfinishStepSpec.STAGE_1
            2 -> GildfinishStepSpec.STAGE_2
            3 -> GildfinishStepSpec.STAGE_3
            4 -> GildfinishStepSpec.STAGE_4
            5 -> GildfinishStepSpec.STAGE_5
            else -> ""
        }
    }

    /** 两条测厚记录的厚度差绝对值：用于比较工序进度差距。 */
    fun thicknessGap(left: GildfinishStepModel, right: GildfinishStepModel): Double {
        return kotlin.math.abs(left.thickness - right.thickness)
    }

    /** 判断某厚度是否达到指定阶次及以上；指定阶次越界返回假。 */
    fun meetsStage(thickness: Double, stage: Int): Boolean {
        val target = classify(thickness)
        // 先确认自身落阶成功，再比较阶次，避免非法厚度误判达标。
        if (!target.isClassified) return false
        return target.stageIndex >= stage
    }

    /** 取下一阶序号；已是末阶返回五，不产生越界阶次。 */
    fun nextStageOf(model: GildfinishStepModel): Int {
        return if (model.stageIndex >= 5) 5 else model.stageIndex + 1
    }

    /** 是否末阶罩油：末阶之后无需再叠加灰层。 */
    fun isTopStage(model: GildfinishStepModel): Boolean {
        return model.stageIndex == 5
    }

    /** 一批厚度的极差：最薄与最厚之差，反映这批工件的工序分散度。 */
    fun stageSpan(thicknesses: List<Double>): Double {
        // 空列表回零；单条记录极差为零，无需除零。
        if (thicknesses.isEmpty()) return 0.0
        val finite = thicknesses.filter { it.isFinite() && it >= 0.0 }
        if (finite.isEmpty()) return 0.0
        val max = finite.maxOrNull() ?: return 0.0
        val min = finite.minOrNull() ?: return 0.0
        return max - min
    }

    /** 四档边界值清单：供统计侧核对边界命中口径，与常量保持同源。 */
    fun boundaryList(): List<Double> {
        return listOf(
            GildfinishStepSpec.BOUNDARY_1,
            GildfinishStepSpec.BOUNDARY_2,
            GildfinishStepSpec.BOUNDARY_3,
            GildfinishStepSpec.BOUNDARY_4
        )
    }

    /** 五阶工序名全表：固定顺序输出，供展示层逐阶对照。 */
    fun stageNameList(): List<String> {
        return listOf(
            GildfinishStepSpec.STAGE_1,
            GildfinishStepSpec.STAGE_2,
            GildfinishStepSpec.STAGE_3,
            GildfinishStepSpec.STAGE_4,
            GildfinishStepSpec.STAGE_5
        )
    }

    /** 命中第几档边界：返回 1–4，未命中返回 0；与边界清单同序。 */
    fun boundaryIndex(thickness: Double): Int {
        val list = boundaryList()
        list.indices.forEach { index ->
            if (thickness == list[index]) return index + 1
        }
        return 0
    }

    /** 距下一阶下限的厚度余量：末阶余量记零，表征再无升阶空间。 */
    fun gapToNext(model: GildfinishStepModel): Double {
        if (!model.isClassified) return 0.0
        if (model.stageIndex >= 5) return 0.0
        return (model.upperBound - model.thickness).coerceAtLeast(0.0)
    }

    /** 判断厚度是否未达到指定阶次；非法厚度按未达标处理。 */
    fun belowStage(thickness: Double, stage: Int): Boolean {
        return !meetsStage(thickness, stage)
    }

    /** 一批注记的厚度极差：直接复用合法样本，避免重复过滤。 */
    fun batchSpan(rows: List<GildfinishStepModel>): Double {
        val samples = rows.filter { it.isClassified }.map { it.thickness }
        if (samples.isEmpty()) return 0.0
        val max = samples.maxOrNull() ?: return 0.0
        val min = samples.minOrNull() ?: return 0.0
        return max - min
    }
}

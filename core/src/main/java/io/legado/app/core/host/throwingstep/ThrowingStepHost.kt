package io.legado.app.core.host.throwingstep

import kotlin.math.isFinite

/**
 * 拉坯分阶主机：按坯壁厚度判定当前所处工序。
 *
 * 判定顺序为什么从厚到薄：壁厚随工序推进递减，先匹配最厚的练泥档，
 * 再逐级向下落档；每个分支用「含下界」的比较，配合 Model 中写死的边界归属，
 * 保证临界值稳定落在较早工序。
 */
class ThrowingStepHost {

    /**
     * 判定壁厚所属工序。
     *
     * @param thicknessMm 坯壁厚度（mm），必须为正的有限数。
     * @return 分阶结果；非法入参返回错误码对象，不抛异常、不返回 null。
     */
    fun classify(thicknessMm: Double): ThrowingStepModel {
        if (!thicknessMm.isFinite()) {
            return fail(ThrowingStepModel.CODE_NON_FINITE, "壁厚含 NaN 或无穷大，无法分阶")
        }
        if (thicknessMm <= ThrowingStepBounds.THICKNESS_MIN) {
            return fail(ThrowingStepModel.CODE_NON_POSITIVE, "壁厚非正，视为未出坯")
        }

        val stage = resolveStage(thicknessMm)
        val boundaryHit = isBoundary(thicknessMm)

        return ThrowingStepModel(
            thicknessMm = thicknessMm,
            stageIndex = stage.index,
            stageLabel = stage.label,
            boundaryHit = boundaryHit,
            errorCode = ThrowingStepModel.CODE_OK,
            errorMessage = "分阶完成：${stage.label}"
        )
    }

    /**
     * 逐级落档：边界值归较早工序。
     * 18.0 归练泥，12.0 归拉坯，7.0 归修坯，3.5 归上釉；小于 3.5 入窑。
     */
    private fun resolveStage(t: Double): ThrowingStage {
        return when {
            t >= ThrowingStepBounds.EDGE_KNEAD_THROW -> ThrowingStage.CLAY_KNEAD
            t >= ThrowingStepBounds.EDGE_THROW_TRIM -> ThrowingStage.WHEEL_THROW
            t >= ThrowingStepBounds.EDGE_TRIM_GLAZE -> ThrowingStage.TRIM
            t >= ThrowingStepBounds.EDGE_GLAZE_KILN -> ThrowingStage.GLAZE_APPLY
            else -> ThrowingStage.KILN_LOAD
        }
    }

    /** 判断是否恰好落在四条边界之一，供质检复核临界件。 */
    private fun isBoundary(t: Double): Boolean {
        return t == ThrowingStepBounds.EDGE_KNEAD_THROW ||
            t == ThrowingStepBounds.EDGE_THROW_TRIM ||
            t == ThrowingStepBounds.EDGE_TRIM_GLAZE ||
            t == ThrowingStepBounds.EDGE_GLAZE_KILN
    }

    /** 取某道工序的壁厚区间人话描述，供报表展示。 */
    fun describeBand(stage: ThrowingStage): String {
        return ThrowingStageBands.bandOf(stage).bandText
    }

    /**
     * 一批坯件的平均工序进度。
     * 适用条件：只统计合法件；无合法件返回 0，避免空批除零。
     */
    fun averageProgress(items: List<ThrowingStepModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        val total = valid.sumOf { ThrowingStageBands.progressOf(it.stageIndex) }
        return total / valid.size
    }

    /** 取当前工序的下一道；已在入窑则返回自身，表示工序到终段。 */
    fun nextStageOf(stage: ThrowingStage): ThrowingStage {
        if (stage.index >= ThrowingStage.entries.size - 1) return ThrowingStage.KILN_LOAD
        return ThrowingStage.byIndex(stage.index + 1)
    }

    /** 构造失败结果：工序按下标 0 兜底，边界标记为否，不抛异常。 */
    private fun fail(code: Int, message: String): ThrowingStepModel {
        return ThrowingStepModel(
            thicknessMm = 0.0,
            stageIndex = ThrowingStage.CLAY_KNEAD.index,
            stageLabel = ThrowingStage.CLAY_KNEAD.label,
            boundaryHit = false,
            errorCode = code,
            errorMessage = message
        )
    }
}

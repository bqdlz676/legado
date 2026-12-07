package io.legado.app.core.host.boreholestep

import io.legado.app.core.host.boreholestep.BoreholeStepBand.Companion.BOUND_ONE
import io.legado.app.core.host.boreholestep.BoreholeStepBand.Companion.BOUND_THREE
import io.legado.app.core.host.boreholestep.BoreholeStepBand.Companion.BOUND_TWO
import kotlin.math.abs

/**
 * 开孔分阶判定宿主：纯函数，负责把孔距偏差绝对值落进四档，
 * 并结合当前工序阶段给出是否可过阶、可否返工的结论。
 * 不抛异常：非法阶段索引、NaN 偏差都落成确定结果。
 */
class BoreholeStepHost {

    /** 阶段名称清单，供外层工序条按顺序铺排。 */
    fun stageNames(): List<String> = BoreholeStepStage.entries.map { it.label }

    /** 各阶段本阶公差清单：前段下料公差宽，后段修孔公差窄，随工序收紧。 */
    fun stageTolerances(): Map<Int, Double> =
        BoreholeStepStage.entries.associate { it.index to it.toleranceMm }

    /**
     * 落档主入口：先取绝对值，再按闭区间从宽到紧依次比较。
     * 边界归属与枚举注释一致：三条边界值归入上一档（偏差更小档）。
     * @return 落档结果与是否恰在边界值上
     */
    fun classify(deviationMm: Double): Pair<BoreholeStepBand, Boolean> {
        // NaN 无法比较：兜底进作废档，避免与 0 混淆；不抛异常。
        if (!deviationMm.isFinite()) {
            return BoreholeStepBand.REJECT to false
        }
        val absDev = abs(deviationMm)
        val onBoundary = absDev == BOUND_ONE || absDev == BOUND_TWO || absDev == BOUND_THREE
        val band = when {
            absDev <= BOUND_ONE -> BoreholeStepBand.GOOD
            absDev <= BOUND_TWO -> BoreholeStepBand.REPAIRABLE
            absDev <= BOUND_THREE -> BoreholeStepBand.REDRILL
            else -> BoreholeStepBand.REJECT
        }
        return band to onBoundary
    }

    /**
     * 按阶段推进判定：给定阶段索引与本阶孔距偏差，输出可否进入下一阶。
     * 可修档记通过但附修孔提示；需重钻 / 作废档不通过。
     */
    fun advance(stageIndex: Int, deviationMm: Double): BoreholeStepResult {
        val stage = BoreholeStepStage.byIndex(stageIndex)
        if (stage == null) {
            // 未知阶段索引：不抛异常，落成非法阶结果，passed 置 false。
            return BoreholeStepResult(
                stageIndex = stageIndex,
                stageName = "未知阶",
                deviationMm = deviationMm,
                band = BoreholeStepBand.REJECT,
                direction = BoreholeStepDirection.of(deviationMm),
                toleranceMm = 0.0,
                passed = false,
                reworkAllowed = false,
                onBoundary = false,
                message = "阶段索引 $stageIndex 不在五阶之内"
            )
        }

        val (band, onBoundary) = classify(deviationMm)
        val direction = BoreholeStepDirection.of(deviationMm)
        val passed = band.passable
        // 返工口径：可修与需重钻允许本阶返工一次；良档无需返工；作废不可返工。
        val reworkAllowed = band.reworkable
        val message = when (band) {
            BoreholeStepBand.GOOD -> "孔距偏差在良档，可进入下一阶"
            BoreholeStepBand.REPAIRABLE -> "偏差可修，修孔复核后进入下一阶"
            BoreholeStepBand.REDRILL -> "偏差需重钻本阶音孔，不得直接过阶"
            BoreholeStepBand.REJECT -> "偏差超出作废边界，本件按废品注记"
        }
        return BoreholeStepResult(
            stageIndex = stage.index,
            stageName = stage.label,
            deviationMm = deviationMm,
            band = band,
            direction = direction,
            toleranceMm = stage.toleranceMm,
            passed = passed,
            reworkAllowed = reworkAllowed,
            onBoundary = onBoundary,
            message = message
        )
    }

    /** 便捷重载：从枚举直接入参，口径与 advance 一致。 */
    fun advance(stage: BoreholeStepStage, deviationMm: Double): BoreholeStepResult {
        return advance(stage.index, deviationMm)
    }

    /** 边界值清单：供测试与台账核对三条边界归属。 */
    fun boundaryValues(): List<Double> = listOf(BOUND_ONE, BOUND_TWO, BOUND_THREE)

    /** 阶段内判定：偏差是否落在本阶公差之内；公差为阶段粗筛，四档为终判。 */
    fun withinStageTolerance(stage: BoreholeStepStage, deviationMm: Double): Boolean {
        if (!deviationMm.isFinite()) return false
        return abs(deviationMm) <= stage.toleranceMm
    }

    /** 返工待办口径：需返工件单列，供工序排期。 */
    fun needsRework(result: BoreholeStepResult): Boolean = result.reworkAllowed && !result.passed

    /** 档位工艺描述：把四档翻成给工匠看的处置口径，不改变落档结果。 */
    fun describeBand(band: BoreholeStepBand): String = when (band) {
        BoreholeStepBand.GOOD -> "一次成型，按孔位标记转入下一阶"
        BoreholeStepBand.REPAIRABLE -> "小幅修孔，复核孔距后转入下一阶"
        BoreholeStepBand.REDRILL -> "本阶音孔重钻，重钻前不得过阶"
        BoreholeStepBand.REJECT -> "偏差越界，本件退料不作音孔件"
    }

    /** 阶段工艺要点：逐阶给出本阶关注项，供工序卡打印。 */
    fun stageFlowNote(stage: BoreholeStepStage): String = when (stage) {
        BoreholeStepStage.SELECT_BAMBOO -> "选竹：观圆度、节距与壁厚均匀度"
        BoreholeStepStage.STRAIGHTEN -> "校直：调顺竹身弯势，再定笛身中线"
        BoreholeStepStage.EMBOUCHURE -> "挖吹口：开吹孔与膜孔，控制气流夹角"
        BoreholeStepStage.TONE_HOLE -> "开音孔：按孔位表逐孔钻排，留修量"
        BoreholeStepStage.BORE_FIX -> "修内膛：刮膛校音，微调孔距补偿"
    }

    /** 偏差类别速判：只返回档位标签，供台账按类聚合。 */
    fun deviationCategory(deviationMm: Double): String = classify(deviationMm).first.label

    /** 本阶公差是否被超出：与四档终判互补，公差用于工序内自检。 */
    fun toleranceExceeded(stage: BoreholeStepStage, deviationMm: Double): Boolean {
        return !withinStageTolerance(stage, deviationMm)
    }

    /** 档位顺序清单：从良到废排列，供台账按固定顺序画档位列。 */
    fun bandOrder(): List<BoreholeStepBand> = BoreholeStepBand.entries.toList()

    /** 批量初筛：逐条给出是否可过阶，不改动原结果列表。 */
    fun preScreen(results: List<BoreholeStepResult>): List<Boolean> {
        return results.map { it.passed }
    }

    /** 偏差绝对值速取：NaN 归零，避免台账统计出现 NaN 扩散。 */
    fun safeAbs(deviationMm: Double): Double {
        if (!deviationMm.isFinite()) return 0.0
        return abs(deviationMm)
    }

    /** 阶段总数：固定五阶，供工序条校验步骤数是否齐全。 */
    fun stageCount(): Int = BoreholeStepStage.entries.size

    /** 偏差方向标签清单：偏上 / 偏下 / 正中，供台账表头固定铺排。 */
    fun directionLabels(): List<String> = BoreholeStepDirection.entries.map { it.label }
}

package io.legado.app.core.host.swordbladeform

import kotlin.math.ceil
import kotlin.math.max

/**
 * 剑身形制计算宿主。
 * 为什么把校验前置：先把非有限值、负值、越界值挡在公式之外，后面的面积/锤击/工时才不会出现 NaN 或除零。
 * 适用条件：输入三项均为毫米；返回错误码而不是抛异常，调用方可直接落库注记。
 */
class BladeFormHost {

    /** 主入口：传入形制输入，返回形制结果；非法输入给出零值结果与对应错误码。 */
    fun evaluate(input: BladeFormInput): BladeFormResult {
        val notes = mutableListOf<String>()

        // 第一步：有限性检查。NaN 与 Infinity 不参与任何比较，必须先剔除，
        // 否则后续范围判断会全部落空，脏数据混进面积公式。
        if (!isFiniteAll(input.lengthMm, input.widthMm, input.spineThicknessMm)) {
            return zeroResult(FormErrorCode.NOT_FINITE, listOf("含 NaN 或无穷值，已按非法输入兜底"))
        }

        // 第二步：负值检查。传统形制不接受负尺寸，负值单独成码便于前端区分录入错误与越界。
        if (input.lengthMm < 0.0 || input.widthMm < 0.0 || input.spineThicknessMm < 0.0) {
            return zeroResult(FormErrorCode.NEGATIVE_VALUE, listOf("尺寸出现负值，已按非法输入兜底"))
        }

        // 第三步：逐项范围校验。命中哪一项就回哪一项的错误码，不合并，方便定位录入错误。
        val rangeCode = rangeCheck(input)
        if (rangeCode != FormErrorCode.OK) {
            return zeroResult(rangeCode, listOf("尺寸超出允许区间，已按非法输入兜底"))
        }

        // 第四步：几何量。单面刃面面积 = 刃长 × 刃宽；脊厚只进体积，不进单面面积。
        val area = input.lengthMm * input.widthMm
        notes.add("单面刃面面积按刃长乘刃宽计算，双面研磨另计工时")

        // 第五步：体积 = 长 × 宽 × 厚。体积为零的极端情况在范围校验里已被最小值挡住，
        // 这里仍再判一次，确保锤击次数公式不会因体积退化而给出负值。
        val volume = input.lengthMm * input.widthMm * input.spineThicknessMm
        val volumeTerm = volume * FormBounds.HITS_PER_VOLUME_UNIT
        val lengthTerm = input.lengthMm * FormBounds.HITS_PER_LENGTH_UNIT
        val rawHits = volumeTerm + lengthTerm
        val hits = if (rawHits > 0.0) ceil(rawHits).toLong() else 0L
        notes.add("锻打次数由体积折叠项与刃长延展项叠加，向上取整为整锤")

        // 第六步：研磨工时。面积项保证宽长为正时才累加；脊厚项在厚度为正时叠加。
        val grindAreaTerm = area * FormBounds.GRIND_PER_AREA_UNIT
        val grindThicknessTerm = input.spineThicknessMm * FormBounds.GRIND_PER_THICKNESS_UNIT
        val grindHours = grindAreaTerm + grindThicknessTerm
        notes.add("研磨工时按刃面面积与脊厚分别计酬，厚脊开刃耗时更长")

        return BladeFormResult(
            faceAreaSqMm = area,
            forgingHits = hits,
            grindHours = grindHours,
            errorCode = FormErrorCode.OK,
            notes = notes.toList()
        )
    }

    /** 批量评估：逐条走同一套规则，结果顺序与输入一致，不做静默丢项。 */
    fun evaluateAll(inputs: List<BladeFormInput>): List<BladeFormResult> =
        inputs.map { evaluate(it) }

    /** 有限性判定：三项都必须是有限实数；任一不满足即返回假。 */
    private fun isFiniteAll(vararg values: Double): Boolean =
        values.all { it.isFinite() }

    /** 范围校验：返回第一个越界项对应的错误码；全部合法返回 OK。 */
    private fun rangeCheck(input: BladeFormInput): FormErrorCode {
        if (input.lengthMm < FormBounds.MIN_LENGTH_MM || input.lengthMm > FormBounds.MAX_LENGTH_MM) {
            return FormErrorCode.LENGTH_OUT_OF_RANGE
        }
        if (input.widthMm < FormBounds.MIN_WIDTH_MM || input.widthMm > FormBounds.MAX_WIDTH_MM) {
            return FormErrorCode.WIDTH_OUT_OF_RANGE
        }
        if (input.spineThicknessMm < FormBounds.MIN_THICKNESS_MM ||
            input.spineThicknessMm > FormBounds.MAX_THICKNESS_MM
        ) {
            return FormErrorCode.THICKNESS_OUT_OF_RANGE
        }
        return FormErrorCode.OK
    }

    /** 零值兜底结果：保证调用方拿到的对象字段都是有限值，绝不返回 null。 */
    private fun zeroResult(code: FormErrorCode, notes: List<String>): BladeFormResult =
        BladeFormResult(
            faceAreaSqMm = 0.0,
            forgingHits = 0L,
            grindHours = 0.0,
            errorCode = code,
            notes = notes
        )

    /** 保守放大估算：给定基准工时，按面积比例粗放大，用于排产参考；分母为零时回基准。 */
    fun scaleGrindHours(baseHours: Double, referenceArea: Double, targetArea: Double): Double {
        if (!baseHours.isFinite() || baseHours < 0.0) return 0.0
        if (referenceArea <= 0.0) return baseHours
        val ratio = targetArea / referenceArea
        return baseHours * max(ratio, 0.0)
    }

    /** 派生几何量：仅在输入合法时计算；非法输入返回零值兜底几何，不抛异常。 */
    fun geometry(input: BladeFormInput): FormGeometry {
        val base = evaluate(input)
        if (base.errorCode != FormErrorCode.OK) {
            return FormGeometry(
                crossSectionSqMm = 0.0,
                volumeCubicMm = 0.0,
                estimatedWeightG = 0.0,
                edgeTaper = 0.0,
                balanceFraction = 0.0,
                grade = FormGrade.STANDARD
            )
        }

        // 截面积 = 刃宽 × 脊厚，反映根部断面厚薄。
        val crossSection = input.widthMm * input.spineThicknessMm
        // 体积 = 长 × 宽 × 厚，毛坯下料按此估算。
        val volume = input.lengthMm * input.widthMm * input.spineThicknessMm
        val weight = volume * FormBounds.STEEL_DENSITY_G_PER_CUBIC_MM

        // 刃口厚薄比 = 刃宽 / 脊厚；脊厚为正，范围校验已挡住零厚，这里再护一次除零。
        val taper = if (input.spineThicknessMm > 0.0) {
            input.widthMm / input.spineThicknessMm
        } else {
            0.0
        }

        // 重心 fraction：越宽越厚重心越靠前；按宽长比微调，夹在 0.3–0.8 之间，避免极端值。
        val widthLengthRatio = if (input.lengthMm > 0.0) {
            input.widthMm / input.lengthMm
        } else {
            0.0
        }
        val balance = (0.5 + widthLengthRatio * 2.0).coerceIn(0.3, 0.8)

        return FormGeometry(
            crossSectionSqMm = crossSection,
            volumeCubicMm = volume,
            estimatedWeightG = weight,
            edgeTaper = taper,
            balanceFraction = balance,
            grade = gradeFor(base.faceAreaSqMm)
        )
    }

    /** 形制等级：按单面刃面面积分轻量/常规/厚重三档。 */
    fun gradeFor(area: Double): FormGrade = when {
        area <= FormBounds.LIGHT_AREA_SQ_MM -> FormGrade.LIGHT
        area >= FormBounds.HEAVY_AREA_SQ_MM -> FormGrade.HEAVY
        else -> FormGrade.STANDARD
    }

    /** 录入问题清单：逐项收集非法原因，供前端逐条提示；合法时返回空列表。 */
    fun issues(input: BladeFormInput): List<FormIssue> {
        val list = mutableListOf<FormIssue>()
        if (!isFiniteAll(input.lengthMm, input.widthMm, input.spineThicknessMm)) {
            list.add(FormIssue("input", "含 NaN 或无穷值"))
            return list
        }
        if (input.lengthMm < FormBounds.MIN_LENGTH_MM || input.lengthMm > FormBounds.MAX_LENGTH_MM) {
            list.add(FormIssue("lengthMm", "刃长需在 ${FormBounds.MIN_LENGTH_MM}–${FormBounds.MAX_LENGTH_MM} 毫米"))
        }
        if (input.widthMm < FormBounds.MIN_WIDTH_MM || input.widthMm > FormBounds.MAX_WIDTH_MM) {
            list.add(FormIssue("widthMm", "刃宽需在 ${FormBounds.MIN_WIDTH_MM}–${FormBounds.MAX_WIDTH_MM} 毫米"))
        }
        if (input.spineThicknessMm < FormBounds.MIN_THICKNESS_MM ||
            input.spineThicknessMm > FormBounds.MAX_THICKNESS_MM
        ) {
            list.add(FormIssue("spineThicknessMm", "脊厚需在 ${FormBounds.MIN_THICKNESS_MM}–${FormBounds.MAX_THICKNESS_MM} 毫米"))
        }
        if (input.lengthMm < 0.0 || input.widthMm < 0.0 || input.spineThicknessMm < 0.0) {
            list.add(FormIssue("sign", "尺寸不允许为负值"))
        }
        return list.toList()
    }

    /** 双刃研磨面积：单面面积乘二，用于双面开刃工时估算。 */
    fun doubleFaceArea(area: Double): Double = area * 2.0

    /** 毛坯重量估算入口：直接由输入给出克重；非法输入回零。 */
    fun estimatedWeight(input: BladeFormInput): Double = geometry(input).estimatedWeightG
}

package io.legado.app.core.host.tenonfitstep

/**
 * 榫合分阶状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：
 * 1. 先查 NaN：间隙为 NaN 落 NAN_CLEARANCE——NaN 比较恒 false，必须 isNaN 显式拦截。
 * 2. 再查负值：间隙 < 0 落 NEGATIVE_CLEARANCE；瑕疵点数 < 0 视为录入非法。
 * 3. 再查阶号：不在 1–5 落 INVALID_STAGE。
 * 4. 落配合档：≤30 严缝，(30,60] 细作，(60,100] 常作，(100,150] 粗合，>150 拒收。
 *    区间右端闭界即「边界值归低阶」：30 归严缝、60 归细作、100 归常作、150 归粗合。
 * 5. 阶合格线：选料看瑕疵点数 ≤3；刨光不看间隙；开榫 ≤100；拼装 ≤60；烫蜡 ≤30。
 * 未达本阶线落 Degraded 待返工；超拒收界落 Failed；入参非法落 Failed。
 * nowMs 仅入参透传，不取系统时钟。
 */
class TenonfitstepHost {

    /** 当前分阶结论（不可变，外部只读）。 */
    var state: StepResolution = emptyResolution()
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TenonfitstepStats = TenonfitstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Assess -> onAssess(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAssess(e: StepEvent.Assess): StepResolution {
        // NaN 前置拦截：避免脏间隙漏过比较分支。
        if (e.clearanceUm.isNaN()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = StepReason.NAN_CLEARANCE,
                mark = StepMark.NAN_CLEARANCE,
                hint = "tenonfitstep-nan-clearance",
                code = CODE_NAN_CLEARANCE,
                stageIndex = e.stageIndex,
                clearance = e.clearanceUm,
                defects = e.defectCount,
                advice = "tenonfitstep-advice-check-numeric",
            )
        }
        // 负值拦截：配合间隙与瑕疵点数都不可能为负。
        if (e.clearanceUm < 0.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = StepReason.NEGATIVE_CLEARANCE,
                mark = StepMark.NEGATIVE_CLEARANCE,
                hint = "tenonfitstep-negative-clearance",
                code = CODE_NEGATIVE_CLEARANCE,
                stageIndex = e.stageIndex,
                clearance = e.clearanceUm,
                defects = e.defectCount,
                advice = "tenonfitstep-advice-set-positive",
            )
        }
        if (e.defectCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = StepReason.DEFECT_EXCESS,
                mark = StepMark.DEFECT_EXCESS,
                hint = "tenonfitstep-defect-negative",
                code = CODE_DEFECT_EXCESS,
                stageIndex = e.stageIndex,
                clearance = e.clearanceUm,
                defects = e.defectCount,
                advice = "tenonfitstep-advice-check-defects",
            )
        }
        // 阶号收口：越界不猜测默认阶，直接判非法。
        val step = FitStep.byIndex(e.stageIndex)
        if (step == null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = StepReason.INVALID_STAGE,
                mark = StepMark.INVALID_STAGE,
                hint = "tenonfitstep-invalid-stage",
                code = CODE_INVALID_STAGE,
                stageIndex = e.stageIndex,
                clearance = e.clearanceUm,
                defects = e.defectCount,
                advice = "tenonfitstep-advice-set-stage",
            )
        }
        // 落档：右端闭界，边界值归入更低一档（更紧档），理由见模型注释。
        val grade = gradeOf(e.clearanceUm)
        stats = incrementGrade(stats, grade)
        if (grade == FitGrade.GX_REJECT) {
            stats = stats.copy(rejectCount = stats.rejectCount + 1)
            lastMark = StepMark.REJECT_GRADE
            lastHint = "tenonfitstep-reject-grade"
            reasonCode = CODE_REJECT_GRADE
            state = StepResolution(
                reason = StepReason.REJECT_GRADE,
                messageKey = "tenonfitstep-reject-grade",
                adviceKey = "tenonfitstep-advice-rework-joint",
                resolved = false,
                stageIndex = e.stageIndex,
                step = step,
                grade = grade,
                gradeIndex = grade.gradeIndex,
                clearanceUm = e.clearanceUm,
                defectCount = e.defectCount,
                stagePass = false,
                expectedMaxUm = expectedMax(step),
                boundaryNote = BOUNDARY_NOTE,
            )
            configured = true
            stage = StepStage.Failed
            return state
        }
        // 选料阶：只看瑕疵点数，间隙此时尚未形成，不参与合格判定。
        if (step == FitStep.SELECT && e.defectCount > MAX_DEFECTS) {
            stats = stats.copy(missCount = stats.missCount + 1, defectCountTotal = stats.defectCountTotal + 1)
            lastMark = StepMark.DEFECT_EXCESS
            lastHint = "tenonfitstep-defect-excess"
            reasonCode = CODE_DEFECT_EXCESS
            state = StepResolution(
                reason = StepReason.DEFECT_EXCESS,
                messageKey = "tenonfitstep-defect-excess",
                adviceKey = "tenonfitstep-advice-reject-timber",
                resolved = false,
                stageIndex = e.stageIndex,
                step = step,
                grade = grade,
                gradeIndex = grade.gradeIndex,
                clearanceUm = e.clearanceUm,
                defectCount = e.defectCount,
                stagePass = false,
                expectedMaxUm = expectedMax(step),
                boundaryNote = BOUNDARY_NOTE,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        // 阶合格线：各阶允许的最大间隙不同，越线即等级不足，待返工而非拒收。
        val expected = expectedMax(step)
        val pass = expected == 0.0 || e.clearanceUm <= expected
        if (!pass) {
            stats = stats.copy(missCount = stats.missCount + 1)
            lastMark = StepMark.STAGE_NOT_MET
            lastHint = "tenonfitstep-stage-not-met"
            reasonCode = CODE_STAGE_NOT_MET
            state = StepResolution(
                reason = StepReason.STAGE_NOT_MET,
                messageKey = "tenonfitstep-stage-not-met",
                adviceKey = "tenonfitstep-advice-refit",
                resolved = false,
                stageIndex = e.stageIndex,
                step = step,
                grade = grade,
                gradeIndex = grade.gradeIndex,
                clearanceUm = e.clearanceUm,
                defectCount = e.defectCount,
                stagePass = false,
                expectedMaxUm = expected,
                boundaryNote = BOUNDARY_NOTE,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "tenonfitstep-ready",
            adviceKey = "tenonfitstep-advice-none",
            resolved = true,
            stageIndex = e.stageIndex,
            step = step,
            grade = grade,
            gradeIndex = grade.gradeIndex,
            clearanceUm = e.clearanceUm,
            defectCount = e.defectCount,
            stagePass = true,
            expectedMaxUm = expected,
            boundaryNote = BOUNDARY_NOTE,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    /** 落档函数：闭界右端归低档。30.0 归 G1，30.001 起归 G2，依此类推。 */
    private fun gradeOf(clearance: Double): FitGrade = when {
        clearance <= BOUND_G1 -> FitGrade.G1_TIGHT
        clearance <= BOUND_G2 -> FitGrade.G2_FINE
        clearance <= BOUND_G3 -> FitGrade.G3_COMMON
        clearance <= BOUND_G4 -> FitGrade.G4_COARSE
        else -> FitGrade.GX_REJECT
    }

    /** 各阶允许最大间隙；选料/刨光不看间隙记 0，Host 判合格时跳过间隙比较。 */
    private fun expectedMax(step: FitStep): Double = when (step) {
        FitStep.SELECT -> 0.0
        FitStep.PLANE -> BOUND_G4
        FitStep.TENON -> BOUND_G3
        FitStep.ASSEMBLE -> BOUND_G2
        FitStep.WAX -> BOUND_G1
    }

    private fun incrementGrade(s: TenonfitstepStats, grade: FitGrade): TenonfitstepStats = when (grade) {
        FitGrade.G1_TIGHT -> s.copy(g1Count = s.g1Count + 1)
        FitGrade.G2_FINE -> s.copy(g2Count = s.g2Count + 1)
        FitGrade.G3_COMMON -> s.copy(g3Count = s.g3Count + 1)
        FitGrade.G4_COARSE -> s.copy(g4Count = s.g4Count + 1)
        FitGrade.GX_REJECT -> s
    }

    private fun fail(
        reason: StepReason,
        mark: StepMark,
        hint: String,
        code: Int,
        stageIndex: Int,
        clearance: Double,
        defects: Int,
        advice: String,
    ): StepResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = StepResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            stageIndex = stageIndex,
            step = FitStep.SELECT,
            grade = FitGrade.GX_REJECT,
            gradeIndex = FitGrade.GX_REJECT.gradeIndex,
            clearanceUm = clearance,
            defectCount = defects,
            stagePass = false,
            expectedMaxUm = 0.0,
            boundaryNote = BOUNDARY_NOTE,
        )
        configured = true
        stage = StepStage.Failed
        return state
    }

    private fun onReset(): StepResolution {
        state = emptyResolution()
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    private fun emptyResolution(): StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        stageIndex = 0,
        step = FitStep.SELECT,
        grade = FitGrade.GX_REJECT,
        gradeIndex = 0,
        clearanceUm = 0.0,
        defectCount = 0,
        stagePass = false,
        expectedMaxUm = 0.0,
        boundaryNote = BOUNDARY_NOTE,
    )

    companion object {
        // 错误码：与 reason 一一对应。
        const val CODE_INVALID_STAGE = 1
        const val CODE_NEGATIVE_CLEARANCE = 2
        const val CODE_NAN_CLEARANCE = 3
        const val CODE_REJECT_GRADE = 4
        const val CODE_STAGE_NOT_MET = 5
        const val CODE_DEFECT_EXCESS = 6

        // 配合间隙边界（μm）：闭界右端归低档。
        const val BOUND_G1 = 30.0
        const val BOUND_G2 = 60.0
        const val BOUND_G3 = 100.0
        const val BOUND_G4 = 150.0

        // 选料瑕疵点数上限：超过即退料，不再进入刨光。
        const val MAX_DEFECTS = 3

        // 边界归属写死口径，随结论带出备查。
        const val BOUNDARY_NOTE = "边界30/60/100/150归低阶：验收取严，临界按更紧档记，150以上拒收"
    }
}

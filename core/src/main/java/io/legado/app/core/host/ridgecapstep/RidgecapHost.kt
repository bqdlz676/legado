package io.legado.app.core.host.ridgecapstep

/**
 * 铺瓦分阶入口（Host 层）。
 *
 * 职责：校验坡角与垄数 → 落档 → 排定五阶工序 → 标注加固、边界工况与注意事项。
 * 不抛业务异常；坏数据落成带错误码的确定结果。
 *
 * 收口取舍：工序清单恒为固定五阶、档级只叠加加固与注意事项，是为了排程表在任何坡角下结构一致，界面渲染与统计不必分档写死；档界就高不就低，达到边界即按高阶防护执行，避免漏做加固；坏数据落错误码但工序仍给全五阶兜底，下游遍历不崩。
 */
class RidgecapHost {

    /**
     * 按坡角给出落档与工序排程。
     *
     * 校验顺序：先 NaN，再坡角区间，最后垄数非负。
     * 为什么垄数放在最后：落档只依赖坡角，垄数是工序规模的辅助量，
     * 即使垄数填错，坡角档级仍可独立给出，错误信息分开标注。
     */
    fun plan(input: RidgecapStepInput): RidgecapStepResult {
        if (RidgecapGuard.hasNaN(input)) {
            return fail(RidgecapErr.ERR_NAN, "坡角未填或为非数值（NaN），无法落档")
        }
        if (!RidgecapGuard.angleInRange(input.angleDeg)) {
            return fail(
                RidgecapErr.ERR_ANGLE,
                "坡角须落在 [0, ${RidgecapConst.MAX_ANGLE_DEG}) 度，当前为 ${input.angleDeg}"
            )
        }
        if (input.ridgeCount < 0) {
            return fail(
                RidgecapErr.ERR_RIDGE,
                "瓦垄数不能为负，当前为 ${input.ridgeCount}"
            )
        }

        val grade = RidgecapGuard.gradeOf(input.angleDeg)
        val reinforcement = RidgecapGuard.needsReinforcement(grade)
        val boundaryHit = RidgecapGuard.isBoundary(input.angleDeg)
        val checklist = RidgecapGuard.checklistFor(grade)
        val hours = RidgecapGuard.estimateHours(input.ridgeCount, grade)
        val minutes = RidgecapGuard.standardMinutes()

        // 二阶影响：档级升高只叠加加固措施与注意事项，工序清单仍是固定五阶；
        // 这样排程表在任何坡角下结构一致，界面渲染与统计都不必分档写死。
        val reinforceNote = if (reinforcement) "；本档须做防滑加固" else "；按常规坐浆施工"
        val boundaryNote = if (boundaryHit) "；恰在档界上，按高阶口径施工" else ""

        return RidgecapStepResult(
            grade = grade,
            steps = RidgecapConst.FULL_STEPS,
            reinforcement = reinforcement,
            boundaryHit = boundaryHit,
            effortCoeff = grade.effortCoeff,
            estimatedManHours = hours,
            stepMinutes = minutes,
            checklist = checklist,
            err = RidgecapErr.OK,
            message = "落${grade.label}（${input.angleDeg} 度）$reinforceNote$boundaryNote"
        )
    }

    /** 便捷重载，直接传坡角与垄数。 */
    fun plan(angleDeg: Double, ridgeCount: Int): RidgecapStepResult =
        plan(RidgecapStepInput(angleDeg, ridgeCount))

    /** 批量排程：逐条独立落档，坏条保留错误码，不拖累其余屋面。 */
    fun planBatch(inputs: List<RidgecapStepInput>): List<RidgecapStepResult> =
        inputs.map { plan(it) }

    /** 只查档级的轻量入口：不排工序，供列表快速标注用。 */
    fun grade(angleDeg: Double): RidgeGrade =
        RidgecapGuard.gradeOf(angleDeg)

    /** 档级是否陡坡及以上，供高危屋面分组。 */
    fun isSteep(grade: RidgeGrade): Boolean = RidgecapGuard.isSteep(grade)

    /** 失败结果：档级给缓坡兜底、工序仍给全五阶，保证下游遍历不崩。 */
    private fun fail(err: RidgecapErr, message: String): RidgecapStepResult =
        RidgecapStepResult(
            grade = RidgeGrade.GENTLE,
            steps = RidgecapConst.FULL_STEPS,
            reinforcement = false,
            boundaryHit = false,
            effortCoeff = RidgeGrade.GENTLE.effortCoeff,
            estimatedManHours = 0.0,
            stepMinutes = 0,
            checklist = emptyList(),
            err = err,
            message = message
        )
}

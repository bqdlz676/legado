package io.legado.app.core.host.presspowderstep

/**
 * 分阶 Host：校验力度量表值，落阶并给出力度区间与边界标记。
 * 约束：非法值返回错误结果不抛异常；量表范围 0–100；边界归属规则见 StepMath。
 *
 * 收口取舍：先拦非有限值再拦量程，NaN 不参与大小比较；量表闭区间 [0,100]，端点等号合法、越界才拒；落阶除末阶左闭右开、末阶闭右，边界值归低阶避免同力度两阶重复判定；边界命中按 epsilon 吸收浮点取整误差；校验失败返回兜底结果不抛异常；批量逐条独立、失败条目不阻断其余。
 */
class PressPowderStepHost {

    /** 校验：先拦非有限值，再拦量程；NaN 不做大小比较，必须先行剔除。 */
    fun validate(force: Double): Int {
        if (!force.isFinite()) return StepError.ERR_NONFINITE
        if (force < 0.0 || force > 100.0) return StepError.ERR_OUT_OF_RANGE
        return StepError.OK
    }

    /** 落阶主入口：校验通过才按力度区间判定，失败返回兜底结果。 */
    fun resolve(input: StepInput): StepResult {
        val code = validate(input.force)
        if (code != StepError.OK) {
            return StepResult.fail(code, messageFor(code, input.force), input.force)
        }
        val stage = StepMath.resolveStage(input.force)
        val boundary = StepMath.isBoundary(input.force)
        return StepResult(
            ok = true,
            errorCode = StepError.OK,
            stage = stage,
            force = input.force,
            bandLabel = "${stage.forceLow}-${stage.forceHigh}",
            boundaryHit = boundary,
            message = stage.note
        )
    }

    /** 便捷重载：只传力度即可落阶，hint 留空。 */
    fun resolve(force: Double): StepResult = resolve(StepInput(force))

    /** 工序推进：当前阶的下一阶；起模阶之后原地停留，返回值非空。 */
    fun advance(current: PowderStage): PowderStage = StepMath.nextStage(current)

    /** 力度区间查询：供上层在界面上展示当前阶允许的力度范围。 */
    fun bandOf(stage: PowderStage): Pair<Double, Double> =
        stage.forceLow to stage.forceHigh

    /** 批量落阶：逐条独立判定，失败条目不阻断其余条目。 */
    fun resolveAll(forces: List<Double>): List<StepResult> =
        forces.map { resolve(it) }

    /** 统计某一工序在样本中出现的次数，供工艺复盘看工序分布。 */
    fun countStage(results: List<StepResult>, stage: PowderStage): Int =
        results.count { it.ok && it.stage == stage }

    private fun messageFor(code: Int, force: Double): String = when (code) {
        StepError.ERR_NONFINITE -> "力度 $force 为 NaN 或无穷大，无法落阶"
        StepError.ERR_OUT_OF_RANGE -> "力度 $force 超出 0-100 量表"
        else -> "未知错误"
    }

    /** 全程工序排程：五阶顺序与累计用时，供实操对照节奏。 */
    fun schedule(): List<StepSchedule> = StepMath.schedule()

    /** 推进明细：下一阶及力度变化量；末阶原地停留，力度差记零。 */
    fun advanceDetail(current: PowderStage): StepAdvance {
        val next = StepMath.nextStage(current)
        val delta = next.forceLow - current.forceLow
        val note = if (next == current) "已到末阶，原地停留" else "推进一阶，力度抬升"
        return StepAdvance(from = current, to = next, forceDelta = delta, note = note)
    }

    /** 提示工序是否与落阶一致：hint 为 -1 表示未传提示，直接视为一致。 */
    fun hintMatches(input: StepInput): Boolean {
        if (input.hint < 0) return true
        return resolve(input).stage.index == input.hint
    }

    /** 提示不一致条数：上层传入的期望工序与实际落阶不符的样本数。 */
    fun mismatchCount(inputs: List<StepInput>): Int =
        inputs.count { !hintMatches(it) }

    /** 全程计划用时：五阶时长合计，排程为空时记零。 */
    fun totalPlannedSeconds(): Int =
        schedule().sumOf { it.durationSec }

    /** 工序顺序校验：样本工序下标须非递减，出现回流判非法。 */
    fun sequenceValid(indices: List<Int>): Boolean = StepMath.sequenceValid(indices)

    /** 两阶之间计划用时：from 到 to 含两端；to 早于 from 时记零。 */
    fun plannedBetween(from: PowderStage, to: PowderStage): Int {
        if (to.index < from.index) return 0
        var sum = 0
        for (stage in PowderStage.entries) {
            if (stage.index >= from.index && stage.index <= to.index) {
                sum += StepMath.durationOf(stage)
            }
        }
        return sum
    }

    /** 区间力度中点：界面刻度居中用，与排程档位同源。 */
    fun bandMid(stage: PowderStage): Double = StepMath.bandMid(stage)
}

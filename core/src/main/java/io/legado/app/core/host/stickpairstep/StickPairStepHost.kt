package io.legado.app.core.host.stickpairstep

/**
 * 配双分阶入口（Host 层）。
 *
 * 职责：串联校验、求差、落阶；对外只暴露 classify。
 * 二阶影响：批量统计与工序看板都按 stageIndex 聚合，
 * 错误件必须落 stageIndex=0 的确定对象，不能返回 null 或抛异常。
 */
object StickPairStepHost {

    /**
     * 对一组头尾径做分阶注记。
     * 幂等：纯函数，不读写可变状态，同一入参多次调用结果一致。
     */
    fun classify(input: StickPairStepInput): StickPairStepResult {
        val code = StickPairStepModel.validate(input)
        if (code != StepCode.OK) {
            return StickPairStepResult(
                code = code,
                stageIndex = 0,
                stageName = "",
                stageNote = "",
                deltaMm = Double.NaN,
                bandLower = 0.0,
                bandUpper = 0.0,
                boundaryHit = false,
                message = StickPairStepModel.messageFor(code)
            )
        }
        val delta = StickPairStepModel.delta(input)
        return StickPairStepModel.classify(delta)
    }

    /** 散值重载：口径与对象重载一致。 */
    fun classify(headMm: Double, tailMm: Double): StickPairStepResult {
        return classify(StickPairStepInput(headMm, tailMm))
    }
}

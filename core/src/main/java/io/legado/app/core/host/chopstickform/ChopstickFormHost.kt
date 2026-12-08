package io.legado.app.core.host.chopstickform

/**
 * 筷身形制注记入口（Host 层）。
 *
 * 职责：把 Model 的校验与计算串成一次确定调用，对外只暴露 evaluate。
 * 二阶影响：上层排序、统计、落盘都依赖本层返回的非空结果对象；
 * 因此任何坏入参都必须落成带错误码的结果，而不是抛异常或返回 null。
 */
object ChopstickFormHost {

    /**
     * 对一组筷身参数做形制注记。
     *
     * 流程：先 validate；通过则派生握持区、单双耗料、递减率及周长锥度净重；
     * 不通过则派生量按零值落位，message 标明错误原因。
     * 幂等：同一入参多次调用结果一致，函数内不读写可变状态。
     */
    fun evaluate(input: ChopstickFormInput): ChopstickFormResult {
        val code = ChopstickFormModel.validate(input)
        if (code != FormCode.OK) {
            return ChopstickFormResult(
                code = code,
                lengthMm = input.lengthMm,
                headMm = input.headMm,
                tailMm = input.tailMm,
                gripLengthMm = 0.0,
                singleVolumeMm3 = 0.0,
                pairVolumeMm3 = 0.0,
                taperRate = 0.0,
                diameterDropMm = 0.0,
                headCircumferenceMm = 0.0,
                tailCircumferenceMm = 0.0,
                lengthToDiameterRatio = 0.0,
                taperAngleDeg = 0.0,
                singleMassG = 0.0,
                pairMassG = 0.0,
                message = ChopstickFormModel.messageFor(code)
            )
        }

        val grip = ChopstickFormModel.gripLength(input.lengthMm)
        val single = ChopstickFormModel.singleVolume(input.lengthMm, input.headMm, input.tailMm)
        val pair = ChopstickFormModel.pairVolume(single)
        val taper = ChopstickFormModel.taperRate(input.headMm, input.tailMm)
        val drop = ChopstickFormModel.diameterDrop(input.headMm, input.tailMm)
        val headCirc = ChopstickFormModel.circumference(input.headMm)
        val tailCirc = ChopstickFormModel.circumference(input.tailMm)
        val ldr = ChopstickFormModel.lengthToDiameterRatio(input.lengthMm, input.headMm)
        val angle = ChopstickFormModel.taperAngleDeg(input.lengthMm, input.headMm, input.tailMm)
        val singleMass = ChopstickFormModel.roundMass(ChopstickFormModel.singleMass(single))
        val pairMass = ChopstickFormModel.roundMass(ChopstickFormModel.pairMass(singleMass))

        return ChopstickFormResult(
            code = FormCode.OK,
            lengthMm = input.lengthMm,
            headMm = input.headMm,
            tailMm = input.tailMm,
            gripLengthMm = grip,
            singleVolumeMm3 = single,
            pairVolumeMm3 = pair,
            taperRate = taper,
            diameterDropMm = drop,
            headCircumferenceMm = headCirc,
            tailCircumferenceMm = tailCirc,
            lengthToDiameterRatio = ldr,
            taperAngleDeg = angle,
            singleMassG = singleMass,
            pairMassG = pairMass,
            message = ChopstickFormModel.messageFor(FormCode.OK)
        )
    }

    /**
     * 便捷重载：直接传三个数值，内部组装入参对象。
     * 适用条件：调用方手上是散值而非对象时使用；校验口径与 evaluate 完全一致。
     */
    fun evaluate(lengthMm: Double, headMm: Double, tailMm: Double): ChopstickFormResult {
        return evaluate(ChopstickFormInput(lengthMm, headMm, tailMm))
    }
}

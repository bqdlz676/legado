package io.legado.app.core.host.stonechimestep

/**
 * 落阶判定入口（Host 层）。
 * 职责：值域与数值校验 → 错误码分派 → 调用纯函数出落阶快照。
 * 约束：非法入参返回错误态 Model，不抛异常、不返回 null。
 */
class StonechimeStepHost {

    /**
     * 主入口：在 [domainMin, domainMax] 上把 value 判到五阶之一。
     * 校验顺序：非有限数 → 值域颠倒 → 越下界 → 越上界，顺序写死便于回源。
     */
    fun classify(value: Double, domainMin: Double, domainMax: Double): StonechimeStepModel {
        val code = validate(value, domainMin, domainMax)
        if (code != StonechimeStepModel.CODE_OK) {
            return StonechimeStepModel.failure(value, domainMin, domainMax, code, messageOf(code))
        }
        val order = StonechimeStepMath.resolveOrder(value, domainMin, domainMax)
        val step = StonechimeStep.byOrder(order)
        val (low, high) = StonechimeStepMath.bounds(order, domainMin, domainMax)
        return StonechimeStepModel(
            value = value,
            domainMin = domainMin,
            domainMax = domainMax,
            stepOrder = order,
            stepTitle = step?.title ?: "",
            lowBound = low,
            highBound = high,
            errorCode = StonechimeStepModel.CODE_OK,
            errorMessage = "ok"
        )
    }

    /** 校验只出错误码；边界等值是否归属由 Math 层按左闭右开口径处理。 */
    fun validate(value: Double, domainMin: Double, domainMax: Double): Int {
        if (!value.isFinite() || !domainMin.isFinite() || !domainMax.isFinite()) {
            return StonechimeStepModel.CODE_NON_FINITE
        }
        if (domainMax <= domainMin) {
            return StonechimeStepModel.CODE_DOMAIN_INVALID
        }
        if (value < domainMin) {
            return StonechimeStepModel.CODE_BELOW_MIN
        }
        if (value > domainMax) {
            return StonechimeStepModel.CODE_ABOVE_MAX
        }
        return StonechimeStepModel.CODE_OK
    }

    /** 错误码到注记文案的固定映射。 */
    private fun messageOf(code: Int): String = when (code) {
        StonechimeStepModel.CODE_DOMAIN_INVALID -> "定义域上界必须大于下界"
        StonechimeStepModel.CODE_BELOW_MIN -> "数值低于定义域下界"
        StonechimeStepModel.CODE_ABOVE_MAX -> "数值高于定义域上界"
        StonechimeStepModel.CODE_NON_FINITE -> "存在 NaN 或无穷值"
        else -> "未知错误"
    }

    /**
     * 批量落阶：逐条判定，单条失败不影响其余条目。
     * 为什么保留错误条目：Stats 需要按阶与按错误双口径计数，不能静默丢弃。
     */
    fun classifyAll(values: List<Double>, domainMin: Double, domainMax: Double): List<StonechimeStepModel> =
        values.map { classify(it, domainMin, domainMax) }

    /** 注记短句：有效快照给出阶名与阶内位置，错误态只回说明。 */
    fun describe(model: StonechimeStepModel): String {
        if (!model.isValid) {
            return "落阶未通过：${model.errorMessage}"
        }
        val ratio = StonechimeStepMath.withinStepRatio(
            model.stepOrder,
            model.value,
            model.domainMin,
            model.domainMax
        )
        return "落${model.stepTitle}阶，阶内位置 ${"%.2f".format(ratio)}"
    }

    /** 导出五阶边界表；值域非法时返回空表，不抛异常。 */
    fun boundaryTable(domainMin: Double, domainMax: Double): List<StonechimeStepBound> {
        if (!domainMin.isFinite() || !domainMax.isFinite() || domainMax <= domainMin) {
            return emptyList()
        }
        return StonechimeStepMath.boundaryTable(domainMin, domainMax)
    }

    /**
     * 阶序轮转快照：在原快照阶号上平移 delta 阶，阶名与边界随之更新。
     * 错误态原样返回，不做轮转；值域沿用原快照，保证边界可复算。
     */
    fun rotate(model: StonechimeStepModel, delta: Int): StonechimeStepModel {
        if (!model.isValid) {
            return model
        }
        val order = StonechimeStepMath.rotateOrder(model.stepOrder, delta)
        val step = StonechimeStep.byOrder(order)
        val (low, high) = StonechimeStepMath.bounds(order, model.domainMin, model.domainMax)
        return model.copy(
            stepOrder = order,
            stepTitle = step?.title ?: "",
            lowBound = low,
            highBound = high
        )
    }

    /** 按序号取阶名；越界返回空串，不抛异常。 */
    fun stepTitleOf(order: Int): String = StonechimeStep.byOrder(order)?.title ?: ""
}

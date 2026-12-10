package io.legado.app.core.host.chimeframeform

/**
 * 架形测算入口（Host 层）。
 * 职责：入参校验 → 错误码分派 → 调用纯函数出快照。
 * 约束：任何非法入参都返回错误态 Model，不抛异常、不返回 null。
 */
class ChimeframeFormHost {

    /**
     * 主入口：给定架长、架高、枚数，产出一份不可变测算快照。
     * 校验顺序先排非有限数，再排三维非法，最后量程；顺序写死，便于回源对照。
     */
    fun evaluate(lengthMm: Double, heightMm: Double, bellCount: Int): ChimeframeFormModel {
        val code = validate(lengthMm, heightMm, bellCount)
        if (code != ChimeframeFormModel.CODE_OK) {
            return ChimeframeFormModel.failure(lengthMm, heightMm, bellCount, code, messageOf(code))
        }
        val spacing = ChimeframeFormMath.spacing(lengthMm, bellCount)
        val stiffness = ChimeframeFormMath.stiffness(lengthMm, heightMm, bellCount)
        val utilization = ChimeframeFormMath.utilization(lengthMm, bellCount)
        return ChimeframeFormModel(
            frameLengthMm = lengthMm,
            frameHeightMm = heightMm,
            bellCount = bellCount,
            perBellSpacingMm = spacing,
            frameStiffness = stiffness,
            hangerFaceUtilization = utilization,
            errorCode = ChimeframeFormModel.CODE_OK,
            errorMessage = "ok"
        )
    }

    /** 校验只返回错误码，不携带文案，便于 Stats 按码聚合。 */
    fun validate(lengthMm: Double, heightMm: Double, bellCount: Int): Int {
        // 先拦非有限数：NaN 与无穷参与后续除法会把污染带进派生量，必须最先剔除。
        if (!lengthMm.isFinite() || !heightMm.isFinite()) {
            return ChimeframeFormModel.CODE_NON_FINITE
        }
        if (lengthMm <= 0.0) {
            return ChimeframeFormModel.CODE_LENGTH_INVALID
        }
        if (heightMm <= 0.0) {
            return ChimeframeFormModel.CODE_HEIGHT_INVALID
        }
        if (bellCount <= 0) {
            return ChimeframeFormModel.CODE_COUNT_INVALID
        }
        // 量程闸：极巨尺寸或枚数直接拒绝，防止刚度、利用率被放到无意义区间。
        if (lengthMm > ChimeframeFormModel.MAX_DIMENSION_MM ||
            heightMm > ChimeframeFormModel.MAX_DIMENSION_MM ||
            bellCount > ChimeframeFormModel.MAX_BELL_COUNT
        ) {
            return ChimeframeFormModel.CODE_OUT_OF_RANGE
        }
        return ChimeframeFormModel.CODE_OK
    }

    /** 错误码到注记文案的固定映射；文案只做解释，不参与计算。 */
    private fun messageOf(code: Int): String = when (code) {
        ChimeframeFormModel.CODE_LENGTH_INVALID -> "架长必须为正"
        ChimeframeFormModel.CODE_HEIGHT_INVALID -> "架高必须为正"
        ChimeframeFormModel.CODE_COUNT_INVALID -> "编钟枚数必须为正"
        ChimeframeFormModel.CODE_NON_FINITE -> "存在 NaN 或无穷值"
        ChimeframeFormModel.CODE_OUT_OF_RANGE -> "超出量程上限"
        else -> "未知错误"
    }

    /**
     * 注记文案：把快照翻译成可读短句，供展示层挂起使用。
     * 错误态只回错误说明，不拼派生量，避免把零值误读成测算结果。
     */
    fun describe(model: ChimeframeFormModel): String {
        if (!model.isValid) {
            return "测算未通过：${model.errorMessage}"
        }
        return "架长 ${model.frameLengthMm} mm，枚数 ${model.bellCount}，" +
            "均距 ${"%.2f".format(model.perBellSpacingMm)} mm，" +
            "刚度 ${"%.3f".format(model.frameStiffness)}，" +
            "利用率 ${"%.2f".format(model.hangerFaceUtilization)}"
    }

    /**
     * 复核单次快照是否自洽：派生量落在 [0,1] 或非负，错误态派生量必须为零。
     * 为什么单独提供：Stats 与验收层可复用同一把尺子，不各自写一遍区间判断。
     */
    fun isConsistent(model: ChimeframeFormModel): Boolean {
        if (!model.isValid) {
            return model.perBellSpacingMm == 0.0 &&
                model.frameStiffness == 0.0 &&
                model.hangerFaceUtilization == 0.0
        }
        return model.perBellSpacingMm >= 0.0 &&
            model.frameStiffness in 0.0..1.0 &&
            model.hangerFaceUtilization in 0.0..1.0
    }

    /**
     * 在有效快照上出评级注记；错误态返回定级 0 的空评，不派生比值。
     * 为什么错误态也返回对象：调用方无需判空，按 grade==0 识别未评级即可。
     */
    fun assess(model: ChimeframeFormModel): ChimeframeAssess {
        if (!model.isValid) {
            return ChimeframeAssess(
                stiffnessGrade = 0,
                heightSpanRatio = 0.0,
                clearanceMm = 0.0,
                clearanceRatio = 0.0,
                comment = "未通过测算，暂不评级"
            )
        }
        val ratio = ChimeframeFormMath.heightSpanRatio(model.frameLengthMm, model.frameHeightMm)
        val gap = ChimeframeFormMath.clearanceMm(model.frameLengthMm, model.bellCount)
        val gapRatio = ChimeframeFormMath.clearanceRatio(model.frameLengthMm, model.bellCount)
        return ChimeframeAssess(
            stiffnessGrade = ChimeframeAssessMath.gradeOf(model.frameStiffness),
            heightSpanRatio = ratio,
            clearanceMm = gap,
            clearanceRatio = gapRatio,
            comment = ChimeframeAssessMath.commentOf(gapRatio)
        )
    }

    /**
     * 逐条校验消息列表：把所有未过项列出来，供注记层一次性展示。
     * 与 validate 的差别：validate 只出首个错误码，本方法收集全部问题。
     */
    fun auditMessages(lengthMm: Double, heightMm: Double, bellCount: Int): List<String> {
        val messages = mutableListOf<String>()
        if (!lengthMm.isFinite() || !heightMm.isFinite()) {
            messages.add("存在 NaN 或无穷值")
        }
        if (lengthMm.isFinite() && lengthMm <= 0.0) {
            messages.add("架长必须为正")
        }
        if (heightMm.isFinite() && heightMm <= 0.0) {
            messages.add("架高必须为正")
        }
        if (bellCount <= 0) {
            messages.add("编钟枚数必须为正")
        }
        if (lengthMm > ChimeframeFormModel.MAX_DIMENSION_MM ||
            heightMm > ChimeframeFormModel.MAX_DIMENSION_MM ||
            bellCount > ChimeframeFormModel.MAX_BELL_COUNT
        ) {
            messages.add("超出量程上限")
        }
        return messages
    }
}

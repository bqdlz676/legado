package io.legado.app.core.host.flambeform

// Host 是形制推算的执行层：先校验入参，再归一化，最后按窑业经验公式出三项指标。
// 为什么校验排在计算之前：任何越界或 NaN 都不能进入归一化分母，否则除零或污染量纲。
// 适用条件：输入量纲与 Bounds 注释一致；纯函数，不读外部状态，同一份输入两次结果相等。

/** 内部借用 Bounds 的别名，避免每行重复写全限定名；取值仍来自同一常量源。 */
private val thickMin = FlambeFormBounds.THICKNESS_MIN_MM
private val thickMax = FlambeFormBounds.THICKNESS_MAX_MM
private val colorMin = FlambeFormBounds.COLORANT_MIN_PERCENT
private val colorMax = FlambeFormBounds.COLORANT_MAX_PERCENT
private val spreadMin = FlambeFormBounds.SPREAD_MIN_C
private val spreadMax = FlambeFormBounds.SPREAD_MAX_C

/** 釉层形制执行入口。越界返回错误码与钳制兜底值，全程不抛异常、不做除零。 */
class FlambeFormHost {

    /**
     * 推算单块釉样。
     * 校验顺序：先判 NaN（三项任一非数值即 ALL_NAN），再按厚度、着色剂、温差逐项判越界；
     * 之所以 NaN 优先，是因为 NaN 参与区间比较恒为 false，若后置会被误判成合法下界。
     */
    fun evaluate(input: FlambeFormInput): FlambeFormOutput {
        val nanFlags = listOf(
            input.glazeThicknessMm.isNaN(),
            input.colorantPercent.isNaN(),
            input.kilnTempSpreadC.isNaN()
        )
        if (nanFlags.any { it }) {
            return FlambeFormOutput(0.0, 0.0, 0.0, FlambeFormError.ALL_NAN)
        }
        if (!inRange(input.glazeThicknessMm, thickMin, thickMax)) {
            return FlambeFormOutput(0.0, 0.0, 0.0, FlambeFormError.THICKNESS_INVALID)
        }
        if (!inRange(input.colorantPercent, colorMin, colorMax)) {
            return FlambeFormOutput(0.0, 0.0, 0.0, FlambeFormError.COLORANT_INVALID)
        }
        if (!inRange(input.kilnTempSpreadC, spreadMin, spreadMax)) {
            return FlambeFormOutput(0.0, 0.0, 0.0, FlambeFormError.SPREAD_INVALID)
        }
        return compute(input)
    }

    /** 批量推算；逐项独立求值，单项越界不拖累整批，结果顺序与输入一致。 */
    fun evaluateAll(inputs: List<FlambeFormInput>): List<FlambeFormOutput> {
        return inputs.map { evaluate(it) }
    }

    /**
     * 出具判定结论：先算指标，再按阈值落深度档与风险档，最后拼一句画像。
     * 非法样也出结论：分档按兜底零值落浅 / 低档，画像标注待复测，不抛异常。
     */
    fun verdict(input: FlambeFormInput): FlambeFormVerdict {
        val output = evaluate(input)
        val depthBand = depthBandOf(output.colorDepth)
        val dripBand = dripBandOf(output.dripRisk)
        val profile = buildProfile(input, output)
        return FlambeFormVerdict(output, depthBand, dripBand, profile)
    }

    /**
     * 两块釉样逐项对比。
     * 两侧都合法才比较；任一侧非法时 bothValid=false，三个方向标记均为 false，避免兜底值参与排名。
     */
    fun compare(first: FlambeFormOutput, second: FlambeFormOutput): FlambeFormComparison {
        val bothValid = first.errorCode == FlambeFormError.OK &&
            second.errorCode == FlambeFormError.OK
        if (!bothValid) {
            return FlambeFormComparison(false, false, false, false)
        }
        return FlambeFormComparison(
            firstDeeper = first.colorDepth > second.colorDepth,
            firstRiskier = first.dripRisk > second.dripRisk,
            firstDiffWider = first.colorDiffRange > second.colorDiffRange,
            bothValid = true
        )
    }

    /** 批内最深样；无合法样返回 null（由调用方判空，非法样不参与极值）。 */
    fun deepest(outputs: List<FlambeFormOutput>): FlambeFormOutput? {
        return outputs.filter { it.errorCode == FlambeFormError.OK }.maxByOrNull { it.colorDepth }
    }

    /** 批内淌釉风险最高样；无合法样返回 null。 */
    fun riskiest(outputs: List<FlambeFormOutput>): FlambeFormOutput? {
        return outputs.filter { it.errorCode == FlambeFormError.OK }.maxByOrNull { it.dripRisk }
    }

    /** 深度落档：从高档往低档比，命中即归；阈值与枚举 lowerBound 一一对应。 */
    private fun depthBandOf(depth: Double): FlambeDepthBand {
        return when {
            depth >= FlambeDepthBand.RICH.lowerBound -> FlambeDepthBand.RICH
            depth >= FlambeDepthBand.DEEP.lowerBound -> FlambeDepthBand.DEEP
            depth >= FlambeDepthBand.MID.lowerBound -> FlambeDepthBand.MID
            else -> FlambeDepthBand.PALE
        }
    }

    /** 风险落档：同样从高档往低档比；极高档提示薄施釉复测。 */
    private fun dripBandOf(risk: Double): FlambeDripBand {
        return when {
            risk >= FlambeDripBand.SEVERE.lowerBound -> FlambeDripBand.SEVERE
            risk >= FlambeDripBand.HIGH.lowerBound -> FlambeDripBand.HIGH
            risk >= FlambeDripBand.MEDIUM.lowerBound -> FlambeDripBand.MEDIUM
            else -> FlambeDripBand.LOW
        }
    }

    /**
     * 画像文本：把厚度、着色剂、温差三项原始量与结论档位拼成一句可读描述。
     * 非法样明确写出待复测，不把兜底零值说成真实薄釉。
     */
    private fun buildProfile(input: FlambeFormInput, output: FlambeFormOutput): String {
        if (output.errorCode != FlambeFormError.OK) {
            return "形制待复测：错误码 ${output.errorCode.name}，原始厚度 ${input.glazeThicknessMm}，" +
                "着色剂 ${input.colorantPercent}，温差 ${input.kilnTempSpreadC}"
        }
        val depthBand = depthBandOf(output.colorDepth).label
        val dripBand = dripBandOf(output.dripRisk).label
        return "釉厚 ${round2(input.glazeThicknessMm)} mm，着色剂 ${round2(input.colorantPercent)}%，" +
            "温差 ${round2(input.kilnTempSpreadC)}℃；呈色${depthBand}，流釉风险${dripBand}"
    }

    /**
     * 合法入参的核心公式。
     * 归一化把三项分别压到 0–1，分母为上下界之差；常量差不为零，但仍写守卫，防止日后改常量时误除零。
     */
    private fun compute(input: FlambeFormInput): FlambeFormOutput {
        val t = normalize(input.glazeThicknessMm, thickMin, thickMax)
        val c = normalize(input.colorantPercent, colorMin, colorMax)
        val s = normalize(input.kilnTempSpreadC, spreadMin, spreadMax)

        // 呈色深度：釉厚与着色剂是发色主因（各 0.45），温差只轻微扰动深度（0.10）。
        // 理由：色料熔入釉层的量主要由厚度与添加量决定，温差通过流动性间接影响，权重放低。
        val depth = clamp01(0.45 * t + 0.45 * c + 0.10 * s) * 100.0

        // 流釉风险：厚度项按平方增长——熔融物受重力下坠，越厚淌得越快，非线性比线性更贴窑况；
        // 温差项 0.30 加速流淌，着色剂 0.10 少量促熔。三项相加后钳到 0–1。
        val risk = clamp01(0.60 * t * t + 0.30 * s + 0.10 * c) * 100.0

        // 色差范围：温差是色差主因（1.8 倍归一化值），着色剂分布不均次之（0.4），釉厚局部不均再次（0.2）。
        // 单位为 ΔE 估计量，不做设备色度校准；样本间比较时同口径即可。
        val diff = s * 1.8 * 100.0 + c * 0.4 * 100.0 + t * 0.2 * 100.0

        return FlambeFormOutput(
            colorDepth = round2(depth),
            dripRisk = round2(risk),
            colorDiffRange = round2(clamp(diff, 0.0, 100.0)),
            errorCode = FlambeFormError.OK
        )
    }

    /** 闭区间判定；NaN 在进入本函数前已被拦截，这里只做普通大小比较。 */
    private fun inRange(value: Double, min: Double, max: Double): Boolean {
        return value >= min && value <= max
    }

    /** 归一化到 0–1；分母守卫为零（上下界相等）时回落 0.5，表示处于中位，避免除零。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        val span = max - min
        if (span <= 0.0) return 0.5
        return clamp01((value - min) / span)
    }

    private fun clamp01(value: Double): Double {
        return clamp(value, 0.0, 1.0)
    }

    private fun clamp(value: Double, min: Double, max: Double): Double {
        return when {
            value < min -> min
            value > max -> max
            else -> value
        }
    }

    /** 保留两位小数：展示层不暴露浮点长尾；归一化比较仍用原始值，舍入只发生在出口。 */
    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}

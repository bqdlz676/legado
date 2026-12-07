package io.legado.app.core.host.jadepolishform

/**
 * 坯料形制测算 Host。
 * 为什么这样算：先按三维得坯料体积，再按器形保留系数得成器体积，
 * 去料量为两者之差；工时由去料量除以随硬度衰减的去除速率得到。
 * 适用条件：莫氏硬度 1–10、尺寸为正、器形在表内；越界返回错误码，不抛异常。
 */

/** 器形保留系数表：成器体积占坯料体积之比，不同器形去料余量不同。 */
object JadepolishformShapes {
    // 平安扣：内外圈掏芯去料较多，保留中等
    private val retention: Map<String, Double> = mapOf(
        "disc" to 0.62,
        "plaque" to 0.70,
        "ring" to 0.55,
        "pendant" to 0.66,
        "bead" to 0.48
    )

    /** 按编码取保留系数；未知器形返回 null，由 Host 转成错误码。 */
    fun coefficient(code: String): Double? = retention[code]

    /** 判断器形是否在册，供测试与兜底分支复用。 */
    fun known(code: String): Boolean = retention.containsKey(code)
}

/** 形制测算执行器：无状态，可并发复用，重复入参得到相同结果（幂等）。 */
class JadepolishformHost {

    // 基准去除速率：每小时可磨除的坯料体积（mm³/h），取常见手作琢磨的中位水平
    private val baseRateMm3PerHour = 120.0

    // 硬度折减系数：莫氏硬度每升高一档，去除速率按比例衰减，避免硬料被算成快工
    private val hardnessFactor = 0.18

    // 莫氏硬度合法区间：低于 1 过软不像玉，高于 10 超出常见宝玉石刻度
    private val hardnessMin = 1.0
    private val hardnessMax = 10.0

    /**
     * 测算单件坯料。
     * 校验顺序固定为 NaN → 负尺寸 → 零尺寸 → 硬度 → 器形，
     * 先拦污染值再拦非法值，避免 NaN 参与比较后判出错误分支。
     */
    fun evaluate(input: JadepolishformInput): JadepolishformResult {
        // NaN 最先拦下：NaN 参与乘法与比较会污染全链路，必须在任何算术之前排除
        if (input.lengthMm.isNaN() || input.widthMm.isNaN() ||
            input.thicknessMm.isNaN() || input.hardnessMohs.isNaN()
        ) {
            return fail(JadepolishformError.INPUT_NAN, "存在 NaN 入参")
        }
        // 负尺寸几何不成立，先于零尺寸判定：负数是非法，零是缺料，错误码分开
        if (input.lengthMm < 0.0 || input.widthMm < 0.0 || input.thicknessMm < 0.0) {
            return fail(JadepolishformError.DIM_NEGATIVE, "坯料尺寸为负")
        }
        // 任一尺寸为零则体积为零，成器率无定义，按缺料兜底
        if (input.lengthMm == 0.0 || input.widthMm == 0.0 || input.thicknessMm == 0.0) {
            return fail(JadepolishformError.DIM_NON_POSITIVE, "坯料尺寸为零")
        }
        // 硬度越界不折算，直接报错，防止把异常硬度带进速率公式
        if (input.hardnessMohs < hardnessMin || input.hardnessMohs > hardnessMax) {
            return fail(JadepolishformError.HARDNESS_RANGE, "硬度超出莫氏 1–10")
        }
        // 器形不在表内则无法查保留系数，按未知器形兜底
        val retention = JadepolishformShapes.coefficient(input.shapeCode)
            ?: return fail(JadepolishformError.SHAPE_UNKNOWN, "未知器形 ${input.shapeCode}")

        val initialVolume = input.lengthMm * input.widthMm * input.thicknessMm
        // 体积为零再兜底一次：排除长宽厚极小相乘后下溢为零的边界
        if (initialVolume <= 0.0) {
            return fail(JadepolishformError.DIM_NON_POSITIVE, "坯料体积为零")
        }

        val finalVolume = initialVolume * retention
        val removableVolume = initialVolume - finalVolume
        // 去除速率随硬度衰减；分母 1+因子×硬度 恒大于零，天然防除零
        val rate = baseRateMm3PerHour / (1.0 + hardnessFactor * input.hardnessMohs)
        // 去料量非正说明保留系数≥1，工时记零；速率分母已恒正，不再二次判零
        val workHours = if (removableVolume > 0.0) removableVolume / rate else 0.0
        // 成器率以初始体积为分母，此处 initialVolume 已判 >0，除零不可能发生
        val yieldRate = if (initialVolume > 0.0) finalVolume / initialVolume else 0.0

        return JadepolishformResult(
            ok = true,
            errorCode = JadepolishformError.OK,
            message = "测算完成",
            initialVolumeMm3 = initialVolume,
            finalVolumeMm3 = finalVolume,
            removableVolumeMm3 = removableVolume,
            workHours = workHours,
            yieldRate = yieldRate
        )
    }

    /** 统一构造失败对象：零值兜底，字段非空，供各校验分支复用。 */
    private fun fail(code: Int, message: String): JadepolishformResult =
        JadepolishformResult(
            ok = false,
            errorCode = code,
            message = message,
            initialVolumeMm3 = 0.0,
            finalVolumeMm3 = 0.0,
            removableVolumeMm3 = 0.0,
            workHours = 0.0,
            yieldRate = 0.0
        )

    /**
     * 公开去除速率：按硬度折减后返回 mm³/h。
     * 为什么单独暴露：Stats 与上层可在不重算工时的前提下复核速率；
     * NaN 硬度记零速率，越界硬度先夹紧再折减，避免极端值放大速率。
     */
    fun removalRate(hardnessMohs: Double): Double {
        if (hardnessMohs.isNaN()) return 0.0
        val safeHardness = hardnessMohs.coerceIn(hardnessMin, hardnessMax)
        return baseRateMm3PerHour / (1.0 + hardnessFactor * safeHardness)
    }

    /** 硬度档位描述：只做文本归类，返回偏软/中等/偏硬。 */
    fun describeHardness(hardnessMohs: Double): String =
        HardnessBand.of(hardnessMohs).label

    /** 体积分级描述：按初始体积落小料/中料/大料档。 */
    fun describeVolume(initialVolumeMm3: Double): String =
        VolumeGrade.of(initialVolumeMm3).label

    /**
     * 成器等级：按成器率分优/良/平三档，供上层标记料质。
     * 阈值写死：≥0.65 优，≥0.50 良，其余平；边界归属与区间左闭右开一致。
     */
    fun describeYield(yieldRate: Double): String = when {
        yieldRate >= 0.65 -> "优"
        yieldRate >= 0.50 -> "良"
        else -> "平"
    }

    /** 单件单位体积工时：工时除以成器体积，判断琢磨是否费工；成器体积非正记零。 */
    fun hoursPerFinalVolume(result: JadepolishformResult): Double {
        if (!result.ok || result.finalVolumeMm3 <= 0.0) return 0.0
        return result.workHours / result.finalVolumeMm3
    }

    /** 按器形取保留系数；未知器形返回零，由调用方按未知器形兜底。 */
    fun retentionOf(shapeCode: String): Double =
        JadepolishformShapes.coefficient(shapeCode) ?: 0.0

    /**
     * 坯料宽厚比：最长边除以最短边，判断料形是否扁薄或方整。
     * 为什么需要：扁薄料在细琢阶段易崩边，比值是下料前的参考项；
     * 最短边非正记 1.0 兜底，杜绝除零。
     */
    fun aspectRatio(lengthMm: Double, widthMm: Double, thicknessMm: Double): Double {
        val sides = listOf(lengthMm, widthMm, thicknessMm)
        val positive = sides.filter { it > 0.0 }
        if (positive.isEmpty()) return 1.0
        val longest = positive.maxOrNull() ?: 1.0
        val shortest = positive.minOrNull() ?: 1.0
        if (shortest <= 0.0) return 1.0
        return longest / shortest
    }

    /**
     * 收集全部校验问题而非只返第一条。
     * 为什么这样做：上层表单需要一次标出尺寸、硬度、器形各处问题，
     * 故逐条累加；NaN 单独成条，避免与越界条目混在一起。
     */
    fun validate(input: JadepolishformInput): List<JadepolishformIssue> {
        val issues = mutableListOf<JadepolishformIssue>()

        if (input.lengthMm.isNaN() || input.widthMm.isNaN() ||
            input.thicknessMm.isNaN() || input.hardnessMohs.isNaN()
        ) {
            issues.add(JadepolishformIssue(JadepolishformError.INPUT_NAN, "存在 NaN 入参"))
        }
        if (input.lengthMm < 0.0 || input.widthMm < 0.0 || input.thicknessMm < 0.0) {
            issues.add(JadepolishformIssue(JadepolishformError.DIM_NEGATIVE, "坯料尺寸为负"))
        }
        if (!input.lengthMm.isNaN() && !input.widthMm.isNaN() && !input.thicknessMm.isNaN()) {
            if (input.lengthMm == 0.0 || input.widthMm == 0.0 || input.thicknessMm == 0.0) {
                issues.add(JadepolishformIssue(JadepolishformError.DIM_NON_POSITIVE, "坯料尺寸为零"))
            }
        }
        if (!input.hardnessMohs.isNaN() &&
            (input.hardnessMohs < hardnessMin || input.hardnessMohs > hardnessMax)
        ) {
            issues.add(JadepolishformIssue(JadepolishformError.HARDNESS_RANGE, "硬度超出莫氏 1–10"))
        }
        if (!JadepolishformShapes.known(input.shapeCode)) {
            issues.add(JadepolishformIssue(JadepolishformError.SHAPE_UNKNOWN, "未知器形 ${input.shapeCode}"))
        }
        return issues
    }
}

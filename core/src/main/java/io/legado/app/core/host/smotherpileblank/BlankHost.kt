package io.legado.app.core.host.smotherpileblank

/**
 * 兜底判定宿主：识别六种异常入参并给出钳制后的确定结果。
 * 识别优先级写死：全 NaN → 空窑体 → 零窑径 → 负装柴 → 极巨 → 极微 → 正常。
 * 为什么这样排：全 NaN 无法做任何比较，必须最先判；空全零次之；
 * 结构性零值与负值先于量级越界，避免把负柴量误判成极微。
 */
class BlankHost {

    /**
     * 主入口：识别场景并返回兜底结果。
     * 适用条件：三项参数均可缺测；任何分支都返回字段齐全的对象。
     */
    fun resolve(input: BlankInput): BlankResult {
        val scenario = classify(input)
        val sanitized = sanitize(input, scenario)
        val clamped = scenario != BlankScenario.NORMAL

        val status = if (scenario == BlankScenario.NORMAL) BlankCode.OK else BlankCode.FALLBACK
        val message = when (scenario) {
            BlankScenario.ALL_NAN -> "三项参数均为 NaN，已补默认值"
            BlankScenario.EMPTY_BODY -> "空窑体，三项为零，已补默认值"
            BlankScenario.ZERO_DIAMETER -> "窑径为零，已补缺省口径"
            BlankScenario.NEGATIVE_WOOD -> "装柴量为负，已钳为零"
            BlankScenario.HUGE -> "参数超出上限，已钳到上限"
            BlankScenario.TINY -> "参数低于下限，已钳到下限"
            else -> "入参正常"
        }

        return BlankResult(
            status = status,
            scenario = scenario,
            diameterM = sanitized.first,
            heightM = sanitized.second,
            woodLoadKg = sanitized.third,
            clamped = clamped,
            message = message,
        )
    }

    /** 场景识别：按固定优先级逐项落档。 */
    private fun classify(input: BlankInput): String {
        if (isNan(input.diameterM) && isNan(input.heightM) && isNan(input.woodLoadKg)) {
            return BlankScenario.ALL_NAN
        }
        if (input.diameterM == 0.0 && input.heightM == 0.0 && input.woodLoadKg == 0.0) {
            return BlankScenario.EMPTY_BODY
        }
        if (input.diameterM == 0.0) {
            return BlankScenario.ZERO_DIAMETER
        }
        if (input.woodLoadKg < 0.0) {
            return BlankScenario.NEGATIVE_WOOD
        }
        if (isHuge(input)) {
            return BlankScenario.HUGE
        }
        if (isTiny(input)) {
            return BlankScenario.TINY
        }
        return BlankScenario.NORMAL
    }

    /** 极巨判定：任一参数超过对应上限；NaN 已在全 NaN 分支排除，此处比较安全。 */
    private fun isHuge(input: BlankInput): Boolean {
        return input.diameterM > BlankConstant.DIAMETER_MAX ||
            input.heightM > BlankConstant.HEIGHT_MAX ||
            input.woodLoadKg > BlankConstant.WOOD_MAX
    }

    /** 极微判定：窑径或窑高为正但低于下限；装柴量下限为 0，负值已由负柴分支承接。 */
    private fun isTiny(input: BlankInput): Boolean {
        val diameterTiny = input.diameterM > 0.0 && input.diameterM < BlankConstant.DIAMETER_MIN
        val heightTiny = input.heightM > 0.0 && input.heightM < BlankConstant.HEIGHT_MIN
        return diameterTiny || heightTiny
    }

    /**
     * 数值钳制：NaN 补默认；零径补默认；负柴钳零；超上限钳上限；低于下限钳下限。
     * 返回三元组，保证输出三项都是有限数。
     */
    private fun sanitize(input: BlankInput, scenario: String): Triple<Double, Double, Double> {
        val diameter = when {
            isNan(input.diameterM) -> BlankConstant.DEFAULT_DIAMETER
            input.diameterM == 0.0 -> BlankConstant.DEFAULT_DIAMETER
            input.diameterM > BlankConstant.DIAMETER_MAX -> BlankConstant.DIAMETER_MAX
            input.diameterM < BlankConstant.DIAMETER_MIN -> BlankConstant.DIAMETER_MIN
            else -> input.diameterM
        }
        val height = when {
            isNan(input.heightM) -> BlankConstant.DEFAULT_HEIGHT
            input.heightM > BlankConstant.HEIGHT_MAX -> BlankConstant.HEIGHT_MAX
            input.heightM < BlankConstant.HEIGHT_MIN -> BlankConstant.HEIGHT_MIN
            else -> input.heightM
        }
        val wood = when {
            isNan(input.woodLoadKg) -> BlankConstant.DEFAULT_WOOD
            input.woodLoadKg < 0.0 -> BlankConstant.WOOD_MIN
            input.woodLoadKg > BlankConstant.WOOD_MAX -> BlankConstant.WOOD_MAX
            else -> input.woodLoadKg
        }
        return Triple(diameter, height, wood)
    }

    /** 六种兜底场景的显式工厂，便于测试与上层按场景直取。 */
    fun fallbackEmpty(): BlankResult = resolve(BlankInput(0.0, 0.0, 0.0))

    fun fallbackZeroDiameter(): BlankResult =
        resolve(BlankInput(0.0, BlankConstant.DEFAULT_HEIGHT, BlankConstant.DEFAULT_WOOD))

    fun fallbackNegativeWood(): BlankResult =
        resolve(BlankInput(BlankConstant.DEFAULT_DIAMETER, BlankConstant.DEFAULT_HEIGHT, -50.0))

    fun fallbackAllNaN(): BlankResult =
        resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))

    fun fallbackHuge(): BlankResult =
        resolve(BlankInput(99.0, 99.0, 999999.0))

    fun fallbackTiny(): BlankResult =
        resolve(BlankInput(0.01, 0.01, BlankConstant.DEFAULT_WOOD))

    /** 单项窑径钳制：供上层单独修正口径，规则与整包兜底一致。 */
    fun sanitizeDiameter(value: Double): Double {
        return when {
            isNan(value) -> BlankConstant.DEFAULT_DIAMETER
            value == 0.0 -> BlankConstant.DEFAULT_DIAMETER
            value > BlankConstant.DIAMETER_MAX -> BlankConstant.DIAMETER_MAX
            value < BlankConstant.DIAMETER_MIN -> BlankConstant.DIAMETER_MIN
            else -> value
        }
    }

    /** 单项窑高钳制。 */
    fun sanitizeHeight(value: Double): Double {
        return when {
            isNan(value) -> BlankConstant.DEFAULT_HEIGHT
            value > BlankConstant.HEIGHT_MAX -> BlankConstant.HEIGHT_MAX
            value < BlankConstant.HEIGHT_MIN -> BlankConstant.HEIGHT_MIN
            else -> value
        }
    }

    /** 单项装柴量钳制：负值与 NaN 按兜底规则归位。 */
    fun sanitizeWood(value: Double): Double {
        return when {
            isNan(value) -> BlankConstant.DEFAULT_WOOD
            value < 0.0 -> BlankConstant.WOOD_MIN
            value > BlankConstant.WOOD_MAX -> BlankConstant.WOOD_MAX
            else -> value
        }
    }

    /** 是否取了缺省口径：用于区分钳到边界与补默认值两类处置。 */
    fun usesDefaultDiameter(result: BlankResult): Boolean {
        return result.diameterM == BlankConstant.DEFAULT_DIAMETER
    }

    /** 是否为正常入参：不触发任何兜底分支，供上层分流。 */
    fun isNormal(input: BlankInput): Boolean {
        return classify(input) == BlankScenario.NORMAL
    }

    /** 兜底场景直取：六种工厂结果的场景名集合，供覆盖校验对照。 */
    fun allFallbackScenarios(): List<String> {
        return listOf(
            BlankScenario.EMPTY_BODY,
            BlankScenario.ZERO_DIAMETER,
            BlankScenario.NEGATIVE_WOOD,
            BlankScenario.ALL_NAN,
            BlankScenario.HUGE,
            BlankScenario.TINY,
        )
    }

    /** NaN 识别：NaN 不等于自身。 */
    private fun isNan(value: Double): Boolean {
        return value != value
    }
}

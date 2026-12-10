package io.legado.app.core.host.preserveform

/**
 * 果料形制折算宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：鲜果重、含水率、果径三项入参先做有限性与区间校验，越界返回带错误码的确定对象，
 * 不抛异常；折算遵循干物质守恒——成品重由干物质反推，需糖量按含水率浮动糖比估算。
 * nowMs 仅入参透传，不取系统时钟。
 *
 * 收口取舍：有限性先于区间；鲜果重负归录入错误、为零归空果料，分开归因；含水率闭区间 [0,1] 不做隐式除百；果径闭区间 [0,150] 只做分级校验；干物质守恒反推成品量，失水下限钳零不允许负；糖比基准以下不上浮、超基准按斜率上浮并钳在工艺区间；nowMs 入参透传，不读系统钟。
 */
class PreserveFormHost {

    /** 当前折算结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        freshWeight = 0.0,
        moisture = 0.0,
        diameter = 0.0,
        dryMatter = 0.0,
        sugarNeeded = 0.0,
        preservedYield = 0.0,
        waterLost = 0.0,
        advisedWeight = DEFAULT_WEIGHT,
    )
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PreserveFormStats = PreserveFormStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        // 先查有限性：NaN 与 ±Infinity 无法参与区间比较，单独归因，避免污染后续折算。
        if (!e.freshWeight.isFinite() || !e.moisture.isFinite() || !e.diameter.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1, nanCount = stats.nanCount + 1)
            return fail(
                reason = FormReason.NAN_INPUT,
                mark = FormMark.NAN_INPUT,
                code = CODE_NAN_INPUT,
                hint = "preserveform-nan-input",
                advice = "preserveform-advice-refinite",
                weight = e.freshWeight,
                moisture = e.moisture,
                diameter = e.diameter,
            )
        }
        // 鲜果重为负属投料录入错误；为零属空果料，二者分开归因，便于壳层分别提示。
        if (e.freshWeight < 0.0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return fail(
                reason = FormReason.INVALID,
                mark = FormMark.INVALID,
                code = CODE_INVALID,
                hint = "preserveform-weight-negative",
                advice = "preserveform-advice-set-weight",
                weight = e.freshWeight,
                moisture = e.moisture,
                diameter = e.diameter,
            )
        }
        if (e.freshWeight == 0.0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                zeroWeightCount = stats.zeroWeightCount + 1,
            )
            return empty(
                reason = FormReason.WEIGHT_ZERO,
                mark = FormMark.WEIGHT_ZERO,
                hint = "preserveform-weight-zero",
                advice = "preserveform-advice-add-fruit",
                weight = e.freshWeight,
                moisture = e.moisture,
                diameter = e.diameter,
            )
        }
        // 含水率必须落在 0..1：超出说明录入的是百分数或换算错误，不做隐式除百。
        if (e.moisture < MOISTURE_MIN || e.moisture > MOISTURE_MAX) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                moistureInvalidCount = stats.moistureInvalidCount + 1,
            )
            return fail(
                reason = FormReason.MOISTURE_INVALID,
                mark = FormMark.MOISTURE_INVALID,
                code = CODE_MOISTURE_INVALID,
                hint = "preserveform-moisture-range",
                advice = "preserveform-advice-set-moisture",
                weight = e.freshWeight,
                moisture = e.moisture,
                diameter = e.diameter,
            )
        }
        // 果径只做分级校验：负径或超上限（150 mm，超出常见鲜果量级）判非法，不参与量算。
        if (e.diameter < DIAMETER_MIN || e.diameter > DIAMETER_MAX) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterInvalidCount = stats.diameterInvalidCount + 1,
            )
            return fail(
                reason = FormReason.DIAMETER_INVALID,
                mark = FormMark.DIAMETER_INVALID,
                code = CODE_DIAMETER_INVALID,
                hint = "preserveform-diameter-range",
                advice = "preserveform-advice-set-diameter",
                weight = e.freshWeight,
                moisture = e.moisture,
                diameter = e.diameter,
            )
        }
        // 干物质 = 鲜果重 ×（1 − 含水率）：果脯量算的守恒基准，糖煮与烘干都只搬走水分，干物质不丢。
        val dryMatter = e.freshWeight * (1.0 - e.moisture)
        // 成品含水率取工艺经验值 0.30；分母先判非正再兜底，杜绝除零（常量本不为 1，防御性写法）。
        val denominator = 1.0 - PRODUCT_MOISTURE
        val safeDenominator = if (denominator > 0.0) denominator else 1.0
        val preservedYield = dryMatter / safeDenominator
        // 失水 = 鲜果重 − 成品量；糖煮吸糖会补回一部分重量，故下限钳到 0，不允许负失水。
        val waterLost = (e.freshWeight - preservedYield).coerceAtLeast(0.0)
        // 糖比随含水率浮动：基准含水率 0.80 以上，每高 0.10 约加 0.05 糖比；上下钳在工艺区间内。
        val excessMoisture = (e.moisture - MOISTURE_REFERENCE).coerceAtLeast(0.0)
        val rawRatio = BASE_SUGAR_RATIO + excessMoisture * SUGAR_RATIO_PER_MOISTURE
        val sugarRatio = rawRatio.coerceIn(SUGAR_RATIO_MIN, SUGAR_RATIO_MAX)
        val sugarNeeded = e.freshWeight * sugarRatio
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "preserveform-ready",
            adviceKey = "preserveform-advice-none",
            resolved = true,
            freshWeight = e.freshWeight,
            moisture = e.moisture,
            diameter = e.diameter,
            dryMatter = dryMatter,
            sugarNeeded = sugarNeeded,
            preservedYield = preservedYield,
            waterLost = waterLost,
            advisedWeight = e.freshWeight,
        )
        stage = FormStage.Ready
        return state
    }

    private fun fail(
        reason: FormReason,
        mark: FormMark,
        code: Int,
        hint: String,
        advice: String,
        weight: Double,
        moisture: Double,
        diameter: Double,
    ): FormResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = FormResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            freshWeight = weight,
            moisture = moisture,
            diameter = diameter,
            dryMatter = 0.0,
            sugarNeeded = 0.0,
            preservedYield = 0.0,
            waterLost = 0.0,
            advisedWeight = DEFAULT_WEIGHT,
        )
        stage = FormStage.Failed
        return state
    }

    private fun empty(
        reason: FormReason,
        mark: FormMark,
        hint: String,
        advice: String,
        weight: Double,
        moisture: Double,
        diameter: Double,
    ): FormResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = 0
        state = FormResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            freshWeight = weight,
            moisture = moisture,
            diameter = diameter,
            dryMatter = 0.0,
            sugarNeeded = 0.0,
            preservedYield = 0.0,
            waterLost = 0.0,
            advisedWeight = DEFAULT_WEIGHT,
        )
        stage = FormStage.Empty
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            freshWeight = 0.0,
            moisture = 0.0,
            diameter = 0.0,
            dryMatter = 0.0,
            sugarNeeded = 0.0,
            preservedYield = 0.0,
            waterLost = 0.0,
            advisedWeight = DEFAULT_WEIGHT,
        )
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        /** 错误码：非有限值。 */
        const val CODE_NAN_INPUT = 1

        /** 错误码：含水率越界。 */
        const val CODE_MOISTURE_INVALID = 2

        /** 错误码：果径越界。 */
        const val CODE_DIAMETER_INVALID = 3

        /** 错误码：其余非法入参。 */
        const val CODE_INVALID = 5

        /** 含水率合法区间下界（干料口径，不允许负含水）。 */
        const val MOISTURE_MIN = 0.0

        /** 含水率合法区间上界（全水口径）。 */
        const val MOISTURE_MAX = 1.0

        /** 果径合法区间下界（毫米）。 */
        const val DIAMETER_MIN = 0.0

        /** 果径合法区间上界（毫米）：150 mm 超出常见鲜果量级，超出判录入异常。 */
        const val DIAMETER_MAX = 150.0

        /** 成品含水率工艺经验值：果脯干至含水约三成。 */
        const val PRODUCT_MOISTURE = 0.30

        /** 基准糖比：鲜果重的 55% 上下，适配中等含水率果料。 */
        const val BASE_SUGAR_RATIO = 0.55

        /** 基准含水率：高于此值才上浮糖比。 */
        const val MOISTURE_REFERENCE = 0.80

        /** 糖比上浮斜率：含水率每高出基准 1.0，糖比加 0.50（即每 0.10 加 0.05）。 */
        const val SUGAR_RATIO_PER_MOISTURE = 0.50

        /** 糖比工艺区间下界，防止低含水果料被估糖过少。 */
        const val SUGAR_RATIO_MIN = 0.30

        /** 糖比工艺区间上界，防止高含水果料被估糖过多。 */
        const val SUGAR_RATIO_MAX = 0.85

        /** 异常时回落的基准投料重（克）。 */
        const val DEFAULT_WEIGHT = 500.0
    }
}

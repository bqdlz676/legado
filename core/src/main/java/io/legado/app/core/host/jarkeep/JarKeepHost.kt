package io.legado.app.core.host.jarkeep

/**
 * 六种兜底宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：六类异常输入各返归一后的确定对象，字段类型非空，不抛异常、不留 null；
 * 兜底值取工艺中性档，超上限钳到上限，低于下限抬到下限。nowMs 仅入参透传，不取系统时钟。
 */
class JarKeepHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: GuardResolution = GuardResolution(
        case = BlankCase.NORMAL,
        reason = GuardReason.OK,
        messageKey = "",
        adviceKey = "",
        code = 0,
        fallbackWeight = NEUTRAL_WEIGHT,
        fallbackMoisture = FRESH_MOISTURE_REF,
        fallbackDiameter = NEUTRAL_DIAMETER,
        normalized = false,
        rawSnapshot = "",
        resolved = false,
    )
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GuardMark = GuardMark.OK
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: JarKeepStats = JarKeepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: GuardEvent): GuardResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GuardEvent.Guard -> onGuard(event)
            GuardEvent.Reset -> onReset()
        }
    }

    private fun onGuard(e: GuardEvent.Guard): GuardResolution {
        val weightFinite = e.freshWeight.isFinite()
        val moistureFinite = e.moisture.isFinite()
        val diameterFinite = e.diameter.isFinite()
        val snapshot = "w=${safeNum(e.freshWeight)};m=${safeNum(e.moisture)};d=${safeNum(e.diameter)}"

        // 先分非有限值：三项全非有限归 ALL_NAN；仅部分非有限属非法组合，返确定对象不归入六类。
        if (!weightFinite || !moistureFinite || !diameterFinite) {
            if (!weightFinite && !moistureFinite && !diameterFinite) {
                return resolve(
                    blank = BlankCase.ALL_NAN,
                    reason = GuardReason.GUARDED,
                    mark = GuardMark.GUARDED,
                    code = CODE_ALL_NAN,
                    hint = "jarkeep-all-nan",
                    advice = "jarkeep-advice-refinite",
                    weight = NEUTRAL_WEIGHT,
                    moisture = FRESH_MOISTURE_REF,
                    diameter = NEUTRAL_DIAMETER,
                    snapshot = snapshot,
                    stat = stats.copy(allNanCount = stats.allNanCount + 1, guardedCount = stats.guardedCount + 1),
                )
            }
            return resolve(
                blank = BlankCase.NORMAL,
                reason = GuardReason.INVALID,
                mark = GuardMark.INVALID,
                code = CODE_INVALID,
                hint = "jarkeep-partial-nan",
                advice = "jarkeep-advice-refinite",
                weight = NEUTRAL_WEIGHT,
                moisture = FRESH_MOISTURE_REF,
                diameter = NEUTRAL_DIAMETER,
                snapshot = snapshot,
                stat = stats.copy(invalidCount = stats.invalidCount + 1),
            )
        }

        // 空果料：鲜果重为零，投料尚未入缸，兜底重量归零、含水率与果径取中性档供表单回填。
        if (e.freshWeight == 0.0) {
            return resolve(
                blank = BlankCase.EMPTY_FRUIT,
                reason = GuardReason.GUARDED,
                mark = GuardMark.GUARDED,
                code = CODE_EMPTY_FRUIT,
                hint = "jarkeep-empty-fruit",
                advice = "jarkeep-advice-add-fruit",
                weight = 0.0,
                moisture = FRESH_MOISTURE_REF,
                diameter = NEUTRAL_DIAMETER,
                snapshot = snapshot,
                stat = stats.copy(emptyFruitCount = stats.emptyFruitCount + 1, guardedCount = stats.guardedCount + 1),
            )
        }

        // 零含水率：等于干料口径，鲜料不可能如此；兜底回新鲜果参考含水率 0.80。
        if (e.moisture == 0.0) {
            return resolve(
                blank = BlankCase.ZERO_MOISTURE,
                reason = GuardReason.GUARDED,
                mark = GuardMark.GUARDED,
                code = CODE_ZERO_MOISTURE,
                hint = "jarkeep-zero-moisture",
                advice = "jarkeep-advice-check-moisture",
                weight = NEUTRAL_WEIGHT,
                moisture = FRESH_MOISTURE_REF,
                diameter = NEUTRAL_DIAMETER,
                snapshot = snapshot,
                stat = stats.copy(zeroMoistureCount = stats.zeroMoistureCount + 1, guardedCount = stats.guardedCount + 1),
            )
        }

        // 负果径：几何尺寸不可能为负，兜底果径归零，其余取中性档。
        if (e.diameter < 0.0) {
            return resolve(
                blank = BlankCase.NEG_DIAMETER,
                reason = GuardReason.GUARDED,
                mark = GuardMark.GUARDED,
                code = CODE_NEG_DIAMETER,
                hint = "jarkeep-negative-diameter",
                advice = "jarkeep-advice-check-diameter",
                weight = NEUTRAL_WEIGHT,
                moisture = FRESH_MOISTURE_REF,
                diameter = 0.0,
                snapshot = snapshot,
                stat = stats.copy(negDiameterCount = stats.negDiameterCount + 1, guardedCount = stats.guardedCount + 1),
            )
        }

        // 极巨：重量/果径超上限，或含水率越上界；兜底钳到上限，避免后续折算溢出。
        if (e.freshWeight > WEIGHT_MAX || e.diameter > DIAMETER_MAX || e.moisture > MOISTURE_MAX) {
            val clampedWeight = e.freshWeight.coerceAtMost(WEIGHT_MAX)
            val clampedDiameter = e.diameter.coerceAtMost(DIAMETER_MAX)
            val clampedMoisture = e.moisture.coerceAtMost(MOISTURE_MAX)
            return resolve(
                blank = BlankCase.OVERSIZE,
                reason = GuardReason.GUARDED,
                mark = GuardMark.GUARDED,
                code = CODE_OVERSIZE,
                hint = "jarkeep-oversize",
                advice = "jarkeep-advice-split-batch",
                weight = clampedWeight,
                moisture = clampedMoisture,
                diameter = clampedDiameter,
                snapshot = snapshot,
                stat = stats.copy(oversizeCount = stats.oversizeCount + 1, guardedCount = stats.guardedCount + 1),
            )
        }

        // 极微：正重量或正果径低于最小投料档；兜底抬到下限，保证后续折算有最小基数。
        if (e.freshWeight < WEIGHT_MIN_POSITIVE || e.diameter < DIAMETER_MIN_POSITIVE) {
            val raisedWeight = e.freshWeight.coerceAtLeast(WEIGHT_MIN_POSITIVE)
            val raisedDiameter = e.diameter.coerceAtLeast(DIAMETER_MIN_POSITIVE)
            return resolve(
                blank = BlankCase.UNDERSIZE,
                reason = GuardReason.GUARDED,
                mark = GuardMark.GUARDED,
                code = CODE_UNDERSIZE,
                hint = "jarkeep-undersize",
                advice = "jarkeep-advice-combine-batch",
                weight = raisedWeight,
                moisture = e.moisture,
                diameter = raisedDiameter,
                snapshot = snapshot,
                stat = stats.copy(undersizeCount = stats.undersizeCount + 1, guardedCount = stats.guardedCount + 1),
            )
        }

        // 负含水率不在六类兜底内：判非法组合，返中性兜底对象，不抛异常。
        if (e.moisture < 0.0) {
            return resolve(
                blank = BlankCase.NORMAL,
                reason = GuardReason.INVALID,
                mark = GuardMark.INVALID,
                code = CODE_INVALID,
                hint = "jarkeep-moisture-negative",
                advice = "jarkeep-advice-check-moisture",
                weight = NEUTRAL_WEIGHT,
                moisture = FRESH_MOISTURE_REF,
                diameter = NEUTRAL_DIAMETER,
                snapshot = snapshot,
                stat = stats.copy(invalidCount = stats.invalidCount + 1),
            )
        }

        // 正常入参：兜底字段原样回显，标记已解析。
        return resolve(
            blank = BlankCase.NORMAL,
            reason = GuardReason.OK,
            mark = GuardMark.OK,
            code = 0,
            hint = "",
            advice = "jarkeep-advice-none",
            weight = e.freshWeight,
            moisture = e.moisture,
            diameter = e.diameter,
            snapshot = snapshot,
            stat = stats.copy(normalCount = stats.normalCount + 1),
        )
    }

    private fun resolve(
        blank: BlankCase,
        reason: GuardReason,
        mark: GuardMark,
        code: Int,
        hint: String,
        advice: String,
        weight: Double,
        moisture: Double,
        diameter: Double,
        snapshot: String,
        stat: JarKeepStats,
    ): GuardResolution {
        stats = stat
        lastMark = mark
        lastHint = hint
        state = GuardResolution(
            case = blank,
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            code = code,
            fallbackWeight = weight,
            fallbackMoisture = moisture,
            fallbackDiameter = diameter,
            normalized = blank != BlankCase.NORMAL,
            rawSnapshot = snapshot,
            resolved = reason == GuardReason.OK,
        )
        return state
    }

    private fun onReset(): GuardResolution {
        state = GuardResolution(
            case = BlankCase.NORMAL,
            reason = GuardReason.OK,
            messageKey = "",
            adviceKey = "",
            code = 0,
            fallbackWeight = NEUTRAL_WEIGHT,
            fallbackMoisture = FRESH_MOISTURE_REF,
            fallbackDiameter = NEUTRAL_DIAMETER,
            normalized = false,
            rawSnapshot = "",
            resolved = false,
        )
        lastMark = GuardMark.OK
        lastHint = ""
        return state
    }

    /** 入参原值转安全字符串：非有限值写成 nan，避免快照里出现不可读符号。 */
    private fun safeNum(v: Double): String = if (v.isFinite()) v.toString() else "nan"

    companion object {
        /** 错误码：三项全 NaN。 */
        const val CODE_ALL_NAN = 1

        /** 错误码：空果料。 */
        const val CODE_EMPTY_FRUIT = 2

        /** 错误码：零含水率。 */
        const val CODE_ZERO_MOISTURE = 3

        /** 错误码：负果径。 */
        const val CODE_NEG_DIAMETER = 4

        /** 错误码：极巨超上限。 */
        const val CODE_OVERSIZE = 5

        /** 错误码：极微低于下限。 */
        const val CODE_UNDERSIZE = 6

        /** 错误码：其余非法组合。 */
        const val CODE_INVALID = 7

        /** 投料重上限（克）：单批 100 千克，超出判极巨。 */
        const val WEIGHT_MAX = 100000.0

        /** 投料重最小正值（克）：低于 1 克判极微。 */
        const val WEIGHT_MIN_POSITIVE = 1.0

        /** 果径上限（毫米）。 */
        const val DIAMETER_MAX = 150.0

        /** 果径最小正值（毫米）。 */
        const val DIAMETER_MIN_POSITIVE = 1.0

        /** 含水率合法上界。 */
        const val MOISTURE_MAX = 1.0

        /** 新鲜果参考含水率：兜底回填用。 */
        const val FRESH_MOISTURE_REF = 0.80

        /** 中性投料重（克）：非法组合回填用。 */
        const val NEUTRAL_WEIGHT = 500.0

        /** 中性果径（毫米）：非法组合回填用。 */
        const val NEUTRAL_DIAMETER = 40.0
    }
}

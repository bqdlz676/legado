package io.legado.app.core.host.inkpadblank

/**
 * 空态兜底裁决器：六类异常输入各归一个确定对象，字段回落定标零值。
 * 归类顺序固定写死，先判非有限、再判负值、再判零值、最后判极端值，避免互相争抢。
 */
class InkpadblankHost {

    /** 三项是否全部有限：非有限优先于一切归类，先把数据缺失路径隔离出来。 */
    private fun allFinite(input: InkpadBlankInput): Boolean {
        return input.tipLengthMm.isFinite() &&
            input.tipDiameterMm.isFinite() &&
            input.inkCapacityMg.isFinite()
    }

    /** 场景识别：按固定顺序归码；正常输入返 OK，不抛异常。 */
    fun detect(input: InkpadBlankInput): Int {
        if (!allFinite(input)) {
            return InkpadBlankCode.ALL_NAN
        }
        if (input.tipDiameterMm < 0.0) {
            return InkpadBlankCode.NEG_DIAMETER
        }
        if (input.tipLengthMm == 0.0) {
            return InkpadBlankCode.EMPTY_TIP
        }
        if (input.inkCapacityMg == 0.0) {
            return InkpadBlankCode.ZERO_INK
        }
        if (input.tipLengthMm > InkpadBlankRef.HUGE ||
            input.tipDiameterMm > InkpadBlankRef.HUGE ||
            input.inkCapacityMg > InkpadBlankRef.HUGE
        ) {
            return InkpadBlankCode.EXTREME_HUGE
        }
        if (belowMicro(input.tipLengthMm) ||
            belowMicro(input.tipDiameterMm) ||
            belowMicro(input.inkCapacityMg)
        ) {
            return InkpadBlankCode.EXTREME_MICRO
        }
        return InkpadBlankCode.OK
    }

    /** 极微判定：正数且小于微阈值；零值已在前面归零态，不在此重复归类。 */
    private fun belowMicro(value: Double): Boolean {
        return value > 0.0 && value < InkpadBlankRef.MICRO
    }

    /** 空笔锋兜底：锋长为 0，通道不存在，三项指标全部回落零值。 */
    private fun emptyTipResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.EMPTY_TIP,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.EMPTY_TIP),
            message = message
        )
    }

    /** 零含墨兜底：无墨可出，字数与斜率记零，衰减不累计。 */
    private fun zeroInkResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.ZERO_INK,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.ZERO_INK),
            message = message
        )
    }

    /** 负径兜底：量纲反向，通道宽度不可用，回落零值并标记降级。 */
    private fun negDiameterResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.NEG_DIAMETER,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.NEG_DIAMETER),
            message = message
        )
    }

    /** 全非有限兜底：数据未取到，全部回落零值，不在结果里传播 NaN。 */
    private fun allNanResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.ALL_NAN,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.ALL_NAN),
            message = message
        )
    }

    /** 极巨兜底：量纲疑似错录，不参与斜率推算，回落零值。 */
    private fun extremeHugeResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.EXTREME_HUGE,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.EXTREME_HUGE),
            message = message
        )
    }

    /** 极微兜底：近似空值，按空态处理，回落零值。 */
    private fun extremeMicroResult(message: String): InkpadBlankResult {
        return InkpadBlankResult(
            scenario = InkpadBlankCode.EXTREME_MICRO,
            slope = InkpadBlankFallback.SLOPE,
            writableChars = InkpadBlankFallback.CHARS,
            decay = InkpadBlankFallback.DECAY,
            degraded = InkpadBlankFallback.DEGRADED,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.EXTREME_MICRO),
            message = message
        )
    }

    /** 正常路径：有限且在量级内，按墨量摊薄出斜率，字数按定标耗墨取整。 */
    private fun nominalResult(input: InkpadBlankInput): InkpadBlankResult {
        val slope = input.inkCapacityMg / input.tipLengthMm
        val chars = (input.inkCapacityMg / InkpadBlankRef.INK_PER_CHAR_MG).toInt().coerceAtLeast(0)
        return InkpadBlankResult(
            scenario = InkpadBlankCode.OK,
            slope = slope,
            writableChars = chars,
            decay = 0.0,
            degraded = false,
            scenarioLabel = InkpadBlankLabel.of(InkpadBlankCode.OK),
            message = "ok"
        )
    }

    /** 主兜底入口：先识别场景，再分派到对应构造器；任何路径都返确定对象。 */
    fun guard(input: InkpadBlankInput): InkpadBlankResult {
        return when (detect(input)) {
            InkpadBlankCode.EMPTY_TIP -> emptyTipResult(explain(InkpadBlankCode.EMPTY_TIP))
            InkpadBlankCode.ZERO_INK -> zeroInkResult(explain(InkpadBlankCode.ZERO_INK))
            InkpadBlankCode.NEG_DIAMETER -> negDiameterResult(explain(InkpadBlankCode.NEG_DIAMETER))
            InkpadBlankCode.ALL_NAN -> allNanResult(explain(InkpadBlankCode.ALL_NAN))
            InkpadBlankCode.EXTREME_HUGE -> extremeHugeResult(explain(InkpadBlankCode.EXTREME_HUGE))
            InkpadBlankCode.EXTREME_MICRO -> extremeMicroResult(explain(InkpadBlankCode.EXTREME_MICRO))
            else -> nominalResult(input)
        }
    }

    /** 是否降级场景：六类空态码判真，正常码判假；统计层按此标记汇总。 */
    fun isDegradedScenario(scenario: Int): Boolean {
        return InkpadBlankLabel.degradedScenarios().contains(scenario)
    }

    /** 场景说明文案：六类空态各一句确定说明，空态也有可读反馈。 */
    fun explain(scenario: Int): String = when (scenario) {
        InkpadBlankCode.EMPTY_TIP -> "笔锋为空，无法落墨"
        InkpadBlankCode.ZERO_INK -> "含墨为零，笔锋干枯"
        InkpadBlankCode.NEG_DIAMETER -> "锋径为负，量纲反向"
        InkpadBlankCode.ALL_NAN -> "入参非有限，数据缺失"
        InkpadBlankCode.EXTREME_HUGE -> "数值极巨，疑似量纲错录"
        InkpadBlankCode.EXTREME_MICRO -> "数值极微，近似空值"
        InkpadBlankCode.OK -> "正常"
        else -> "未知场景"
    }
}

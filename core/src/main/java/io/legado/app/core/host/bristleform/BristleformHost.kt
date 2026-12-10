package io.legado.app.core.host.bristleform

/**
 * 笔锋形态裁决器：纯函数式入口，无平台依赖、无 IO、无异常抛出。
 * 越界与非有限值一律归错误码并回落零值结果，调用方只需判 errorCode。
 */
class BristleformHost {

    /** 入参校验：先判非有限，再按长、径、墨的顺序归错误码；顺序固定便于定位最先越界的维度。 */
    fun validate(input: BristleformInput): Int {
        if (!input.tipLengthMm.isFinite() ||
            !input.tipDiameterMm.isFinite() ||
            !input.inkCapacityMg.isFinite()
        ) {
            return BristleformCode.ERR_NONFINITE
        }
        if (input.tipLengthMm < BristleformRef.MIN_LENGTH ||
            input.tipLengthMm > BristleformRef.MAX_LENGTH
        ) {
            return BristleformCode.ERR_LENGTH
        }
        if (input.tipDiameterMm < BristleformRef.MIN_DIAMETER ||
            input.tipDiameterMm > BristleformRef.MAX_DIAMETER
        ) {
            return BristleformCode.ERR_DIAMETER
        }
        if (input.inkCapacityMg < BristleformRef.MIN_INK ||
            input.inkCapacityMg > BristleformRef.MAX_INK
        ) {
            return BristleformCode.ERR_INK
        }
        return BristleformCode.OK
    }

    /** 出墨斜率：墨量沿锋长摊薄，再乘锋径截面系数；单位 mg/mm，解释每走一毫米锋路耗多少墨。 */
    fun slopeOf(input: BristleformInput): Double {
        val sectionFactor = input.tipDiameterMm / BristleformRef.REF_DIAMETER_MM
        return (input.inkCapacityMg / input.tipLengthMm) * sectionFactor
    }

    /** 可写字数：总墨量除以每字耗墨定标后向下取整；残墨不足一字不计，避免夸大产量。 */
    fun charsOf(input: BristleformInput): Int {
        val raw = input.inkCapacityMg / BristleformRef.REF_CHAR_INK_MG
        return raw.toInt().coerceAtLeast(0)
    }

    /** 残墨：总墨量扣去已折算字数的耗墨量，保留到毫克小数；不足一字的残墨也如实列出。 */
    fun residualInkOf(input: BristleformInput): Double {
        val used = charsOf(input) * BristleformRef.REF_CHAR_INK_MG
        return (input.inkCapacityMg - used).coerceAtLeast(0.0)
    }

    /** 锋尖衰减：长锋比短锋易散、细锋比粗锋易秃，故长径比偏大时衰减上抬，再夹回 0..1。 */
    fun decayOf(input: BristleformInput): Double {
        val decayRaw = (input.tipLengthMm / BristleformRef.REF_LENGTH_MM) *
            (BristleformRef.REF_DIAMETER_MM / input.tipDiameterMm)
        return decayRaw.coerceIn(0.0, 1.0)
    }

    /** 锋长径比：锋长除以锋径，比值越大锋越瘦长；供衰减与档位交叉参考。 */
    fun aspectRatioOf(input: BristleformInput): Double {
        if (input.tipDiameterMm <= 0.0) {
            return 0.0
        }
        return input.tipLengthMm / input.tipDiameterMm
    }

    /** 能否落一字：含墨量达到每字耗墨定标才算能写一字，低于此量直接判不可落笔。 */
    fun canWriteOneChar(input: BristleformInput): Boolean {
        return input.inkCapacityMg >= BristleformRef.REF_CHAR_INK_MG
    }

    /** 锋长档位归属：遍历三档取首个覆盖值；越界输入也返回兜底文案，保证非空。 */
    fun lengthClassOf(lengthMm: Double): BristleformLengthClass {
        return BristleformLengthClass.values().firstOrNull { it.covers(lengthMm) }
            ?: BristleformLengthClass.MEDIUM
    }

    /** 锋径档位归属：同样取首个覆盖档；非法值兜底中档，不抛、不返空。 */
    fun diameterClassOf(diameterMm: Double): BristleformDiameterClass {
        return BristleformDiameterClass.values().firstOrNull { it.covers(diameterMm) }
            ?: BristleformDiameterClass.NORMAL
    }

    /** 衰减档位归属：衰减已被夹回 0..1，三档顺序覆盖即可落档。 */
    fun wearStageOf(decay: Double): BristleformWearStage {
        return BristleformWearStage.values().firstOrNull { it.covers(decay) }
            ?: BristleformWearStage.BALANCED
    }

    /** 斜率档位归属：按缓、匀、涌三档覆盖；负斜率不可能出现，兜底匀墨档。 */
    fun slopeBandOf(slope: Double): BristleformSlopeBand {
        return BristleformSlopeBand.values().firstOrNull { it.covers(slope) }
            ?: BristleformSlopeBand.STEADY
    }

    /** 主裁决入口：校验与指标推算统一收口在此，调用方只判 errorCode 不自行套公式；校验不过时回落零值与错误码，通过则按参考系数推算三项指标并附档位文案。 */
    fun evaluate(input: BristleformInput): BristleformResult {
        val code = validate(input)
        if (code != BristleformCode.OK) {
            return BristleformResult(
                inkFlowSlope = 0.0,
                writableChars = 0,
                tipDecay = 0.0,
                residualInkMg = 0.0,
                lengthLabel = "未定档",
                diameterLabel = "未定档",
                wearLabel = "未定档",
                slopeBandLabel = "未定档",
                errorCode = code,
                message = explain(code)
            )
        }
        val slope = slopeOf(input)
        val chars = charsOf(input)
        val decay = decayOf(input)
        val residual = residualInkOf(input)
        val lengthClass = lengthClassOf(input.tipLengthMm)
        val diameterClass = diameterClassOf(input.tipDiameterMm)
        val wearStage = wearStageOf(decay)
        val slopeBand = slopeBandOf(slope)
        return BristleformResult(
            inkFlowSlope = slope,
            writableChars = chars,
            tipDecay = decay,
            residualInkMg = residual,
            lengthLabel = lengthClass.label,
            diameterLabel = diameterClass.label,
            wearLabel = wearStage.label,
            slopeBandLabel = slopeBand.label,
            errorCode = code,
            message = "ok"
        )
    }

    /** 错误码文案：每个码给确定短句，空态与异常路径都有可读说明，文案不允许为空串。 */
    fun explain(code: Int): String = when (code) {
        BristleformCode.ERR_LENGTH -> "笔锋长度越界"
        BristleformCode.ERR_DIAMETER -> "锋径越界"
        BristleformCode.ERR_INK -> "含墨量越界"
        BristleformCode.ERR_NONFINITE -> "入参非有限值"
        BristleformCode.OK -> "正常"
        else -> "未知错误码"
    }

    /** 结果人读描述：把档位与数值拼成一行短句，供上层卡片直接展示；错误路径也给兜底句。 */
    fun describe(result: BristleformResult): String {
        if (result.errorCode != BristleformCode.OK) {
            return explain(result.errorCode)
        }
        return "${result.lengthLabel}${result.diameterLabel}｜${result.slopeBandLabel}｜可写${result.writableChars}字｜${result.wearLabel}"
    }
}

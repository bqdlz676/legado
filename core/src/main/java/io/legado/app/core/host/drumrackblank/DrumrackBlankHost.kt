package io.legado.app.core.host.drumrackblank

/**
 * 空态兜底入口（Host 层）。
 * 职责：按固定顺序识别六类坏输入 → 生成带安全值的确定对象。
 * 铁律：任何分支都返回 Model，不返回 null、不抛异常；安全值全部经过钳制函数。
 */
class DrumrackBlankHost {

    /**
     * 单条兜底判定。
     * 识别顺序写死：先全 NaN，再空架长、零枚数、负架高，最后极巨、极微。
     * 顺序原因：NaN 参与大小比较恒为假，必须最先剔除，否则会漏判成别的场景。
     */
    fun resolve(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel {
        when {
            !lengthMm.isFinite() || !heightMm.isFinite() -> return allNan(lengthMm, heightMm, count)
            lengthMm <= 0.0 -> return emptyLength(lengthMm, heightMm, count)
            count == 0 -> return zeroCount(lengthMm, heightMm, count)
            heightMm < 0.0 -> return negativeHeight(lengthMm, heightMm, count)
            isExtremeHuge(lengthMm, heightMm, count) -> return extremeHuge(lengthMm, heightMm, count)
            isExtremeMicro(lengthMm, heightMm) -> return extremeMicro(lengthMm, heightMm, count)
            else -> return DrumrackBlankModel.normal(lengthMm, heightMm, count)
        }
    }

    /** 批量兜底：逐条独立判定，单条坏值不影响其余条目；批次内各走各的兜底分支，不互相串档。 */
    fun resolveAll(entries: List<Triple<Double, Double, Int>>): List<DrumrackBlankModel> =
        entries.map { resolve(it.first, it.second, it.third) }

    private fun isExtremeHuge(lengthMm: Double, heightMm: Double, count: Int): Boolean =
        lengthMm > DrumrackBlankModel.MAX_DIMENSION_MM ||
            heightMm > DrumrackBlankModel.MAX_DIMENSION_MM ||
            count > DrumrackBlankModel.MAX_COUNT

    private fun isExtremeMicro(lengthMm: Double, heightMm: Double): Boolean =
        (lengthMm > 0.0 && lengthMm < DrumrackBlankModel.MIN_DIMENSION_MM) ||
            (heightMm > 0.0 && heightMm < DrumrackBlankModel.MIN_DIMENSION_MM)

    private fun allNan(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.ALL_NAN,
            lengthMm, heightMm, count,
            "非有限数无法参与测算，回默认规格"
        )

    private fun emptyLength(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.EMPTY_LENGTH,
            lengthMm, heightMm, count,
            "架长为空或非正，架长回默认规格，高度与枚数照常钳制"
        )

    private fun zeroCount(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.ZERO_COUNT,
            lengthMm, heightMm, count,
            "枚数为零，枚数回默认规格，尺寸照常钳制"
        )

    private fun negativeHeight(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.NEGATIVE_HEIGHT,
            lengthMm, heightMm, count,
            "架高为负，架高回默认规格，尺寸与枚数照常钳制"
        )

    private fun extremeHuge(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.EXTREME_HUGE,
            lengthMm, heightMm, count,
            "数值极巨，尺寸与枚数压到量程上限"
        )

    private fun extremeMicro(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
        fallback(
            DrumrackBlankScenario.EXTREME_MICRO,
            lengthMm, heightMm, count,
            "数值极微，正向尺寸抬到最小量程"
        )

    /**
     * 统一兜底构造：原值入档，安全值走钳制函数。
     * 为什么统一出口：六类场景的安全值口径必须一致，分散写容易漏掉某一路钳制。
     */
    private fun fallback(
        scenario: DrumrackBlankScenario,
        lengthMm: Double,
        heightMm: Double,
        count: Int,
        note: String
    ): DrumrackBlankModel {
        val safeLength = if (lengthMm.isFinite() && lengthMm > 0.0) {
            DrumrackBlankMath.clampDimension(lengthMm, DrumrackBlankModel.DEFAULT_LENGTH_MM)
        } else {
            DrumrackBlankModel.DEFAULT_LENGTH_MM
        }
        val safeHeight = if (heightMm.isFinite() && heightMm > 0.0) {
            DrumrackBlankMath.clampDimension(heightMm, DrumrackBlankModel.DEFAULT_HEIGHT_MM)
        } else {
            DrumrackBlankModel.DEFAULT_HEIGHT_MM
        }
        return DrumrackBlankModel(
            scenarioCode = scenario.code,
            scenarioLabel = scenario.label,
            rawLengthMm = lengthMm,
            rawHeightMm = heightMm,
            rawCount = count,
            safeLengthMm = safeLength,
            safeHeightMm = safeHeight,
            safeCount = DrumrackBlankMath.clampCount(count),
            note = note,
            isFallback = true
        )
    }

    /** 按场景码取标签；未登记码回正常标签，不抛异常。 */
    fun labelOf(code: Int): String = DrumrackBlankScenario.byCode(code).label

    /** 注记短句：场景标签加兜底说明；正常态直接报安全规格，两条文案路径分开，避免兜底提示污染有效条目。 */
    fun describe(model: DrumrackBlankModel): String {
        if (!model.isFallback) {
            return "规格有效：架长 ${model.safeLengthMm} mm，架高 ${model.safeHeightMm} mm，枚数 ${model.safeCount}"
        }
        return "[${model.scenarioLabel}] ${model.note}"
    }

    /** 安全值三元组：下游一次性取钳制后的尺寸与枚数，不必分三个字段重复取值。 */
    fun safeValues(model: DrumrackBlankModel): Triple<Double, Double, Int> =
        Triple(model.safeLengthMm, model.safeHeightMm, model.safeCount)

    /**
     * 复核安全值是否都在有效量程内；兜底对象也必须通过这把尺子。
     * 为什么复核：钳制函数分多路写出，验收层需要一个统一闸门确认没有漏网坏值。
     */
    fun isSafe(model: DrumrackBlankModel): Boolean =
        DrumrackBlankMath.inValidRange(model.safeLengthMm) &&
            DrumrackBlankMath.inValidRange(model.safeHeightMm) &&
            DrumrackBlankMath.countInValidRange(model.safeCount)
}

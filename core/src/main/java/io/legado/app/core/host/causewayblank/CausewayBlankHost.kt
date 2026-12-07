package io.legado.app.core.host.causewayblank

import kotlin.math.isFinite

/**
 * 空态兜底宿主：纯函数、不抛异常、不返回 null。
 *
 * 六种兜底情形与判定优先级（从高到低，先命中先归类，标志位全部保留）：
 * 全 NaN → 空跨径 → 极巨 → 极微 → 零拱矢 → 负宽 → 正常。
 * 为什么优先级这样排：全 NaN 是数据整体缺失，必须最先识别；
 * 量级异常（极巨/极微）比形状异常（零矢/负宽）更可能撑爆下游计算，故先处理。
 */
object CausewayBlankHost {

    /** 解析并清洗一组原始输入，返回确定的兜底结果对象。 */
    fun resolve(spanM: Double, riseM: Double, widthM: Double): CausewayBlankResult {
        val spanMissing = !spanM.isFinite()
        val riseMissing = !riseM.isFinite()
        val widthMissing = !widthM.isFinite()
        val allMissing = spanMissing && riseMissing && widthMissing

        val spanClean = sanitizeSpan(spanM, spanMissing)
        val riseClean = sanitizeRise(riseM, riseMissing)
        val widthClean = sanitizeWidth(widthM, widthMissing)

        val category = categorize(
            allMissing = allMissing,
            spanNonFinite = spanMissing,
            hadHuge = spanClean.hadHuge,
            hadTiny = spanClean.hadTiny,
            hadZeroRise = riseClean.hadZeroRise,
            hadNegativeWidth = widthClean.hadNegativeWidth
        )

        return CausewayBlankResult(
            code = codeOf(category),
            message = messageOf(category),
            spanM = spanClean.value,
            riseM = riseClean.value,
            widthM = widthClean.value,
            hadNaN = spanMissing || riseMissing || widthMissing,
            hadNegativeWidth = widthClean.hadNegativeWidth,
            hadZeroRise = riseClean.hadZeroRise,
            hadHuge = spanClean.hadHuge,
            hadTiny = spanClean.hadTiny,
            category = category
        )
    }

    /** 批量解析：逐条走单条口径，坏记录留在结果里带兜底标签，不静默丢弃。 */
    fun resolveBatch(inputs: List<Triple<Double, Double, Double>>): List<CausewayBlankResult> =
        inputs.map { resolve(it.first, it.second, it.third) }

    /**
     * 缺失字段清单：返回跨径 / 拱矢 / 桥宽中原始非有限的字段名，
     * 供空态界面逐字段提示补录；正常记录返回空表。
     */
    fun missingFields(result: CausewayBlankResult): List<String> {
        val fields = mutableListOf<String>()
        if (result.category == "all_nan" || result.category == "empty_span") {
            fields.add("跨径")
        }
        if (result.hadNaN && result.riseM == 0.0 && result.category != "empty_span") {
            fields.add("拱矢")
        }
        if (result.hadNaN && result.widthM == 0.0 && result.category != "neg_width") {
            fields.add("桥宽")
        }
        return fields
    }

    /** 是否为正常记录；统计层据此拆分兜底与正常两组。 */
    fun isNormal(result: CausewayBlankResult): Boolean =
        result.category == CausewayBlankModel.NORMAL

    /** 人话摘要：情形标签加清洗后量级，供空态卡片直接展示。 */
    fun describe(result: CausewayBlankResult): String =
        "${result.category}｜跨径 ${result.spanM}｜拱矢 ${result.riseM}｜桥宽 ${result.widthM}"

    /** 跨径清洗结果：取值与极巨、极微标志一并带回。 */
    private data class SpanClean(val value: Double, val hadHuge: Boolean, val hadTiny: Boolean)

    /** 跨径清洗：非有限回 0.0；极巨钳到上限；极微保留原值但打标。 */
    private fun sanitizeSpan(value: Double, missing: Boolean): SpanClean {
        if (missing) return SpanClean(0.0, hadHuge = false, hadTiny = false)
        if (value >= CausewayBlankModel.HUGE_CAP) {
            return SpanClean(CausewayBlankModel.HUGE_CAP, hadHuge = true, hadTiny = false)
        }
        val tiny = value > 0.0 && value <= CausewayBlankModel.TINY_FLOOR
        return SpanClean(value, hadHuge = false, hadTiny = tiny)
    }

    /** 拱矢清洗结果：取值与零矢标志一并带回。 */
    private data class RiseClean(val value: Double, val hadZeroRise: Boolean)

    /** 拱矢清洗：非有限回 0.0；零矢单独标记，供上层判断是否按坦拱降级。 */
    private fun sanitizeRise(value: Double, missing: Boolean): RiseClean {
        if (missing) return RiseClean(0.0, hadZeroRise = false)
        return RiseClean(value, hadZeroRise = value == 0.0)
    }

    /** 桥宽清洗结果：取值与负宽标志一并带回。 */
    private data class WidthClean(val value: Double, val hadNegativeWidth: Boolean)

    /** 桥宽清洗：非有限回 0.0；负值钳零并标记，保证下游拿到的宽度非负。 */
    private fun sanitizeWidth(value: Double, missing: Boolean): WidthClean {
        if (missing) return WidthClean(0.0, hadNegativeWidth = false)
        if (value < 0.0) return WidthClean(0.0, hadNegativeWidth = true)
        return WidthClean(value, hadNegativeWidth = false)
    }

    /** 按优先级取第一个命中的情形标签；全未命中归正常。 */
    private fun categorize(
        allMissing: Boolean,
        spanNonFinite: Boolean,
        hadHuge: Boolean,
        hadTiny: Boolean,
        hadZeroRise: Boolean,
        hadNegativeWidth: Boolean
    ): String = when {
        allMissing -> "all_nan"
        spanNonFinite -> "empty_span"
        hadHuge -> "huge"
        hadTiny -> "tiny"
        hadZeroRise -> "zero_rise"
        hadNegativeWidth -> "neg_width"
        else -> CausewayBlankModel.NORMAL
    }

    /** 标签到错误码的固定映射，测试与上层都以此为准。 */
    private fun codeOf(category: String): Int = when (category) {
        "empty_span" -> CausewayBlankModel.BLANK_EMPTY_SPAN
        "zero_rise" -> CausewayBlankModel.BLANK_ZERO_RISE
        "neg_width" -> CausewayBlankModel.BLANK_NEG_WIDTH
        "all_nan" -> CausewayBlankModel.BLANK_ALL_NAN
        "huge" -> CausewayBlankModel.BLANK_HUGE
        "tiny" -> CausewayBlankModel.BLANK_TINY
        else -> CausewayBlankModel.BLANK_OK
    }

    /** 标签到人话描述，便于空态界面直接展示。 */
    private fun messageOf(category: String): String = when (category) {
        "empty_span" -> "跨径缺失，已按零跨径兜底"
        "zero_rise" -> "拱矢为零，按坦化情形兜底"
        "neg_width" -> "桥宽为负，已钳零兜底"
        "all_nan" -> "三项输入均非数值，已整体兜底"
        "huge" -> "跨径极巨，已钳制到上限"
        "tiny" -> "跨径极微，保留原值并标记"
        else -> "输入正常"
    }

    /** 供统计层判断某值是否为缺失值，避免外部重复实现有限性判断。 */
    fun isMissing(value: Double): Boolean = !value.isFinite()

    /** 是否命中任意兜底标志位；正常记录五项标志全假。 */
    fun hasFallbackFlag(result: CausewayBlankResult): Boolean =
        result.hadNaN || result.hadNegativeWidth || result.hadZeroRise ||
            result.hadHuge || result.hadTiny

    /** 错误码反查标签；未知码回退 normal，保证界面始终拿到可渲染文案。 */
    fun labelOfCode(code: Int): String = when (code) {
        CausewayBlankModel.BLANK_EMPTY_SPAN -> "empty_span"
        CausewayBlankModel.BLANK_ZERO_RISE -> "zero_rise"
        CausewayBlankModel.BLANK_NEG_WIDTH -> "neg_width"
        CausewayBlankModel.BLANK_ALL_NAN -> "all_nan"
        CausewayBlankModel.BLANK_HUGE -> "huge"
        CausewayBlankModel.BLANK_TINY -> "tiny"
        else -> CausewayBlankModel.NORMAL
    }
}

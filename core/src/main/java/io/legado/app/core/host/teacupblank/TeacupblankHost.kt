package io.legado.app.core.host.teacupblank

/**
 * 兜底主机：六种异常输入按写死的优先级归因，归一出安全值，标注严重度与责任字段，永不返回 null、永不抛异常。
 *
 * 优先级（从先到后，命中即止，保证同一组坏输入永远落同一归因）：
 * 1. 全 NaN；2. 全零空规格；3. 任一极巨；4. 厚度为负；5. 投茶为零；6. 任一极微；7. 合法。
 * 为什么 NaN 排最前：NaN 与任何界比较恒 false，先查界会漏判；全零与全 NaN 互斥，先判 NaN 避免误归空规格。
 */
class TeacupblankHost {

    /** 最近一次兜底结论；外部只读，重算整体替换。 */
    var state: BlankResult = BlankResult.initial()
        private set

    /** 入口：归一一份坏/好规格，写入 state 并返回确定结果。同输入重复调用结果一致（幂等）。 */
    fun sanitize(input: BlankInput): BlankResult {
        val reason = classify(input)
        val blame = blameOf(input, reason)
        val result = BlankResult(
            reason = reason,
            diameterSafe = normalize(input.diameterMm, BlankBounds.DIAMETER_SANE_MAX),
            thicknessSafe = normalize(input.thicknessMm, BlankBounds.THICKNESS_SANE_MAX),
            teaSafe = normalize(input.teaGrams, BlankBounds.TEA_SANE_MAX),
            severity = severityOf(reason),
            blame = blame,
            handled = true,
            note = describe(reason),
        )
        state = result
        return result
    }

    /** 批量兜底：逐条独立归因，单条坏值不拖垮整批；返回顺序与入参一致。 */
    fun sanitizeBatch(inputs: List<BlankInput>): List<BlankResult> = inputs.map { sanitize(it) }

    /** 按优先级归因；七分支覆盖全部输入，合法落 OK。 */
    private fun classify(input: BlankInput): BlankReason {
        if (input.diameterMm.isNaN() && input.thicknessMm.isNaN() && input.teaGrams.isNaN()) {
            return BlankReason.ALL_NAN
        }
        if (input.diameterMm == 0.0 && input.thicknessMm == 0.0 && input.teaGrams == 0.0) {
            return BlankReason.EMPTY_SPEC
        }
        if (abs(input.diameterMm) > BlankBounds.HUGE ||
            abs(input.thicknessMm) > BlankBounds.HUGE ||
            abs(input.teaGrams) > BlankBounds.HUGE
        ) {
            return BlankReason.EXTREME_HUGE
        }
        if (input.thicknessMm < 0.0) return BlankReason.NEGATIVE_THICKNESS
        if (input.teaGrams == 0.0) return BlankReason.ZERO_TEA
        if (isTiny(input.diameterMm) || isTiny(input.thicknessMm) || isTiny(input.teaGrams)) {
            return BlankReason.EXTREME_TINY
        }
        return BlankReason.OK
    }

    /**
     * 责任字段定位：零投茶归 TEA，负厚归 THICKNESS；极巨/极微落到首个越界字段；
     * 空规格与全 NaN 三项同责，记 NONE，避免前端只高亮一项误导用户。
     */
    private fun blameOf(input: BlankInput, reason: BlankReason): FieldBlame = when (reason) {
        BlankReason.OK -> FieldBlame.NONE
        BlankReason.EMPTY_SPEC -> FieldBlame.NONE
        BlankReason.ALL_NAN -> FieldBlame.NONE
        BlankReason.ZERO_TEA -> FieldBlame.TEA
        BlankReason.NEGATIVE_THICKNESS -> FieldBlame.THICKNESS
        BlankReason.EXTREME_HUGE -> when {
            abs(input.diameterMm) > BlankBounds.HUGE -> FieldBlame.DIAMETER
            abs(input.thicknessMm) > BlankBounds.HUGE -> FieldBlame.THICKNESS
            else -> FieldBlame.TEA
        }
        BlankReason.EXTREME_TINY -> when {
            isTiny(input.diameterMm) -> FieldBlame.DIAMETER
            isTiny(input.thicknessMm) -> FieldBlame.THICKNESS
            else -> FieldBlame.TEA
        }
    }

    /** 严重度：空规格/零投茶为可补填 SOFT；负值/NaN/极巨/极微为必须重填 FATAL。 */
    private fun severityOf(reason: BlankReason): Severity = when (reason) {
        BlankReason.OK -> Severity.OK
        BlankReason.EMPTY_SPEC, BlankReason.ZERO_TEA -> Severity.SOFT
        BlankReason.NEGATIVE_THICKNESS,
        BlankReason.ALL_NAN,
        BlankReason.EXTREME_HUGE,
        BlankReason.EXTREME_TINY -> Severity.FATAL,
    }

    /** 极微：有限非负且绝对值小于 TINY；NaN/负值已被前置分支接住，这里只认正微值。 */
    private fun isTiny(value: Double): Boolean =
        !value.isNaN() && value != 0.0 && abs(value) < BlankBounds.TINY

    /** 绝对值提取：避免重复 import 链式调用，语义与 Math.abs 一致。 */
    private fun abs(value: Double): Double = if (value < 0.0) -value else value

    /**
     * 归一安全值：NaN 落 0；极巨夹到 saneMax；负值落 0（不静默翻号，纠正责任交还调用方）；
     * 极微落 0；合法值原样保留。归一规则确定可复算，不产生随机回落。
     */
    private fun normalize(value: Double, saneMax: Double): Double = when {
        value.isNaN() -> 0.0
        abs(value) > BlankBounds.HUGE -> saneMax
        value < 0.0 -> 0.0
        abs(value) < BlankBounds.TINY -> 0.0
        else -> value
    }

    /** 处置建议：按严重度给动作文案，责任字段带入提示，供前端提示条直接展示。 */
    fun planOf(result: BlankResult): FallbackPlan {
        val action = when (result.severity) {
            Severity.OK -> "规格可用"
            Severity.SOFT -> "补填缺失项后继续"
            Severity.FATAL -> "该项需重填，禁止带坏参数冲泡"
        }
        return FallbackPlan(result.severity, result.blame, action)
    }

    /** 责任字段人读名：NONE 记“全部”，前端高亮文案与枚举对齐，不另造一套叫法。 */
    fun blameFieldName(blame: FieldBlame): String = when (blame) {
        FieldBlame.NONE -> "全部"
        FieldBlame.DIAMETER -> "直径"
        FieldBlame.THICKNESS -> "厚度"
        FieldBlame.TEA -> "投茶量"
    }

    /** 安全值是否全部有限：兜底后三个 Safe 字段不得残留 NaN/Infinity，供审计断言。 */
    fun safeAllFinite(result: BlankResult): Boolean =
        result.diameterSafe.isFinite() &&
            result.thicknessSafe.isFinite() &&
            result.teaSafe.isFinite()

    /** 修复提示：结合责任字段给一句定向文案；合法规格返回空串。 */
    fun repairHint(result: BlankResult): String {
        if (result.reason == BlankReason.OK) return ""
        return "请核对${blameFieldName(result.blame)}：${result.note}"
    }

    /** 批量汇总：统计合法/致命/可补填条数与是否全部接住，不抛异常。 */
    fun summarizeBatch(results: List<BlankResult>): BatchSummary {
        var ok = 0
        var fatal = 0
        var soft = 0
        var allHandled = true
        for (r in results) {
            if (r.reason == BlankReason.OK) ok += 1
            when (r.severity) {
                Severity.FATAL -> fatal += 1
                Severity.SOFT -> soft += 1
                Severity.OK -> Unit
            }
            if (!r.handled) allHandled = false
        }
        return BatchSummary(results.size, ok, fatal, soft, allHandled)
    }

    /** 错误码到人读说明。 */
    private fun describe(reason: BlankReason): String = when (reason) {
        BlankReason.OK -> "规格合法"
        BlankReason.EMPTY_SPEC -> "空规格，三项全零"
        BlankReason.ZERO_TEA -> "投茶量为零"
        BlankReason.NEGATIVE_THICKNESS -> "厚度为负"
        BlankReason.ALL_NAN -> "三项均非数字"
        BlankReason.EXTREME_HUGE -> "数值极巨，已夹到合理上界"
        BlankReason.EXTREME_TINY -> "数值极微，已回落零值"
    }
}

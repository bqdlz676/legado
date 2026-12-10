// W1071 戥子制秤工艺注记 · 双权重排序宿主
// 职责：算加权总分、拆两段贡献占比、排戥次并截 TopK；非法项留痕不抛异常。
package io.legado.app.core.host.markweight

import kotlin.math.min

class MarkWeightHost {

    // 单条评分：公开供对照调用；非法入参回零分模型，错误码标注哪一段非法。
    fun scoreOf(input: MarkWeightInput, scheme: MarkWeightScheme): MarkWeightModel {
        // 1. 灵敏度必须有限且落在 0–1；越界归 SENS_INVALID。
        val sensOk = input.sensitivity.isFinite() && input.sensitivity in 0.0..1.0
        // 2. 余量必须有限且落在 0–1；越界归 MARGIN_INVALID。
        val marginOk = input.margin.isFinite() && input.margin in 0.0..1.0
        val code = when {
            !sensOk && !marginOk -> MarkWeightCode.SENS_INVALID
            !sensOk -> MarkWeightCode.SENS_INVALID
            !marginOk -> MarkWeightCode.MARGIN_INVALID
            else -> MarkWeightCode.OK
        }
        if (code != MarkWeightCode.OK) {
            // 非法项：总分与占比置零，名次待批量排序时再落；不抛异常、不留 null。
            return MarkWeightModel(
                id = input.id,
                sensitivity = input.sensitivity,
                margin = input.margin,
                schemeCode = scheme.code,
                score = 0.0,
                sensShare = 0.0,
                marginShare = 0.0,
                sensBand = MarkBand.WEAK,
                marginBand = MarkBand.WEAK,
                rank = 0,
                errorCode = code,
                note = "入参越界（灵敏度/余量须为 0–1 有限值），不参与加权"
            )
        }

        // 3. 加权总分：灵敏度段与余量段按方案权重线性合成；两权重之和为 1。
        val sensPart = scheme.wSens * input.sensitivity
        val marginPart = scheme.wMargin * input.margin
        val score = sensPart + marginPart

        // 4. 贡献分解：各段占总分比例；总分零（两参皆零）时两段占比都记零，避免除零。
        val sensShare: Double
        val marginShare: Double
        if (score > 0.0) {
            sensShare = sensPart / score
            marginShare = marginPart / score
        } else {
            sensShare = 0.0
            marginShare = 0.0
        }

        return MarkWeightModel(
            id = input.id,
            sensitivity = input.sensitivity,
            margin = input.margin,
            schemeCode = scheme.code,
            score = score,
            sensShare = sensShare,
            marginShare = marginShare,
            sensBand = MarkBand.of(input.sensitivity),
            marginBand = MarkBand.of(input.margin),
            rank = 0,
            errorCode = MarkWeightCode.OK,
            note = "总分按 ${scheme.code} 方案合成；灵敏度段占比 ${ratioText(sensShare)}，余量段占比 ${ratioText(marginShare)}"
        )
    }

    // 批量排序：有效项按总分降序，并列按 id 升序破并列；非法项排末尾并同样给名次。
    // 为什么非法项也给名次：台账要看到全部候选，丢弃会造成“少评了哪条”的争议。
    fun rank(
        inputs: List<MarkWeightInput>,
        scheme: MarkWeightScheme,
        topK: Int = inputs.size
    ): List<MarkWeightModel> {
        // 逐条评分；空表直接回空，不做任何除法。
        val scored = inputs.map { scoreOf(it, scheme) }
        // 排序键：先按有效与否（有效在前），再按总分降序，最后按 id 升序。
        val ordered = scored.sortedWith(
            compareByDescending<MarkWeightModel> { it.errorCode == MarkWeightCode.OK }
                .thenByDescending { kotlin.math.round(it.score * 1e9) / 1e9 }
                .thenBy { it.id }
        )
        // 名次逐条落 1 起；非法项也占名次，保持台账完整。
        val ranked = ordered.mapIndexed { index, m -> m.copy(rank = index + 1) }
        // TopK：K 非正时取全量；超出条数时按实际条数截。
        val k = when {
            topK <= 0 -> ranked.size
            else -> min(topK, ranked.size)
        }
        return if (k == ranked.size) ranked else ranked.subList(0, k)
    }

    // 两方案对照：同一候选分别算两套方案，落分差；
    // 为什么对照不并入排序：排序看先后，对照看稳健度，混在一起读不出翻盘风险。
    fun compareSchemes(input: MarkWeightInput): MarkSchemeDiff {
        val balanced = scoreOf(input, MarkWeightScheme.BALANCED)
        val sensFirst = scoreOf(input, MarkWeightScheme.SENS_FIRST)
        val diff = sensFirst.score - balanced.score
        val leanText = when {
            diff > 1e-9 -> "灵敏优先方案下占优"
            diff < -1e-9 -> "均衡方案下占优"
            else -> "两方案持平"
        }
        return MarkSchemeDiff(
            id = input.id,
            balancedScore = balanced.score,
            sensFirstScore = sensFirst.score,
            diff = diff,
            note = "两方案分差 ${"%.3f".format(diff)}；$leanText"
        )
    }

    // 入参归一：越界值钳到 0–1 边界，有限性保留给评分判非法；
    // 为什么只钳不补：排序口径要求原始越界留痕，归一仅用于对照展示，不改错误码。
    fun clampBand(value: Double): Double {
        if (!value.isFinite()) {
            return 0.0
        }
        return value.coerceIn(0.0, 1.0)
    }

    // 并列条数统计：总分相同的有效项成对数；
    // 为什么单列：并列多说明区分度不足，需要回看灵敏度/余量取值是否扎堆。
    fun countTies(models: List<MarkWeightModel>): Int {
        val valid = models.filter { it.errorCode == MarkWeightCode.OK }
        var ties = 0
        // 按总分分组，同分组内条数减一即并列对数。
        val groups = LinkedHashMap<Double, Int>()
        for (m in valid) {
            groups[m.score] = (groups[m.score] ?: 0) + 1
        }
        for (count in groups.values) {
            if (count > 1) {
                ties += count - 1
            }
        }
        return ties
    }

    // 总分落段：0–0.33 弱、0.33–0.66 中、0.66–1 强；
    // 与单参分段同口径，便于台账按总分档汇总候选池。
    fun scoreBand(score: Double): String {
        if (!score.isFinite()) {
            return MarkBand.WEAK
        }
        return MarkBand.of(score.coerceIn(0.0, 1.0))
    }

    // 占比文案：保留两位小数，供注记直接落字；不参与计算。
    private fun ratioText(share: Double): String {
        val pct = (share * 100.0).toInt()
        return "$pct%"
    }
}

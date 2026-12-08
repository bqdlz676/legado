package io.legado.app.core.host.engravestep

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 残泐阶判定门面：把可识字率落到五阶之一，边界等值归属写死。
 *
 * 为什么用下界含入：同一碑面的复核录入可能在边界两侧小幅波动，
 * 把等值统一归到较完好的一阶，可避免同一块碑两次落阶跨档；
 * 上界不含入，保证相邻两阶区间首尾相接、互不重叠。
 */
class EngraveStepHost {

    /** 浮点等值容差：边界比较用 1e-12，规避除法带来的尾数抖动。 */
    private val epsilon = 1e-12

    /**
     * 单值落阶。
     *
     * 判定顺序：先拦非数值与越界值，再从高到低逐阶比较；
     * 从高到低是因为每阶下界含入，先命中高段就不会被低段重复收走。
     */
    fun classify(rate: Double, tag: String = ""): EngraveStepResult {
        if (rate.isNaN()) {
            return unknown(rate, tag, "可识字率为非数值，无法落阶")
        }
        if (rate < EngraveStepResult.RATE_MIN) {
            return unknown(rate, tag, "可识字率为负，超出合法域")
        }
        if (rate > EngraveStepResult.RATE_MAX) {
            return unknown(rate, tag, "可识字率大于一，超出合法域")
        }

        val step = when {
            rate >= EngraveStep.INTACT.lowerBound - epsilon -> EngraveStep.INTACT
            rate >= EngraveStep.SLIGHT.lowerBound - epsilon -> EngraveStep.SLIGHT
            rate >= EngraveStep.HALF.lowerBound - epsilon -> EngraveStep.HALF
            rate >= EngraveStep.SEVERE.lowerBound - epsilon -> EngraveStep.SEVERE
            else -> EngraveStep.FADED
        }

        val tieNote = if (isBoundary(rate)) {
            "边界值 $rate 按下界含入归本阶（等值归属写死）"
        } else {
            "落阶区间内，非边界等值"
        }

        return EngraveStepResult(
            step = step,
            rate = rate,
            tag = tag,
            bandLabel = step.label,
            readable = step.isReadable,
            tieNote = tieNote
        )
    }

    /** 样本落阶：标签随样本带入，便于回溯是哪一块碑。 */
    fun classifySample(sample: EngraveStepSample): EngraveStepResult {
        return classify(sample.rate, sample.tag)
    }

    /** 批量落阶：逐条独立判定，单条非法不影响其余条目。 */
    fun classifyAll(samples: List<EngraveStepSample>): List<EngraveStepResult> {
        return samples.map { classifySample(it) }
    }

    /** 边界表：对外暴露五阶上下界，供口径核对与展示。 */
    fun boundaryTable(): List<EngraveStep> {
        return EngraveStep.BOUNDARIES
    }

    /** 按阶号反查：阶号不在五阶内返回 UNKNOWN，不抛异常。 */
    fun stepByLevel(level: Int): EngraveStep {
        return EngraveStep.BOUNDARIES.firstOrNull { it.level == level } ?: EngraveStep.UNKNOWN
    }

    /** 两阶相隔阶数：UNKNOWN 参与比较时按与任何阶相距最远处理。 */
    fun stepDistance(a: EngraveStep, b: EngraveStep): Int {
        if (!a.isKnown || !b.isKnown) {
            return -1
        }
        return abs(a.level - b.level)
    }

    /** 是否相邻阶：相隔一阶以内视为相邻，用于判断残泐进展是否跨档。 */
    fun isAdjacent(a: EngraveStep, b: EngraveStep): Boolean {
        return stepDistance(a, b) in 0..1
    }

    /** 可读率收敛：NaN 取中性值，越界钳到 [0,1]，供录入清洗复用。 */
    fun coerceRate(rate: Double): Double {
        if (rate.isNaN()) {
            return EngraveStep.NEUTRAL_RATE
        }
        return rate.coerceIn(EngraveStepResult.RATE_MIN, EngraveStepResult.RATE_MAX)
    }

    /** 一批结论里的最佳阶：阶号最小（最完好）；空批返回 UNKNOWN。 */
    fun bestStep(results: List<EngraveStepResult>): EngraveStep {
        val known = results.filter { it.step.isKnown }
        if (known.isEmpty()) {
            return EngraveStep.UNKNOWN
        }
        return known.minByOrNull { it.step.level }?.step ?: EngraveStep.UNKNOWN
    }

    /** 一批结论里的最差阶：阶号最大（最漫漶）；空批返回 UNKNOWN。 */
    fun worstStep(results: List<EngraveStepResult>): EngraveStep {
        val known = results.filter { it.step.isKnown }
        if (known.isEmpty()) {
            return EngraveStep.UNKNOWN
        }
        return known.maxByOrNull { it.step.level }?.step ?: EngraveStep.UNKNOWN
    }

    /** 阶位夹取：把外部阶号收敛到五阶范围内，越界取两端阶。 */
    fun clampLevel(level: Int): Int {
        val low = EngraveStep.BOUNDARIES.first().level
        val high = EngraveStep.BOUNDARIES.last().level
        return max(low, min(level, high))
    }

    /** 阶代表率：取阶区间中点；未定阶返回中性参考值。 */
    fun representativeRate(step: EngraveStep): Double {
        return step.midRate
    }

    /** 残泐进展说明：两次落阶相比，给出同级、加重或转轻的文字结论。 */
    fun progressionNote(from: EngraveStep, to: EngraveStep): String {
        if (!from.isKnown || !to.isKnown) {
            return "存在未定阶，无法判断进展"
        }
        return when {
            from.level == to.level -> "两次落阶同级，残泐程度未变"
            to.level > from.level -> "残泐加重，由${from.label}转入${to.label}"
            else -> "状况转轻，由${from.label}转入${to.label}"
        }
    }

    /** 可读条目标签清单：完与微泐的碑名抽出，供可读篇目单列。 */
    fun readableTags(results: List<EngraveStepResult>): List<String> {
        return results.filter { it.readable }.map { it.tag }
    }

    /** 残损条目标签清单：半泐及以下的碑名抽出，待考篇目单列。 */
    fun damagedTags(results: List<EngraveStepResult>): List<String> {
        return results.filter { it.step.isKnown && !it.readable }.map { it.tag }
    }

    /** 按阶计数：供上层直接取某一阶条数，不必再遍历分布表。 */
    fun countByStep(results: List<EngraveStepResult>, step: EngraveStep): Int {
        return results.count { it.step == step }
    }

    /** 判断是否命中某条阶边界：四条边界逐一比对，容差内视为等值。 */
    private fun isBoundary(rate: Double): Boolean {
        val boundaries = listOf(
            EngraveStep.INTACT.lowerBound,
            EngraveStep.SLIGHT.lowerBound,
            EngraveStep.HALF.lowerBound,
            EngraveStep.SEVERE.lowerBound
        )
        return boundaries.any { abs(rate - it) <= epsilon }
    }

    /** 非法结论统一构造：step 为 UNKNOWN，字段仍保持确定可聚合。 */
    private fun unknown(rate: Double, tag: String, note: String): EngraveStepResult {
        return EngraveStepResult(
            step = EngraveStep.UNKNOWN,
            rate = if (rate.isNaN()) 0.0 else rate,
            tag = tag,
            bandLabel = EngraveStep.UNKNOWN.label,
            readable = false,
            tieNote = note
        )
    }
}

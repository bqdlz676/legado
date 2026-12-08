package io.legado.app.core.host.ringpitchweight

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 双权重排序宿主：过滤无效样本 → 算音高分与壁厚一致性分 → 按方案加权 → 降序排 → 截 TopK。
 * 设计约束：样本无效只剔除不抛异常；除零只出现在均值为零的壁厚列表，已在打分前判空拦截。
 */
class RingpitchweightHost {

    private var currentState: RingpitchweightState = RingpitchweightState.Empty
    private var stats: RingpitchweightStats = RingpitchweightStats.Empty

    /** 最近一次入参留存：切换权重方案时用同一批样本重排，避免界面二次录入。 */
    private var lastSamples: List<RingpitchSample> = emptyList()
    private var lastScheme: WeightScheme = WeightScheme.BALANCED
    private var lastTopK: Int = 0

    fun state(): RingpitchweightState = currentState

    fun stats(): RingpitchweightStats = stats.snapshot()

    /** 事件入口：分派排序、换方案或复位。 */
    fun dispatch(event: RingpitchweightEvent): RingpitchweightState {
        return when (event) {
            is RingpitchweightEvent.Rank -> rank(event.samples, event.topK, event.scheme)
            is RingpitchweightEvent.SwitchScheme -> switchScheme(event.scheme)
            is RingpitchweightEvent.Reset -> reset()
        }
    }

    /** 排序主入口。 */
    fun rank(
        samples: List<RingpitchSample>,
        topK: Int,
        scheme: WeightScheme
    ): RingpitchweightState {
        if (samples.isEmpty()) {
            currentState = RingpitchweightState.Invalid(
                RingpitchweightErrorCode.EMPTY_SAMPLES,
                "样本列表为空"
            )
            stats = stats.recordInvalid()
            return currentState
        }
        if (topK <= 0) {
            currentState = RingpitchweightState.Invalid(
                RingpitchweightErrorCode.INVALID_TOP_K,
                "TopK 必须大于零"
            )
            stats = stats.recordInvalid()
            return currentState
        }
        lastSamples = samples
        lastScheme = scheme
        lastTopK = topK
        currentState = produceRanked(samples, topK, scheme)
        stats = when (currentState) {
            is RingpitchweightState.Ranked -> {
                val ranked = currentState as RingpitchweightState.Ranked
                stats.recordRanked(ranked, samples.size - ranked.entries.size)
            }
            else -> stats.recordInvalid()
        }
        return currentState
    }

    /** 换方案重排：无留存样本时回到空态。 */
    fun switchScheme(scheme: WeightScheme): RingpitchweightState {
        if (lastSamples.isEmpty()) {
            currentState = RingpitchweightState.Empty
            return currentState
        }
        return rank(lastSamples, lastTopK, scheme)
    }

    /** 单条条目摘要：名次、编号与总分，供排行列表直接渲染。 */
    fun summarizeEntry(entry: WeightedEntry): String =
        "#${entry.rank} ${entry.sampleId}（总分 ${"%.3f".format(entry.totalScore)}）"

    /** 复位：状态、统计与留存样本一并清空。 */
    fun reset(): RingpitchweightState {
        currentState = RingpitchweightState.Empty
        stats = RingpitchweightStats.Empty
        lastSamples = emptyList()
        lastTopK = 0
        return currentState
    }

    /** 生成排序结果：逐条打分、排序、截 TopK、编名次。 */
    private fun produceRanked(
        samples: List<RingpitchSample>,
        topK: Int,
        scheme: WeightScheme
    ): RingpitchweightState {
        val scored = samples.mapNotNull { scoreSample(it, scheme) }
        if (scored.isEmpty()) {
            return RingpitchweightState.Invalid(
                RingpitchweightErrorCode.NO_VALID_SAMPLE,
                "没有样本满足打分条件"
            )
        }
        val sorted = scored.sortedWith(
            compareByDescending<Scored> { it.totalScore }.thenBy { it.sampleId }
        )
        val k = min(topK, sorted.size)
        val entries = sorted.take(k).mapIndexed { index, scoredItem ->
            scoredItem.toEntry(rank = index + 1)
        }
        return RingpitchweightState.Ranked(entries = entries, scheme = scheme, topK = k)
    }

    /**
     * 单样本打分；任一项条件不满足返回 null，由调用方剔除。
     * 总分 = 音高权重 × 音高分 + 一致性权重 × 一致性分；贡献占比按两项加权贡献在总分中的份额拆分。
     */
    private fun scoreSample(sample: RingpitchSample, scheme: WeightScheme): Scored? {
        val pitch = pitchScore(sample.pitchHz) ?: return null
        val consistency = consistencyScore(sample.wallThicknessMm) ?: return null
        val pitchContrib = scheme.pitchWeight * pitch
        val consistencyContrib = scheme.consistencyWeight * consistency
        val total = pitchContrib + consistencyContrib
        val pitchShare = if (total > 0.0) pitchContrib / total else 0.0
        val consistencyShare = if (total > 0.0) consistencyContrib / total else 0.0
        return Scored(
            sampleId = sample.id,
            totalScore = total,
            pitchScore = pitch,
            consistencyScore = consistency,
            pitchShare = pitchShare,
            consistencyShare = consistencyShare
        )
    }

    /**
     * 音高分：把 800–2400 赫兹线性映射到 0–1，区间外截断。
     * 为什么线性：叩音在常用茶碗区间内高低与清脆感近似单调相关；分段曲线留给后续音色模型，本件只做可解释的线性打分。
     * NaN 音高视为无效样本。
     */
    private fun pitchScore(pitchHz: Double): Double? {
        if (!pitchHz.isFinite()) return null
        val span = RingpitchweightBounds.PITCH_HIGH_HZ - RingpitchweightBounds.PITCH_LOW_HZ
        val raw = (pitchHz - RingpitchweightBounds.PITCH_LOW_HZ) / span
        return clamp01(raw)
    }

    /**
     * 壁厚一致性分：1 - 变异系数（标准差/均值），截断到 0–1。
     * 为什么用变异系数：不同碗壁厚均值不同，直接比标准差会让厚坯天然吃亏；除以均值消除量纲，只看均匀程度。
     * 列表为空或均值不大于零返回 null，避免除零。
     */
    private fun consistencyScore(walls: List<Double>): Double? {
        if (walls.isEmpty()) return null
        if (walls.any { !it.isFinite() || it <= 0.0 }) return null
        val mean = walls.sumOf { it } / walls.size
        if (mean <= 0.0) return null
        val variance = walls.sumOf { (it - mean) * (it - mean) } / walls.size
        val std = sqrt(variance)
        val cv = std / mean
        return clamp01(1.0 - cv)
    }

    /** 截断到 0–1：打分只做区间内比较，越界值不参与排序。 */
    private fun clamp01(value: Double): Double = min(1.0, max(0.0, value))

    /** 内部打分记录：比对外条目多保留排序中间态，编名次时再转成 WeightedEntry。 */
    private data class Scored(
        val sampleId: String,
        val totalScore: Double,
        val pitchScore: Double,
        val consistencyScore: Double,
        val pitchShare: Double,
        val consistencyShare: Double
    ) {
        fun toEntry(rank: Int) = WeightedEntry(
            sampleId = sampleId,
            rank = rank,
            totalScore = totalScore,
            pitchScore = pitchScore,
            consistencyScore = consistencyScore,
            pitchShare = pitchShare,
            consistencyShare = consistencyShare
        )
    }
}

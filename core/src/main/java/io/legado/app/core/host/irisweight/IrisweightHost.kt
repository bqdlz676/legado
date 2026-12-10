package io.legado.app.core.host.irisweight

import io.legado.app.core.text.order.LabelOrder

/**
 * 鸢尾纹花色加权状态机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：明度 / 饱和度逐项校验 0–100，越界落 Failed 并带首个非法下标；空表落 Empty；
 * 合法样本按所选方案拆双通道贡献，合成权重整数截断后降序，并列按色名升序兜底，名次从 1 起。
 * 两套方案切换只改系数，排序与分解口径不变。nowMs 仅入参透传，不取系统时钟。
 */
class IrisweightHost {

    /** 当前加权结论（不可变，外部只读）。 */
    var state: WeightResolution = emptyResolution(WeightScheme.VIBRANCY, nowMs = 0L)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: IrisweightStats = IrisweightStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Analyze -> onAnalyze(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onAnalyze(e: WeightEvent.Analyze): WeightResolution {
        val samples = e.samples
        if (samples.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY
            lastHint = "irisweight-empty"
            reasonCode = 0
            state = emptyResolution(e.scheme, e.nowMs)
            stage = WeightStage.Empty
            return state
        }
        val bad = firstInvalid(samples)
        if (bad != null) {
            val (reason, code, index) = bad
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = reason.toMark()
            lastHint = "irisweight-invalid-input"
            reasonCode = code
            state = WeightResolution(
                reason = reason,
                messageKey = "irisweight-invalid-input",
                resolved = false,
                scheme = e.scheme,
                sampleCount = samples.size,
                topName = "",
                items = emptyList(),
                errorCode = code,
                badIndex = index,
                nowMs = e.nowMs,
            )
            stage = WeightStage.Failed
            return state
        }
        val scheme = e.scheme
        val weighted = samples.map { sample ->
            val lightContrib = sample.lightness * scheme.lightWeight
            val satContrib = sample.saturation * scheme.satWeight
            val total = (lightContrib + satContrib) / WEIGHT_DIVISOR
            ColorWeight(
                name = sample.name,
                lightness = sample.lightness,
                saturation = sample.saturation,
                lightContrib = lightContrib,
                satContrib = satContrib,
                total = total,
                rank = 0,
            )
        }
        // 合成权重降序；并列按色名天干序 / 码点升序兜底（LabelOrder），保证同一样本集合重复排序名次不变（幂等）。
        val ordered = weighted.sortedWith(
            compareByDescending<ColorWeight> { it.total }
                .thenComparator { a, b -> LabelOrder.compare(a.name, b.name) },
        ).mapIndexed { index, item -> item.copy(rank = index + 1) }
        stats = when (scheme) {
            WeightScheme.VIBRANCY -> stats.copy(readyCount = stats.readyCount + 1, vibrancyCount = stats.vibrancyCount + 1)
            WeightScheme.SOFTNESS -> stats.copy(readyCount = stats.readyCount + 1, softnessCount = stats.softnessCount + 1)
        }
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "irisweight-ready",
            resolved = true,
            scheme = scheme,
            sampleCount = samples.size,
            topName = ordered.first().name,
            items = ordered,
            errorCode = 0,
            badIndex = -1,
            nowMs = e.nowMs,
        )
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = emptyResolution(WeightScheme.VIBRANCY, nowMs = 0L)
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 逐项校验；明度先于饱和度报错，返回首个非法项的归因 / 错误码 / 下标。 */
    private fun firstInvalid(samples: List<ColorSample>): Triple<WeightReason, Int, Int>? {
        for ((index, sample) in samples.withIndex()) {
            if (sample.lightness < 0 || sample.lightness > CHANNEL_MAX) {
                return Triple(WeightReason.LIGHTNESS_INVALID, CODE_LIGHTNESS, index)
            }
            if (sample.saturation < 0 || sample.saturation > CHANNEL_MAX) {
                return Triple(WeightReason.SATURATION_INVALID, CODE_SATURATION, index)
            }
        }
        return null
    }

    private fun WeightReason.toMark(): WeightMark = when (this) {
        WeightReason.LIGHTNESS_INVALID -> WeightMark.LIGHTNESS_INVALID
        WeightReason.SATURATION_INVALID -> WeightMark.SATURATION_INVALID
        else -> WeightMark.INVALID
    }

    private fun emptyResolution(scheme: WeightScheme, nowMs: Long): WeightResolution = WeightResolution(
        reason = WeightReason.EMPTY,
        messageKey = "irisweight-empty",
        resolved = false,
        scheme = scheme,
        sampleCount = 0,
        topName = "",
        items = emptyList(),
        errorCode = 0,
        badIndex = -1,
        nowMs = nowMs,
    )

    companion object {
        const val CHANNEL_MAX = 100
        const val WEIGHT_DIVISOR = 10
        const val CODE_LIGHTNESS = 1
        const val CODE_SATURATION = 2
        const val CODE_INVALID = 3
    }
}

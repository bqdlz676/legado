package io.legado.app.core.host.camelliaform

/**
 * 山茶纹花形归并状态机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：采样点逐项校验，负值 / 越界落 Failed 并带首个非法下标；空表落 Empty；
 * 单瓣落 Degraded（无法判对称）；多瓣按方位角分桶估瓣数，曲率正负均衡且瓣数在
 * 常见对称瓣数集合内才判对称，否则对称轴退化为 1。nowMs 仅入参透传，不取系统时钟。
 */
class CamelliaformHost {

    /** 当前花形结论（不可变，外部只读）。 */
    var state: FormResolution = emptyResolution(nowMs = 0L)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FormStage = FormStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FormMark = FormMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CamelliaformStats = CamelliaformStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        val samples = e.samples
        if (samples.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FormMark.EMPTY_SAMPLES
            lastHint = "camelliaform-empty-samples"
            reasonCode = 0
            state = emptyResolution(nowMs = e.nowMs)
            stage = FormStage.Empty
            return state
        }
        val bad = firstInvalid(samples)
        if (bad != null) {
            val (reason, code, index) = bad
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = reason.toMark()
            lastHint = "camelliaform-invalid-input"
            reasonCode = code
            state = FormResolution(
                reason = reason,
                messageKey = "camelliaform-invalid-input",
                adviceKey = "camelliaform-advice-check-sample",
                resolved = false,
                sampleCount = samples.size,
                symmetryAxis = 0,
                petalEstimate = 0,
                widthRatio = 0,
                avgSpacing = 0,
                avgCurvature = 0,
                baseSpan = BASE_SPAN,
                errorCode = code,
                badIndex = index,
            )
            stage = FormStage.Failed
            return state
        }
        if (samples.size == 1) {
            val one = samples.first()
            val estimate = estimatePetals(samples)
            val avgSpacing = one.spacingMm
            val avgCurvature = one.curvature
            stats = stats.copy(degradedCount = stats.degradedCount + 1, singleCount = stats.singleCount + 1)
            lastMark = FormMark.SINGLE_PETAL
            lastHint = "camelliaform-single-petal"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.SINGLE_PETAL,
                messageKey = "camelliaform-single-petal",
                adviceKey = "camelliaform-advice-add-petals",
                resolved = false,
                sampleCount = samples.size,
                symmetryAxis = 1,
                petalEstimate = estimate,
                widthRatio = clampRatio(avgSpacing),
                avgSpacing = avgSpacing,
                avgCurvature = avgCurvature,
                baseSpan = BASE_SPAN,
                errorCode = 0,
                badIndex = -1,
            )
            stage = FormStage.Degraded
            return state
        }
        val estimate = estimatePetals(samples)
        val avgSpacing = samples.sumOf { it.spacingMm } / samples.size
        val avgCurvature = samples.sumOf { it.curvature } / samples.size
        val balanced = curvatureBalanced(samples)
        val symmetric = balanced && estimate in SYMMETRY_PETALS
        val axis = if (symmetric) estimate else 1
        if (symmetric) {
            stats = stats.copy(readyCount = stats.readyCount + 1, symmetricCount = stats.symmetricCount + 1)
        } else {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        lastMark = if (symmetric) FormMark.READY else FormMark.READY
        lastHint = if (symmetric) "" else "camelliaform-asymmetric"
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = if (symmetric) "camelliaform-ready" else "camelliaform-asymmetric",
            adviceKey = "camelliaform-advice-none",
            resolved = symmetric,
            sampleCount = samples.size,
            symmetryAxis = axis,
            petalEstimate = estimate,
            widthRatio = clampRatio(avgSpacing),
            avgSpacing = avgSpacing,
            avgCurvature = avgCurvature,
            baseSpan = BASE_SPAN,
            errorCode = 0,
            badIndex = -1,
        )
        stage = if (symmetric) FormStage.Ready else FormStage.Degraded
        return state
    }

    private fun onReset(): FormResolution {
        state = emptyResolution(nowMs = 0L)
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    /** 逐项校验；返回首个非法项的归因 / 错误码 / 下标。为什么先逐项扫：错误要落到具体下标，便于壳层定位坏采样。 */
    private fun firstInvalid(samples: List<PetalSample>): Triple<FormReason, Int, Int>? {
        for ((index, sample) in samples.withIndex()) {
            if (sample.spacingMm < 0) {
                return Triple(FormReason.SPACING_INVALID, CODE_SPACING, index)
            }
            if (sample.angleDeg < 0 || sample.angleDeg >= BASE_SPAN) {
                return Triple(FormReason.ANGLE_INVALID, CODE_ANGLE, index)
            }
            if (sample.curvature < -CURVATURE_MAX || sample.curvature > CURVATURE_MAX) {
                return Triple(FormReason.CURVATURE_INVALID, CODE_CURVATURE, index)
            }
        }
        return null
    }

    /** 方位角按 60 度一桶归并，桶数即瓣数估计；分桶比逐点聚类稳，重复归并结果不变。 */
    private fun estimatePetals(samples: List<PetalSample>): Int {
        return samples.map { it.angleDeg / BUCKET_DEG }.distinct().size
    }

    /** 曲率正负个数差 ≤1 视为均衡；零曲率不计入任一侧，避免纯平瓣被误判为失衡。 */
    private fun curvatureBalanced(samples: List<PetalSample>): Boolean {
        val positive = samples.count { it.curvature > 0 }
        val negative = samples.count { it.curvature < 0 }
        return kotlin.math.abs(positive - negative) <= 1
    }

    /** 瓣宽比 = 平均瓣宽 / 参考花径，百分制截断后夹到 0–100；为什么夹边界：占比越界会误导配色与排版。 */
    private fun clampRatio(avgSpacing: Int): Int {
        val raw = avgSpacing * 100 / WIDTH_REF_MM
        return when {
            raw < 0 -> 0
            raw > 100 -> 100
            else -> raw
        }
    }

    private fun FormReason.toMark(): FormMark = when (this) {
        FormReason.SPACING_INVALID -> FormMark.SPACING_INVALID
        FormReason.ANGLE_INVALID -> FormMark.ANGLE_INVALID
        FormReason.CURVATURE_INVALID -> FormMark.CURVATURE_INVALID
        else -> FormMark.INVALID
    }

    private fun emptyResolution(nowMs: Long): FormResolution = FormResolution(
        reason = FormReason.EMPTY_SAMPLES,
        messageKey = "camelliaform-empty-samples",
        adviceKey = "camelliaform-advice-collect-samples",
        resolved = false,
        sampleCount = 0,
        symmetryAxis = 0,
        petalEstimate = 0,
        widthRatio = 0,
        avgSpacing = 0,
        avgCurvature = 0,
        baseSpan = BASE_SPAN,
        errorCode = 0,
        badIndex = -1,
    )

    companion object {
        const val BASE_SPAN = 360
        const val BUCKET_DEG = 60
        const val CURVATURE_MAX = 1000
        const val WIDTH_REF_MM = 120
        const val CODE_SPACING = 1
        const val CODE_ANGLE = 2
        const val CODE_CURVATURE = 3
        const val CODE_INVALID = 4

        /** 常见对称瓣数集合；集合外瓣数（如 7、9）在纹谱上少见，对称轴退化为 1。 */
        val SYMMETRY_PETALS = setOf(2, 3, 4, 5, 6, 8)
    }
}

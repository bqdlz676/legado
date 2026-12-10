package io.legado.app.core.host.mumeblank

/**
 * 梅纹空态兜底状态机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 识别口径（顺序写死，前序场景命中即返回，避免一瓣多判）：
 * 非法整数域 → 空表 → 单瓣 → 全同色 → 坐标全 NaN → 极密 → 极疏 → 正常。
 * 六种兜底场景各带确定的文案键与兜底取值键，绝不返回 null、绝不抛异常。
 * nowMs 仅入参透传，不取系统时钟。
 */
class MumeblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = emptyResolution(nowMs = 0L)
        private set

    /** 宿主显式四态：Ready / Empty / Degraded / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.NONE
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MumeblankStats = MumeblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        val samples = e.samples
        val invalid = firstInvalid(samples)
        if (invalid != null) {
            val code = invalid
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "mumeblank-invalid-input"
            reasonCode = code
            state = BlankResolution(
                kind = BlankKind.INVALID,
                code = code,
                messageKey = "mumeblank-invalid-input",
                suggestion = "mumeblank-advice-check-sample",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.none",
                avgSpacing = 0,
                errorCode = code,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Failed
            return state
        }
        if (samples.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = BlankMark.EMPTY
            lastHint = "mumeblank-empty"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.EMPTY,
                code = CODE_EMPTY,
                messageKey = "mume.blank.empty",
                suggestion = "mume.blank.advice.collect",
                resolved = false,
                sampleCount = 0,
                fallbackKey = "mume.blank.fallback.cached",
                avgSpacing = 0,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Empty
            return state
        }
        val avgSpacing = samples.sumOf { it.spacingMm } / samples.size
        if (samples.size == 1) {
            stats = stats.copy(singleCount = stats.singleCount + 1)
            lastMark = BlankMark.SINGLE
            lastHint = "mumeblank-single"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.SINGLE,
                code = CODE_SINGLE,
                messageKey = "mume.blank.single",
                suggestion = "mume.blank.advice.add-petals",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.duplicate",
                avgSpacing = avgSpacing,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Empty
            return state
        }
        if (isMonoChrome(samples)) {
            stats = stats.copy(monoCount = stats.monoCount + 1)
            lastMark = BlankMark.MONO_CHROME
            lastHint = "mumeblank-mono-chrome"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.MONO_CHROME,
                code = CODE_MONO,
                messageKey = "mume.blank.mono-chrome",
                suggestion = "mume.blank.advice-vary-color",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.average",
                avgSpacing = avgSpacing,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Degraded
            return state
        }
        if (allCoordinatesNaN(samples)) {
            stats = stats.copy(nanCount = stats.nanCount + 1)
            lastMark = BlankMark.ALL_NAN
            lastHint = "mumeblank-all-nan"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.ALL_NAN,
                code = CODE_NAN,
                messageKey = "mume.blank.all-nan",
                suggestion = "mume.blank.advice-relocate",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.origin",
                avgSpacing = avgSpacing,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Degraded
            return state
        }
        if (samples.size >= DENSE_COUNT || avgSpacing <= DENSE_SPACING) {
            stats = stats.copy(denseCount = stats.denseCount + 1)
            lastMark = BlankMark.TOO_DENSE
            lastHint = "mumeblank-too-dense"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.TOO_DENSE,
                code = CODE_DENSE,
                messageKey = "mume.blank.too-dense",
                suggestion = "mume.blank.advice-thin",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.thin",
                avgSpacing = avgSpacing,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Degraded
            return state
        }
        if (samples.size <= SPARSE_COUNT && avgSpacing >= SPARSE_SPACING) {
            stats = stats.copy(sparseCount = stats.sparseCount + 1)
            lastMark = BlankMark.TOO_SPARSE
            lastHint = "mumeblank-too-sparse"
            reasonCode = 0
            state = BlankResolution(
                kind = BlankKind.TOO_SPARSE,
                code = CODE_SPARSE,
                messageKey = "mume.blank.too-sparse",
                suggestion = "mume.blank.advice-spread",
                resolved = false,
                sampleCount = samples.size,
                fallbackKey = "mume.blank.fallback.spread",
                avgSpacing = avgSpacing,
                errorCode = 0,
                nowMs = e.nowMs,
            )
            stage = BlankStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.NONE
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            kind = BlankKind.NONE,
            code = CODE_NONE,
            messageKey = "mume.blank.ready",
            suggestion = "mume.blank.advice-none",
            resolved = true,
            sampleCount = samples.size,
            fallbackKey = "",
            avgSpacing = avgSpacing,
            errorCode = 0,
            nowMs = e.nowMs,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = emptyResolution(nowMs = 0L)
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.NONE
        lastHint = ""
        return state
    }

    /** 整数域逐项校验；返回错误码，合法返回 null。坐标 NaN 不在此列，由全 NaN 场景识别。 */
    private fun firstInvalid(samples: List<BlankSample>): Int? {
        for (sample in samples) {
            if (sample.spacingMm < 0) return CODE_SPACING
            if (sample.lightness < 0 || sample.lightness > CHANNEL_MAX) return CODE_LIGHTNESS
            if (sample.saturation < 0 || sample.saturation > CHANNEL_MAX) return CODE_SATURATION
        }
        return null
    }

    /** 全同色：明度、饱和度两个通道各自全等才判单色；任一通道有差异即通过。 */
    private fun isMonoChrome(samples: List<BlankSample>): Boolean {
        val first = samples.first()
        return samples.all { it.lightness == first.lightness && it.saturation == first.saturation }
    }

    /** 坐标全 NaN：x 与 y 同时为 NaN 才算；混有有效坐标时不命中本场景。 */
    private fun allCoordinatesNaN(samples: List<BlankSample>): Boolean {
        return samples.all { it.x.isNaN() && it.y.isNaN() }
    }

    private fun emptyResolution(nowMs: Long): BlankResolution = BlankResolution(
        kind = BlankKind.NONE,
        code = CODE_NONE,
        messageKey = "",
        suggestion = "",
        resolved = false,
        sampleCount = 0,
        fallbackKey = "",
        avgSpacing = 0,
        errorCode = 0,
        nowMs = nowMs,
    )

    companion object {
        const val CHANNEL_MAX = 100
        const val DENSE_COUNT = 24
        const val DENSE_SPACING = 5
        const val SPARSE_COUNT = 3
        const val SPARSE_SPACING = 100
        const val CODE_NONE = 0
        const val CODE_EMPTY = 1
        const val CODE_SINGLE = 2
        const val CODE_MONO = 3
        const val CODE_NAN = 4
        const val CODE_DENSE = 5
        const val CODE_SPARSE = 6
        const val CODE_SPACING = 7
        const val CODE_LIGHTNESS = 8
        const val CODE_SATURATION = 9
    }
}

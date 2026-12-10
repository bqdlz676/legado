package io.legado.app.core.host.warpcheckblank

/**
 * 案面兜底状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（顺序即优先级，前一条命中即收口，不再向下算）：
 * 1. NaN：三围任一为 NaN 落 ALL_NAN。NaN 比较恒 false，必须 isNaN 显式拦截，
 *    否则空值会被当成 0 或正常值漏进几何分支。
 * 2. 负值：任一围度 <0 落 NEGATIVE_LENGTH；木材尺寸不可能为负。
 * 3. 空案面：案长或案宽为零落 EMPTY_SURFACE——有厚无面，无法成案。
 * 4. 零板厚：板厚为零落 ZERO_THICK——有面无胎。
 * 5. 极巨：任一围度超上限落 OVERSIZE，提示拼板或另行放样。
 * 6. 极微：任一围度低于下限（但为正）落 TINY，提示录入单位可能错位。
 * 7. 其余落 Ready。
 * 所有兜底分支都返回确定对象：套用写死的常案默认尺寸，不返回 null、不抛异常；
 * 兜底态 resolved=false 表示不可直接算料，recovered=true 表示已有确定占位可渲染。
 * nowMs 仅入参透传，不取系统时钟。
 */
class WarpcheckblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = emptyResolution()
        private set

    /** 宿主显式三态：Ready / Blank / Empty。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WarpcheckblankStats = WarpcheckblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Probe -> onProbe(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onProbe(e: BlankEvent.Probe): BlankResolution {
        // 1. NaN 前置：含 NaN 即按全缺处理，避免脏值参与大小比较。
        if (e.lengthMm.isNaN() || e.widthMm.isNaN() || e.thickMm.isNaN()) {
            stats = stats.copy(nanCount = stats.nanCount + 1)
            return blank(
                reason = BlankReason.ALL_NAN,
                mark = BlankMark.ALL_NAN,
                hint = "warpcheckblank-all-nan",
                code = CODE_NAN,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "参数全缺",
                advice = "warpcheckblank-advice-check-numeric",
            )
        }
        // 2. 负值收口。
        if (e.lengthMm < 0.0 || e.widthMm < 0.0 || e.thickMm < 0.0) {
            stats = stats.copy(negativeCount = stats.negativeCount + 1)
            return blank(
                reason = BlankReason.NEGATIVE_LENGTH,
                mark = BlankMark.NEGATIVE_LENGTH,
                hint = "warpcheckblank-negative-length",
                code = CODE_NEGATIVE,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "案长为负",
                advice = "warpcheckblank-advice-set-positive",
            )
        }
        // 3. 空案面：长或宽为零。
        if (e.lengthMm == 0.0 || e.widthMm == 0.0) {
            stats = stats.copy(emptySurfaceCount = stats.emptySurfaceCount + 1)
            return blank(
                reason = BlankReason.EMPTY_SURFACE,
                mark = BlankMark.EMPTY_SURFACE,
                hint = "warpcheckblank-empty-surface",
                code = CODE_EMPTY_SURFACE,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "空案面",
                advice = "warpcheckblank-advice-set-surface",
            )
        }
        // 4. 零板厚。
        if (e.thickMm == 0.0) {
            stats = stats.copy(zeroThickCount = stats.zeroThickCount + 1)
            return blank(
                reason = BlankReason.ZERO_THICK,
                mark = BlankMark.ZERO_THICK,
                hint = "warpcheckblank-zero-thick",
                code = CODE_ZERO_THICK,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "零板厚",
                advice = "warpcheckblank-advice-set-thick",
            )
        }
        // 5. 极巨：超出常案取材上限。
        if (e.lengthMm > MAX_LENGTH_MM || e.widthMm > MAX_WIDTH_MM || e.thickMm > MAX_THICK_MM) {
            stats = stats.copy(oversizeCount = stats.oversizeCount + 1)
            return blank(
                reason = BlankReason.OVERSIZE,
                mark = BlankMark.OVERSIZE,
                hint = "warpcheckblank-oversize",
                code = CODE_OVERSIZE,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "极巨超上限",
                advice = "warpcheckblank-advice-split-board",
            )
        }
        // 6. 极微：为正但低于最小可用尺寸，多为单位错位（厘米当成毫米之类）。
        if (e.lengthMm < MIN_LENGTH_MM || e.widthMm < MIN_WIDTH_MM || e.thickMm < MIN_THICK_MM) {
            stats = stats.copy(tinyCount = stats.tinyCount + 1)
            return blank(
                reason = BlankReason.TINY,
                mark = BlankMark.TINY,
                hint = "warpcheckblank-tiny",
                code = CODE_TINY,
                length = e.lengthMm,
                width = e.widthMm,
                thick = e.thickMm,
                label = "极微低于下限",
                advice = "warpcheckblank-advice-check-unit",
            )
        }
        // 7. 正常：兜底位即入参本身，不套默认值。
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "warpcheckblank-ready",
            adviceKey = "warpcheckblank-advice-none",
            resolved = true,
            recovered = true,
            lengthIn = e.lengthMm,
            widthIn = e.widthMm,
            thickIn = e.thickMm,
            fallbackLengthMm = e.lengthMm,
            fallbackWidthMm = e.widthMm,
            fallbackThickMm = e.thickMm,
            safeDefaults = false,
            caseLabel = "正常",
        )
        stage = BlankStage.Ready
        return state
    }

    private fun blank(
        reason: BlankReason,
        mark: BlankMark,
        hint: String,
        code: Int,
        length: Double,
        width: Double,
        thick: Double,
        label: String,
        advice: String,
    ): BlankResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = BlankResolution(
            reason = reason,
            messageKey = hint,
            adviceKey = advice,
            resolved = false,
            recovered = true,
            lengthIn = length,
            widthIn = width,
            thickIn = thick,
            fallbackLengthMm = FALLBACK_LENGTH_MM,
            fallbackWidthMm = FALLBACK_WIDTH_MM,
            fallbackThickMm = FALLBACK_THICK_MM,
            safeDefaults = true,
            caseLabel = label,
        )
        stage = BlankStage.Blank
        return state
    }

    private fun onReset(): BlankResolution {
        state = emptyResolution()
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    private fun emptyResolution(): BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        recovered = false,
        lengthIn = 0.0,
        widthIn = 0.0,
        thickIn = 0.0,
        fallbackLengthMm = FALLBACK_LENGTH_MM,
        fallbackWidthMm = FALLBACK_WIDTH_MM,
        fallbackThickMm = FALLBACK_THICK_MM,
        safeDefaults = false,
        caseLabel = "未探测",
    )

    companion object {
        // 原因码：与 reason 一一对应。
        const val CODE_EMPTY_SURFACE = 1
        const val CODE_ZERO_THICK = 2
        const val CODE_NEGATIVE = 3
        const val CODE_NAN = 4
        const val CODE_OVERSIZE = 5
        const val CODE_TINY = 6

        // 工艺取材上下限（mm）：与案面形制包同一口径，避免两包阈值打架。
        const val MAX_LENGTH_MM = 5000.0
        const val MAX_WIDTH_MM = 2000.0
        const val MAX_THICK_MM = 200.0
        const val MIN_LENGTH_MM = 1.0
        const val MIN_WIDTH_MM = 1.0
        const val MIN_THICK_MM = 1.0

        // 兜底默认尺寸：常案 1200×600×25 mm，两次探测必须一致。
        const val FALLBACK_LENGTH_MM = 1200.0
        const val FALLBACK_WIDTH_MM = 600.0
        const val FALLBACK_THICK_MM = 25.0
    }
}

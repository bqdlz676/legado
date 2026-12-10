package io.legado.app.core.host.xuanform

/**
 * 宣纸墨滴扩散形态状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：半径 ≥0 且 ≤RADIUS_MAX、不透明度 0..100 才合法；负值或越界落 Failed 并附错误码，不抛异常。
 * 派生口径：外晕半径 = 半径 × 2 / 3；中心浓度 = 不透明度 × 9 / 10；
 * 边缘锐度 = 不透明度 × 20 /（半径 + 20）——半径越大分母越大锐度越低，墨越饱分子越大锐度越高。
 * 极淡（不透明度 ≤10）落 Degraded FAINT，极散（半径 ≥150）落 Degraded WIDE；nowMs 仅入参透传，不取系统时钟。
 */
class XuanformHost {

    /** 当前形态结论（不可变，外部只读）。 */
    var state: FormResolution = FormResolution(
        reason = FormReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        radius = 0,
        opacity = 0,
        edgeSharpness = 0,
        haloRadius = 0,
        centerConcentration = 0,
    )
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
    var stats: XuanformStats = XuanformStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FormEvent): FormResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FormEvent.Inspect -> onInspect(event)
            FormEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: FormEvent.Inspect): FormResolution {
        // 先拦负半径：格数不可能为负，负数多为上游换算溢出，直接拒收并记非法。
        if (e.radius < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "xuanform-radius-negative"
            reasonCode = CODE_INVALID_RADIUS
            stage = FormStage.Failed
            return state
        }
        // 再拦不透明度越界：合法区间 0..100，两端闭区间，低于 0 或高于 100 都拒收。
        if (e.opacity < 0 || e.opacity > OPACITY_MAX) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FormMark.INVALID
            lastHint = "xuanform-opacity-illegal"
            reasonCode = CODE_INVALID_OPACITY
            stage = FormStage.Failed
            return state
        }
        // 半径超上限：极大采样环在纸面铺不开，记 tooWide 拒收，不给派生形态，避免外晕算成无边墨团。
        if (e.radius > RADIUS_MAX) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                tooWideCount = stats.tooWideCount + 1,
            )
            lastMark = FormMark.WIDE
            lastHint = "xuanform-radius-too-wide"
            reasonCode = CODE_RADIUS_TOO_WIDE
            stage = FormStage.Failed
            return state
        }
        // 半径为零：采样环未铺开，无环可扩散，落空态 RADIUS_ZERO，派生量一律记 0。
        if (e.radius == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                radiusZeroCount = stats.radiusZeroCount + 1,
            )
            lastMark = FormMark.RADIUS_ZERO
            lastHint = "xuanform-radius-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.RADIUS_ZERO,
                messageKey = "xuanform-radius-zero",
                adviceKey = "xuanform-advice-set-radius",
                resolved = false,
                radius = 0,
                opacity = e.opacity,
                edgeSharpness = 0,
                haloRadius = 0,
                centerConcentration = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        // 不透明度为零：纸上无墨，半径再大也不成形，落空态 OPACITY_ZERO。
        if (e.opacity == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                opacityZeroCount = stats.opacityZeroCount + 1,
            )
            lastMark = FormMark.OPACITY_ZERO
            lastHint = "xuanform-opacity-zero"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.OPACITY_ZERO,
                messageKey = "xuanform-opacity-zero",
                adviceKey = "xuanform-advice-set-opacity",
                resolved = false,
                radius = e.radius,
                opacity = 0,
                edgeSharpness = 0,
                haloRadius = e.radius * HALO_NUM / HALO_DEN,
                centerConcentration = 0,
            )
            configured = true
            stage = FormStage.Empty
            return state
        }
        val haloRadius = e.radius * HALO_NUM / HALO_DEN
        val centerConcentration = e.opacity * CENTER_NUM / CENTER_DEN
        val edgeSharpness = e.opacity * SHARP_REF / (e.radius + SHARP_REF)
        // 极淡：墨量不足以撑出边界，落 Degraded FAINT，派生形态仍给出供壳层降级描边。
        if (e.opacity <= FAINT_BOUND) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                faintCount = stats.faintCount + 1,
            )
            lastMark = FormMark.FAINT
            lastHint = "xuanform-faint"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.FAINT,
                messageKey = "xuanform-faint",
                adviceKey = "xuanform-advice-thicken-ink",
                resolved = false,
                radius = e.radius,
                opacity = e.opacity,
                edgeSharpness = edgeSharpness,
                haloRadius = haloRadius,
                centerConcentration = centerConcentration,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        // 极散：环面铺得过开，边缘锐度被摊薄，落 Degraded WIDE，建议收小采样环。
        if (e.radius >= WIDE_BOUND) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                wideCount = stats.wideCount + 1,
            )
            lastMark = FormMark.WIDE
            lastHint = "xuanform-wide"
            reasonCode = 0
            state = FormResolution(
                reason = FormReason.WIDE,
                messageKey = "xuanform-wide",
                adviceKey = "xuanform-advice-narrow-ring",
                resolved = false,
                radius = e.radius,
                opacity = e.opacity,
                edgeSharpness = edgeSharpness,
                haloRadius = haloRadius,
                centerConcentration = centerConcentration,
            )
            configured = true
            stage = FormStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = FormMark.READY
        lastHint = ""
        reasonCode = 0
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "xuanform-ready",
            adviceKey = "xuanform-advice-none",
            resolved = true,
            radius = e.radius,
            opacity = e.opacity,
            edgeSharpness = edgeSharpness,
            haloRadius = haloRadius,
            centerConcentration = centerConcentration,
        )
        configured = true
        stage = FormStage.Ready
        return state
    }

    private fun onReset(): FormResolution {
        state = FormResolution(
            reason = FormReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            radius = 0,
            opacity = 0,
            edgeSharpness = 0,
            haloRadius = 0,
            centerConcentration = 0,
        )
        configured = false
        stage = FormStage.Empty
        reasonCode = 0
        lastMark = FormMark.READY
        lastHint = ""
        return state
    }

    companion object {
        /** 错误码：半径非法（负）。 */
        const val CODE_INVALID_RADIUS = 1

        /** 错误码：不透明度越界。 */
        const val CODE_INVALID_OPACITY = 2

        /** 错误码：半径超上限。 */
        const val CODE_RADIUS_TOO_WIDE = 3

        /** 不透明度合法上限（百分比闭区间）。 */
        const val OPACITY_MAX = 100

        /** 采样环半径合法上限（格）：超过即在纸面铺不开。 */
        const val RADIUS_MAX = 200

        /** 外晕半径分子：外晕取主环的三分之二。 */
        const val HALO_NUM = 2

        /** 外晕半径分母。 */
        const val HALO_DEN = 3

        /** 中心浓度分子：中心积墨九成。 */
        const val CENTER_NUM = 9

        /** 中心浓度分母。 */
        const val CENTER_DEN = 10

        /** 锐度参考半径：与半径相加做软化分母，半径越大锐度摊得越薄。 */
        const val SHARP_REF = 20

        /** 极淡上界：不透明度 ≤10 墨量撑不出边界。 */
        const val FAINT_BOUND = 10

        /** 极散下界：半径 ≥150 环面铺得过开。 */
        const val WIDE_BOUND = 150
    }
}

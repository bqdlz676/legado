package io.legado.app.core.host.curlbody

/**
 * 螭龙卷身卷身配比状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：身长、卷数 ≥0 合法，负值落 Failed；身长为零落 Empty，卷数为零落 Empty（除零先判）；
 * 每卷周长 = 身长 / 卷数（整数商）；周长为零说明卷数多于身长，落 Degraded；
 * 末段余量 = 身长 - 周长 * 卷数；半卷长 = 周长 / 2；余量 >0 且 < 半卷长判需加卷，落 Degraded；
 * 其余落 Ready。除法前先判卷数为零；周长×卷数受整数商约束不超身长，不另加宽；nowMs 仅入参透传。
 */
class CurlbodyHost {

    /** 当前配比结论（不可变，外部只读）。 */
    var state: BodyResolution = BodyResolution(
        reason = BodyReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        bodyLength = 0,
        coilCount = 0,
        perimeter = 0,
        remainder = 0,
        halfCoil = 0,
        totalWound = 0,
        needExtra = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BodyStage = BodyStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BodyMark = BodyMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CurlbodyStats = CurlbodyStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BodyEvent): BodyResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BodyEvent.Inspect -> onInspect(event)
            BodyEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BodyEvent.Inspect): BodyResolution {
        if (e.bodyLength < 0 || e.coilCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BodyMark.INVALID
            lastHint = "curlbody-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BodyStage.Failed
            return state
        }
        if (e.bodyLength == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = BodyMark.BODY_ZERO
            lastHint = "curlbody-body-zero"
            reasonCode = 0
            state = BodyResolution(
                reason = BodyReason.BODY_ZERO,
                messageKey = "curlbody-body-zero",
                adviceKey = "curlbody-advice-set-body",
                resolved = false,
                bodyLength = 0,
                coilCount = e.coilCount,
                perimeter = 0,
                remainder = 0,
                halfCoil = 0,
                totalWound = 0,
                needExtra = false,
            )
            configured = true
            stage = BodyStage.Empty
            return state
        }
        if (e.coilCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = BodyMark.COIL_ZERO
            lastHint = "curlbody-coil-zero"
            reasonCode = 0
            state = BodyResolution(
                reason = BodyReason.COIL_ZERO,
                messageKey = "curlbody-coil-zero",
                adviceKey = "curlbody-advice-set-coil",
                resolved = false,
                bodyLength = e.bodyLength,
                coilCount = 0,
                perimeter = 0,
                remainder = 0,
                halfCoil = 0,
                totalWound = 0,
                needExtra = false,
            )
            configured = true
            stage = BodyStage.Empty
            return state
        }
        val perimeter = e.bodyLength / e.coilCount
        if (perimeter == 0) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = BodyMark.TOO_MANY_COILS
            lastHint = "curlbody-too-many-coils"
            reasonCode = 0
            state = BodyResolution(
                reason = BodyReason.TOO_MANY_COILS,
                messageKey = "curlbody-too-many-coils",
                adviceKey = "curlbody-advice-cut-coil",
                resolved = false,
                bodyLength = e.bodyLength,
                coilCount = e.coilCount,
                perimeter = 0,
                remainder = e.bodyLength,
                halfCoil = 0,
                totalWound = 0,
                needExtra = false,
            )
            configured = true
            stage = BodyStage.Degraded
            return state
        }
        val remainder = e.bodyLength - perimeter * e.coilCount
        val halfCoil = perimeter / 2
        val totalWound = perimeter * e.coilCount
        val needExtra = remainder > 0 && remainder < halfCoil
        if (needExtra) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                extraCount = stats.extraCount + 1,
            )
            lastMark = BodyMark.NEED_EXTRA
            lastHint = "curlbody-need-extra"
            reasonCode = 0
            state = BodyResolution(
                reason = BodyReason.NEED_EXTRA,
                messageKey = "curlbody-need-extra",
                adviceKey = "curlbody-advice-add-coil",
                resolved = false,
                bodyLength = e.bodyLength,
                coilCount = e.coilCount,
                perimeter = perimeter,
                remainder = remainder,
                halfCoil = halfCoil,
                totalWound = totalWound,
                needExtra = true,
            )
            configured = true
            stage = BodyStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BodyMark.READY
        lastHint = ""
        reasonCode = 0
        state = BodyResolution(
            reason = BodyReason.READY,
            messageKey = "curlbody-ready",
            adviceKey = "curlbody-advice-none",
            resolved = true,
            bodyLength = e.bodyLength,
            coilCount = e.coilCount,
            perimeter = perimeter,
            remainder = remainder,
            halfCoil = halfCoil,
            totalWound = totalWound,
            needExtra = false,
        )
        configured = true
        stage = BodyStage.Ready
        return state
    }

    private fun onReset(): BodyResolution {
        state = BodyResolution(
            reason = BodyReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            bodyLength = 0,
            coilCount = 0,
            perimeter = 0,
            remainder = 0,
            halfCoil = 0,
            totalWound = 0,
            needExtra = false,
        )
        configured = false
        stage = BodyStage.Empty
        reasonCode = 0
        lastMark = BodyMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}

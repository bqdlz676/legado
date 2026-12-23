package io.legado.app.core.host.chrysostep

/**
 * 菊瓣分层排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：圈数、圈径 ≥0 合法，负值落 Failed；圈数为零落 RING_ZERO，圈径为零落 DIAMETER_ZERO；
 * 内圈起排 BASE_PETALS 瓣，每外一圈加 RING_STEP 瓣；总瓣数为各圈之和；
 * 圈数 > RING_MAX 判需限圈，落 Degraded；其余落 Ready。nowMs 仅入参透传，不取系统时钟。
 */
class ChrysostepHost {

    /** 当前排布结论（不可变，外部只读）。 */
    var state: RingResolution = RingResolution(
        reason = RingReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        ringCount = 0,
        ringDiameter = 0,
        perRingPetals = emptyList(),
        totalPetals = 0,
        capRings = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RingStage = RingStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RingMark = RingMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChrysostepStats = ChrysostepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: RingEvent): RingResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RingEvent.Inspect -> onInspect(event)
            RingEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: RingEvent.Inspect): RingResolution {
        if (e.ringCount < 0 || e.ringDiameter < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = RingMark.INVALID
            lastHint = "chrysostep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = RingStage.Failed
            return state
        }
        if (e.ringCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = RingMark.RING_ZERO
            lastHint = "chrysostep-ring-zero"
            reasonCode = 0
            state = RingResolution(
                reason = RingReason.RING_ZERO,
                messageKey = "chrysostep-ring-zero",
                adviceKey = "chrysostep-advice-set-ring",
                resolved = false,
                ringCount = 0,
                ringDiameter = e.ringDiameter,
                perRingPetals = emptyList(),
                totalPetals = 0,
                capRings = false,
            )
            configured = true
            stage = RingStage.Empty
            return state
        }
        if (e.ringDiameter == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = RingMark.DIAMETER_ZERO
            lastHint = "chrysostep-diameter-zero"
            reasonCode = 0
            state = RingResolution(
                reason = RingReason.DIAMETER_ZERO,
                messageKey = "chrysostep-diameter-zero",
                adviceKey = "chrysostep-advice-set-diameter",
                resolved = false,
                ringCount = e.ringCount,
                ringDiameter = 0,
                perRingPetals = emptyList(),
                totalPetals = 0,
                capRings = false,
            )
            configured = true
            stage = RingStage.Empty
            return state
        }
        val perRing = buildRing(e.ringCount)
        var total = 0
        for (p in perRing) {
            total += p
        }
        val capRings = e.ringCount > RING_MAX
        if (capRings) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                capCount = stats.capCount + 1,
            )
            lastMark = RingMark.RING_TOO_MANY
            lastHint = "chrysostep-ring-too-many"
            reasonCode = 0
            state = RingResolution(
                reason = RingReason.RING_TOO_MANY,
                messageKey = "chrysostep-ring-too-many",
                adviceKey = "chrysostep-advice-cap-ring",
                resolved = false,
                ringCount = e.ringCount,
                ringDiameter = e.ringDiameter,
                perRingPetals = perRing,
                totalPetals = total,
                capRings = true,
            )
            configured = true
            stage = RingStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = RingMark.READY
        lastHint = ""
        reasonCode = 0
        state = RingResolution(
            reason = RingReason.READY,
            messageKey = "chrysostep-ready",
            adviceKey = "chrysostep-advice-none",
            resolved = true,
            ringCount = e.ringCount,
            ringDiameter = e.ringDiameter,
            perRingPetals = perRing,
            totalPetals = total,
            capRings = false,
        )
        configured = true
        stage = RingStage.Ready
        return state
    }

    private fun buildRing(ringCount: Int): List<Int> {
        val list = mutableListOf<Int>()
        var i = 1
        while (i <= ringCount) {
            list.add(BASE_PETALS + RING_STEP * (i - 1))
            i += 1
        }
        return list
    }

    private fun onReset(): RingResolution {
        state = RingResolution(
            reason = RingReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            ringCount = 0,
            ringDiameter = 0,
            perRingPetals = emptyList(),
            totalPetals = 0,
            capRings = false,
        )
        configured = false
        stage = RingStage.Empty
        reasonCode = 0
        lastMark = RingMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val RING_MAX = 4
        const val BASE_PETALS = 8
        const val RING_STEP = 2
    }
}

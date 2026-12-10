package io.legado.app.core.host.cassiablank

/**
 * 木犀纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：粒数、花径、簇数 ≥0 才合法；粒数为负或簇数为负落 Failed（INVALID）；
 * 花径为负落 Failed（DIAMETER_ILLEGAL）；粒数为零落 Empty（COUNT_ZERO）；
 * 簇数为零落 Empty（CLUSTER_ZERO）；归因优先级：非法负值 → 花径非法 → 粒数为零 → 簇数为零 → Ready；
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class CassiablankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        seedCount = 0,
        flowerDiameter = 0,
        clusterCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CassiablankStats = CassiablankStats.Empty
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
        if (e.seedCount < 0 || e.clusterCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "cassiablank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.INVALID,
                messageKey = "cassiablank-invalid-input",
                adviceKey = "cassiablank-advice-check-seed",
                resolved = false,
                seedCount = e.seedCount,
                flowerDiameter = e.flowerDiameter,
                clusterCount = e.clusterCount,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.flowerDiameter < 0) {
            stats = stats.copy(
                invalidCount = stats.invalidCount + 1,
                diameterIllegalCount = stats.diameterIllegalCount + 1,
            )
            lastMark = BlankMark.DIAMETER_ILLEGAL
            lastHint = "cassiablank-diameter-illegal"
            reasonCode = CODE_INVALID_INPUT
            state = BlankResolution(
                reason = BlankReason.DIAMETER_ILLEGAL,
                messageKey = "cassiablank-diameter-illegal",
                adviceKey = "cassiablank-advice-check-diameter",
                resolved = false,
                seedCount = e.seedCount,
                flowerDiameter = e.flowerDiameter,
                clusterCount = e.clusterCount,
            )
            stage = BlankStage.Failed
            return state
        }
        if (e.seedCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                countZeroCount = stats.countZeroCount + 1,
            )
            lastMark = BlankMark.COUNT_ZERO
            lastHint = "cassiablank-count-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.COUNT_ZERO,
                messageKey = "cassiablank-count-zero",
                adviceKey = "cassiablank-advice-set-count",
                resolved = false,
                seedCount = 0,
                flowerDiameter = e.flowerDiameter,
                clusterCount = e.clusterCount,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                clusterZeroCount = stats.clusterZeroCount + 1,
            )
            lastMark = BlankMark.CLUSTER_ZERO
            lastHint = "cassiablank-cluster-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.CLUSTER_ZERO,
                messageKey = "cassiablank-cluster-zero",
                adviceKey = "cassiablank-advice-set-clusters",
                resolved = false,
                seedCount = e.seedCount,
                flowerDiameter = e.flowerDiameter,
                clusterCount = 0,
            )
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "cassiablank-ready",
            adviceKey = "cassiablank-advice-none",
            resolved = true,
            seedCount = e.seedCount,
            flowerDiameter = e.flowerDiameter,
            clusterCount = e.clusterCount,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            seedCount = 0,
            flowerDiameter = 0,
            clusterCount = 0,
        )
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}

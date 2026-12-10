package io.legado.app.core.host.osmanthblank

/**
 * 桂花纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簇数、粒径、枝数 ≥0 合法，负值落 Failed；归因优先级为簇数为零 → 粒径为零 → 枝数为零；
 * 命中任一空态落 Empty 并回传对应文案键、建议键与空态序号；三参齐备落 Ready。
 * 本包不做除法，不涉除零；nowMs 仅入参透传，不取系统时钟。
 */
class OsmanthblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        grainSize = 0,
        branchCount = 0,
        stateIndex = 0,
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
    var stats: OsmanthblankStats = OsmanthblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.clusterCount < 0 || e.grainSize < 0 || e.branchCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "osmanthblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.clusterCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                clusterZeroCount = stats.clusterZeroCount + 1,
            )
            lastMark = BlankMark.CLUSTER_ZERO
            lastHint = "osmanthblank-cluster-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.CLUSTER_ZERO,
                messageKey = "osmanthblank-cluster-zero",
                adviceKey = "osmanthblank-advice-add-cluster",
                resolved = false,
                clusterCount = 0,
                grainSize = e.grainSize,
                branchCount = e.branchCount,
                stateIndex = INDEX_CLUSTER_ZERO,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.grainSize == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                grainInvalidCount = stats.grainInvalidCount + 1,
            )
            lastMark = BlankMark.GRAIN_INVALID
            lastHint = "osmanthblank-grain-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.GRAIN_INVALID,
                messageKey = "osmanthblank-grain-invalid",
                adviceKey = "osmanthblank-advice-set-grain",
                resolved = false,
                clusterCount = e.clusterCount,
                grainSize = 0,
                branchCount = e.branchCount,
                stateIndex = INDEX_GRAIN_INVALID,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.branchCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                branchZeroCount = stats.branchZeroCount + 1,
            )
            lastMark = BlankMark.BRANCH_ZERO
            lastHint = "osmanthblank-branch-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.BRANCH_ZERO,
                messageKey = "osmanthblank-branch-zero",
                adviceKey = "osmanthblank-advice-add-branch",
                resolved = false,
                clusterCount = e.clusterCount,
                grainSize = e.grainSize,
                branchCount = 0,
                stateIndex = INDEX_BRANCH_ZERO,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "osmanthblank-ready",
            adviceKey = "osmanthblank-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            grainSize = e.grainSize,
            branchCount = e.branchCount,
            stateIndex = INDEX_READY,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        stats = stats.copy(readyCount = stats.readyCount + 1)
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            clusterCount = 0,
            grainSize = 0,
            branchCount = 0,
            stateIndex = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val INDEX_READY = 0
        const val INDEX_CLUSTER_ZERO = 1
        const val INDEX_GRAIN_INVALID = 2
        const val INDEX_BRANCH_ZERO = 3
    }
}

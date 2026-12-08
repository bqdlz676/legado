package io.legado.app.core.host.wisterblank

/**
 * 紫藤纹空态归因状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：串数、串长、朵数 ≥0 合法，负值落 Failed；归因优先级为串数为零 → 串长非法 → 朵数为零；
 * 命中任一空态落 Empty 并给出对应文案键与建议键；全部合法落 Ready；本包不做除法，不涉除零。
 * nowMs 仅入参透传；包间互不 import。
 */
class WisterblankHost {

    /** 当前归因结果（不可变，外部只读）。 */
    var state: BlankResolution = BlankResolution(
        reason = BlankReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        clusterCount = 0,
        clusterLength = 0,
        flowerCount = 0,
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
    var stats: WisterblankStats = WisterblankStats.Empty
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
        if (e.clusterCount < 0 || e.clusterLength < 0 || e.flowerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "wisterblank-invalid-input"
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
            lastHint = "wisterblank-cluster-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.CLUSTER_ZERO,
                messageKey = "wisterblank-cluster-zero",
                adviceKey = "wisterblank-advice-set-clusters",
                resolved = false,
                clusterCount = 0,
                clusterLength = e.clusterLength,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.clusterLength == 0 || e.clusterLength > MAX_LENGTH) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                lengthInvalidCount = stats.lengthInvalidCount + 1,
            )
            lastMark = BlankMark.LENGTH_INVALID
            lastHint = "wisterblank-length-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.LENGTH_INVALID,
                messageKey = "wisterblank-length-invalid",
                adviceKey = "wisterblank-advice-set-length",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterLength = e.clusterLength,
                flowerCount = e.flowerCount,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(
                emptyCount = stats.emptyCount + 1,
                flowerZeroCount = stats.flowerZeroCount + 1,
            )
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "wisterblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO,
                messageKey = "wisterblank-flower-zero",
                adviceKey = "wisterblank-advice-set-flowers",
                resolved = false,
                clusterCount = e.clusterCount,
                clusterLength = e.clusterLength,
                flowerCount = 0,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        state = BlankResolution(
            reason = BlankReason.READY,
            messageKey = "wisterblank-ready",
            adviceKey = "wisterblank-advice-none",
            resolved = true,
            clusterCount = e.clusterCount,
            clusterLength = e.clusterLength,
            flowerCount = e.flowerCount,
        )
        configured = true
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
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
            clusterLength = 0,
            flowerCount = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return state
    }

    companion object {
        /** 串长合法上限：超此值判非法空态。 */
        const val MAX_LENGTH = 1000

        const val CODE_INVALID_INPUT = 1
    }
}

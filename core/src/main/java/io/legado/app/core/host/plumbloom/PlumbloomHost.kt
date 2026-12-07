package io.legado.app.core.host.plumbloom

/**
 * 梅纹压印·花距排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花朵数、枝长 ≥0 合法，负值落 Failed；花数为零落 Empty；
 * 间距 = 枝长 / 花朵数，末花余长 = 枝长 % 花朵数；间距 <6 判拥挤需减花；
 * 建议花数上限 = 枝长 / 6（整数商）。除法前先判花朵数为零；nowMs 仅入参透传。
 */
class PlumbloomHost {

    /** 当前花距结论（不可变，外部只读）。 */
    var state: BloomResolution = BloomResolution(
        reason = BloomReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        flowerCount = 0,
        branchLength = 0,
        spacing = 0,
        remainder = 0,
        needReduce = false,
        advisedCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BloomStage = BloomStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BloomMark = BloomMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PlumbloomStats = PlumbloomStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BloomEvent): BloomResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BloomEvent.Inspect -> onInspect(event)
            BloomEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BloomEvent.Inspect): BloomResolution {
        if (e.flowerCount < 0 || e.branchLength < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BloomMark.INVALID
            lastHint = "plumbloom-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BloomStage.Failed
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = BloomMark.NO_FLOWER
            lastHint = "plumbloom-no-flower"
            reasonCode = 0
            state = BloomResolution(
                reason = BloomReason.NO_FLOWER,
                messageKey = "plumbloom-no-flower",
                adviceKey = "plumbloom-advice-add-flower",
                resolved = false,
                flowerCount = 0,
                branchLength = e.branchLength,
                spacing = 0,
                remainder = 0,
                needReduce = false,
                advisedCount = e.branchLength / SPACING_MIN,
            )
            configured = true
            stage = BloomStage.Empty
            return state
        }
        val spacing = e.branchLength / e.flowerCount
        val remainder = e.branchLength % e.flowerCount
        val needReduce = spacing < SPACING_MIN
        val advisedCount = e.branchLength / SPACING_MIN
        if (needReduce) {
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                reduceCount = stats.reduceCount + 1,
            )
            lastMark = BloomMark.TOO_DENSE
            lastHint = "plumbloom-too-dense"
            reasonCode = 0
            state = BloomResolution(
                reason = BloomReason.TOO_DENSE,
                messageKey = "plumbloom-too-dense",
                adviceKey = "plumbloom-advice-reduce-flower",
                resolved = false,
                flowerCount = e.flowerCount,
                branchLength = e.branchLength,
                spacing = spacing,
                remainder = remainder,
                needReduce = true,
                advisedCount = advisedCount,
            )
            configured = true
            stage = BloomStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BloomMark.READY
        lastHint = ""
        reasonCode = 0
        state = BloomResolution(
            reason = BloomReason.READY,
            messageKey = "plumbloom-ready",
            adviceKey = "plumbloom-advice-none",
            resolved = true,
            flowerCount = e.flowerCount,
            branchLength = e.branchLength,
            spacing = spacing,
            remainder = remainder,
            needReduce = false,
            advisedCount = advisedCount,
        )
        configured = true
        stage = BloomStage.Ready
        return state
    }

    private fun onReset(): BloomResolution {
        state = BloomResolution(
            reason = BloomReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            flowerCount = 0,
            branchLength = 0,
            spacing = 0,
            remainder = 0,
            needReduce = false,
            advisedCount = 0,
        )
        configured = false
        stage = BloomStage.Empty
        reasonCode = 0
        lastMark = BloomMark.READY
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val SPACING_MIN = 6
    }
}

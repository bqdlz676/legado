package io.legado.app.core.host.woodgrain

/**
 * 年轮纹理迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、本宽、年轮合法性，非法落 Failed，不抛异常；
 * - 每轮宽 = 本宽 整除 年轮数（年轮已先判正，除零安全）；余数 = 本宽 − 每轮宽 × 年轮数；
 * - 过密判定：每轮宽 < 疏密下限 4；建议本宽 = 年轮数 × 基准轮距 6。
 */
class WoodgrainHost {

    /** 疏密下限：每轮宽低于该值即判过密，适用年轮数为正。 */
    private val minPitch: Int = 4

    /** 基准轮距：建议本宽按此轮距反推，取整格线单位。 */
    private val baselinePitch: Int = 6

    /** 初始占位面孔：未取料。 */
    var state: WoodgrainFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WoodgrainStage = WoodgrainStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WoodgrainMark = WoodgrainMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WoodgrainStats = WoodgrainStats.Empty
        private set

    /** 是否完成过至少一次有效取料（零年轮空态不计）。 */
    private var sawnOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WoodgrainEvent): WoodgrainFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WoodgrainEvent.Grain -> onGrain(event.rings, event.boardWidth, event.nowMs)
            WoodgrainEvent.Reset -> onReset()
        }
    }

    /** 一次纹理疏密判定，装配对应面孔。 */
    fun grain(rings: Int, boardWidth: Int, nowMs: Long): WoodgrainFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "grain time is negative")
        }
        if (boardWidth <= 0) {
            return markInvalid("non-positive-board", "board width must be positive")
        }
        if (rings < 0) {
            return markInvalid("negative-rings", "rings must not be negative")
        }

        if (rings == 0) {
            state = WoodgrainFace(
                rings = 0,
                boardWidth = boardWidth,
                perRing = 0,
                remainder = 0,
                dense = false,
                suggestedWidth = 0,
                copyKey = "woodgrain.rings_zero",
                prompt = "年轮为零，尚未取料",
            )
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = WoodgrainMark.EMPTY
            lastHint = "rings-zero"
            stage = WoodgrainStage.Empty
            reason = ""
            return state
        }
        sawnOnce = true

        val perRing = boardWidth / rings
        val remainder = boardWidth - perRing * rings
        val dense = perRing < minPitch
        val suggested = rings * baselinePitch

        val face = WoodgrainFace(
            rings = rings,
            boardWidth = boardWidth,
            perRing = perRing,
            remainder = remainder,
            dense = dense,
            suggestedWidth = suggested,
            copyKey = if (dense) "woodgrain.dense" else "woodgrain.even",
            prompt = "年轮 $rings，每轮宽 $perRing",
        )
        state = face

        when {
            dense -> {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WoodgrainMark.DEGRADED
                lastHint = "dense"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WoodgrainMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onGrain(rings: Int, boardWidth: Int, nowMs: Long): WoodgrainFace =
        grain(rings, boardWidth, nowMs)

    private fun markInvalid(hint: String, cause: String): WoodgrainFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WoodgrainMark.INVALID
        lastHint = hint
        stage = WoodgrainStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WoodgrainFace {
        state = emptyFace()
        sawnOnce = false
        stage = WoodgrainStage.Empty
        reason = ""
        lastMark = WoodgrainMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WoodgrainStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WoodgrainStage.Degraded
            !sawnOnce -> WoodgrainStage.Empty
            else -> WoodgrainStage.Ready
        }
    }

    private fun emptyFace(): WoodgrainFace = WoodgrainFace(
        rings = 0,
        boardWidth = 0,
        perRing = 0,
        remainder = 0,
        dense = false,
        suggestedWidth = 0,
        copyKey = "",
        prompt = "",
    )
}

package io.legado.app.core.host.woodblank

/**
 * 空态兜底迁移器（纯 JVM，可单测；全程整数，无浮点比较）。
 *
 * 判定口径：
 * - 先判时刻与三项入参符号，负值落 Failed，不抛异常；
 * - 空态优先级：牌宽为零 → 字高非法 → 年轮为零；先命中先落键，避免多空态叠盖；
 * - 三项合法后，牌宽不足一字之高记偏窄降级；否则装配可评估面孔。
 */
class WoodblankHost {

    /** 初始占位面孔：未巡检。 */
    var state: WoodblankFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WoodblankStage = WoodblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WoodblankMark = WoodblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WoodblankStats = WoodblankStats.Empty
        private set

    /** 是否完成过至少一次有效巡检（空态与非法不计）。 */
    private var assessedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WoodblankEvent): WoodblankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WoodblankEvent.Assess -> onAssess(event.width, event.charHeight, event.rings, event.nowMs)
            WoodblankEvent.Reset -> onReset()
        }
    }

    /** 一次空态巡检，装配对应兜底面孔。 */
    fun assess(width: Int, charHeight: Int, rings: Int, nowMs: Long): WoodblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "assess time is negative")
        }
        if (width < 0) {
            return markInvalid("negative-width", "width must not be negative")
        }
        if (charHeight < 0) {
            return markInvalid("negative-height", "char height must not be negative")
        }
        if (rings < 0) {
            return markInvalid("negative-rings", "rings must not be negative")
        }

        when {
            width == 0 -> return emptyState(
                width = width,
                charHeight = charHeight,
                rings = rings,
                copyKey = "woodblank.width_zero",
                suggestion = "加宽牌身至可容一字",
                hint = "width-zero",
            )
            charHeight <= 0 -> return emptyState(
                width = width,
                charHeight = charHeight,
                rings = rings,
                copyKey = "woodblank.height_illegal",
                suggestion = "校正字高为正整数",
                hint = "height-illegal",
            )
            rings == 0 -> return emptyState(
                width = width,
                charHeight = charHeight,
                rings = rings,
                copyKey = "woodblank.rings_zero",
                suggestion = "补一年轮基线再估纹理",
                hint = "rings-zero",
            )
        }
        assessedOnce = true

        val narrow = width < charHeight
        val face = WoodblankFace(
            width = width,
            charHeight = charHeight,
            rings = rings,
            copyKey = if (narrow) "woodblank.narrow" else "woodblank.assessable",
            suggestion = if (narrow) "加宽牌身或缩小字号" else "按牌面基线排版",
            prompt = "宽 $width，字高 $charHeight，年轮 $rings",
        )
        state = face

        when {
            narrow -> {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WoodblankMark.DEGRADED
                lastHint = "narrow"
            }
            else -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WoodblankMark.READY
                lastHint = ""
            }
        }
        refreshStage()
        return state
    }

    private fun onAssess(width: Int, charHeight: Int, rings: Int, nowMs: Long): WoodblankFace =
        assess(width, charHeight, rings, nowMs)

    private fun emptyState(
        width: Int,
        charHeight: Int,
        rings: Int,
        copyKey: String,
        suggestion: String,
        hint: String,
    ): WoodblankFace {
        state = WoodblankFace(
            width = width,
            charHeight = charHeight,
            rings = rings,
            copyKey = copyKey,
            suggestion = suggestion,
            prompt = "命中空态兜底",
        )
        stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
        lastMark = WoodblankMark.EMPTY
        lastHint = hint
        stage = WoodblankStage.Empty
        reason = ""
        return state
    }

    private fun markInvalid(hint: String, cause: String): WoodblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WoodblankMark.INVALID
        lastHint = hint
        stage = WoodblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WoodblankFace {
        state = emptyFace()
        assessedOnce = false
        stage = WoodblankStage.Empty
        reason = ""
        lastMark = WoodblankMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WoodblankStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WoodblankStage.Degraded
            !assessedOnce -> WoodblankStage.Empty
            else -> WoodblankStage.Ready
        }
    }

    private fun emptyFace(): WoodblankFace = WoodblankFace(
        width = 0,
        charHeight = 0,
        rings = 0,
        copyKey = "",
        suggestion = "",
        prompt = "",
    )
}

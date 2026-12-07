package io.legado.app.core.host.woodtag

/**
 * 牌面容量迁移器（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、牌宽、字高合法性，非法落 Failed，不抛异常；
 * - 字格见方：单字宽 = 字高；容量 = 牌宽 整除 字高（字高已先判正，除零安全）；
 * - 剩余宽 = 牌宽 − 容量 × 字高；一行可容两字及以上才需横排；
 * - 仅容一字记局促；建议本宽按基准四字排满反推。
 */
class WoodtagHost {

    /** 基准排满字数：建议本宽按此值反推，适用字高合法时。 */
    private val baselineChars: Int = 4

    /** 字高上限：超出即视为非法字号，避免极端大字号压垮容量口径。 */
    private val maxCharHeight: Int = 200

    /** 初始占位面孔：未落料。 */
    var state: WoodtagFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WoodtagStage = WoodtagStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WoodtagMark = WoodtagMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WoodtagStats = WoodtagStats.Empty
        private set

    /** 是否完成过至少一次有效落料（零宽空态不计）。 */
    private var placedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WoodtagEvent): WoodtagFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WoodtagEvent.Tag -> onTag(event.tagWidth, event.charHeight, event.nowMs)
            WoodtagEvent.Reset -> onReset()
        }
    }

    /** 一次牌面容量判定，装配对应面孔。 */
    fun tag(tagWidth: Int, charHeight: Int, nowMs: Long): WoodtagFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "tag time is negative")
        }
        if (tagWidth < 0) {
            return markInvalid("negative-width", "tag width must not be negative")
        }
        if (charHeight <= 0 || charHeight > maxCharHeight) {
            return markInvalid("illegal-char-height", "char height must be 1..200")
        }

        if (tagWidth == 0) {
            state = WoodtagFace(
                tagWidth = 0,
                charHeight = charHeight,
                capacity = 0,
                remainingWidth = 0,
                horizontalRequired = false,
                cramped = false,
                suggestedWidth = 0,
                copyKey = "woodtag.width_zero",
                prompt = "牌宽为零，尚未落料",
            )
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = WoodtagMark.EMPTY
            lastHint = "width-zero"
            stage = WoodtagStage.Empty
            reason = ""
            return state
        }
        placedOnce = true

        val capacity = tagWidth / charHeight
        val remaining = tagWidth - capacity * charHeight
        val horizontal = capacity >= 2
        val cramped = capacity == 1
        val suggested = charHeight * baselineChars

        val face = WoodtagFace(
            tagWidth = tagWidth,
            charHeight = charHeight,
            capacity = capacity,
            remainingWidth = remaining,
            horizontalRequired = horizontal,
            cramped = cramped,
            suggestedWidth = suggested,
            copyKey = when {
                capacity >= 2 -> "woodtag.fits_row"
                capacity == 1 -> "woodtag.single_glyph"
                else -> "woodtag.too_narrow"
            },
            prompt = "牌宽 $tagWidth，容 $capacity 字",
        )
        state = face

        when {
            capacity >= 2 -> {
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = WoodtagMark.READY
                lastHint = ""
            }
            else -> {
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = WoodtagMark.DEGRADED
                lastHint = if (cramped) "single-glyph" else "too-narrow"
            }
        }
        refreshStage()
        return state
    }

    private fun onTag(tagWidth: Int, charHeight: Int, nowMs: Long): WoodtagFace =
        tag(tagWidth, charHeight, nowMs)

    private fun markInvalid(hint: String, cause: String): WoodtagFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = WoodtagMark.INVALID
        lastHint = hint
        stage = WoodtagStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): WoodtagFace {
        state = emptyFace()
        placedOnce = false
        stage = WoodtagStage.Empty
        reason = ""
        lastMark = WoodtagMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WoodtagStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> WoodtagStage.Degraded
            !placedOnce -> WoodtagStage.Empty
            else -> WoodtagStage.Ready
        }
    }

    private fun emptyFace(): WoodtagFace = WoodtagFace(
        tagWidth = 0,
        charHeight = 0,
        capacity = 0,
        remainingWidth = 0,
        horizontalRequired = false,
        cramped = false,
        suggestedWidth = 0,
        copyKey = "",
        prompt = "",
    )
}

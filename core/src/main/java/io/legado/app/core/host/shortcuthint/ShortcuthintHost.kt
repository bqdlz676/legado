package io.legado.app.core.host.shortcuthint

/**
 * 快捷键提示文案迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 编码解出修饰位与键码，修饰位按 Ctrl → Alt → Shift → Meta 固定顺序展开；
 * - 段间用分隔符拼接，再接键名；
 * - 文案超出长度上限：按上限截断并补省略号，truncated 置真；
 * - 负编码 / 上限不足 1 / 负时刻 / 空白分隔符：落非法态，不抛异常；
 * - 四态 Ready / Degraded(截断过) / Empty(无渲染样本) / Failed(非法入参)。
 *
 * 为什么这样做：修饰位展开、段间拼接与长度截断收口在本类，壳层只发渲染 / 配置事件，
 * 不就地拼组合键文案，避免各入口对同一编码各排一套顺序；适用条件：不读系统时钟，nowMs 由外部入参透传，不碰平台类型。
 */
class ShortcuthintHost {

    /** 当前提示快照（不可变，外部只读）。 */
    var state: HintState = HintState(
        code = 0,
        modifiers = 0,
        keyCode = 0,
        text = "",
        segments = emptyList(),
        truncated = false,
        maxLen = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: HintStage = HintStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HintMark = HintMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShortcuthintStats = ShortcuthintStats.Empty
        private set

    /** 段间分隔符，默认 "+"。 */
    private var separator: String = "+"

    /** 是否完成过至少一次渲染。 */
    private var renderedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: HintEvent): HintState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is HintEvent.Render -> onRender(event.code, event.maxLen, event.nowMs)
            is HintEvent.Configure -> onConfigure(event.separator)
            HintEvent.Reset -> onReset()
        }
    }

    /** 直接渲染入口；非法入参不覆盖既有快照。 */
    fun render(code: Int, maxLen: Int, nowMs: Long): HintState {
        if (code < 0 || maxLen < 1 || nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = HintMark.INVALID
            lastHint = "invalid-render"
            stage = HintStage.Failed
            reason = "render input out of range"
            return state
        }
        val modifiers = (code ushr 16) and 0xF
        val keyCode = code and 0xFFFF
        val segments: MutableList<String> = mutableListOf()
        appendModifier(segments, 1, "Ctrl", modifiers)
        appendModifier(segments, 2, "Alt", modifiers)
        appendModifier(segments, 4, "Shift", modifiers)
        appendModifier(segments, 8, "Meta", modifiers)
        segments.add(keyLabel(keyCode))
        val joined = segments.joinToString(separator)
        var text = joined
        var truncated = false
        // 省略号占一个槽位：可保留的键名段长为 maxLen - 1，joined 长度严格超过上限即截断补省略号。
        if (joined.length > maxLen) {
            text = joined.substring(0, maxLen - 1) + "…"
            truncated = true
        }
        state = HintState(
            code = code,
            modifiers = modifiers,
            keyCode = keyCode,
            text = text,
            segments = segments.toList(),
            truncated = truncated,
            maxLen = maxLen,
        )
        renderedOnce = true
        stats = stats.copy(renderCount = stats.renderCount + 1)
        if (truncated) {
            stats = stats.copy(truncatedCount = stats.truncatedCount + 1)
            lastMark = HintMark.TRUNCATED
            lastHint = "hint-truncated"
        } else {
            lastMark = HintMark.PLAIN
            lastHint = ""
        }
        refreshStage()
        return state
    }

    private fun onRender(code: Int, maxLen: Int, nowMs: Long): HintState =
        render(code, maxLen, nowMs)

    private fun onConfigure(separator: String): HintState {
        if (separator.trim().isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = HintMark.INVALID
            lastHint = "invalid-separator"
            stage = HintStage.Failed
            reason = "separator is blank"
            return state
        }
        this.separator = separator.trim()
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = HintMark.PLAIN
        lastHint = ""
        return state
    }

    private fun onReset(): HintState {
        state = HintState(
            code = 0,
            modifiers = 0,
            keyCode = 0,
            text = "",
            segments = emptyList(),
            truncated = false,
            maxLen = 0,
        )
        separator = "+"
        renderedOnce = false
        stage = HintStage.Empty
        reason = ""
        lastMark = HintMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按固定顺序追加修饰位标签。 */
    private fun appendModifier(
        segments: MutableList<String>,
        bit: Int,
        label: String,
        modifiers: Int,
    ) {
        if ((modifiers and bit) != 0) {
            segments.add(label)
        }
    }

    /** 可打印 ASCII 键码转大写字符，其余给 KEY#编号 兜底标签。 */
    private fun keyLabel(keyCode: Int): String {
        if (keyCode in 32..127) {
            return Char(keyCode).uppercaseChar().toString()
        }
        return "KEY#$keyCode"
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == HintStage.Failed) return
        stage = when {
            state.truncated -> HintStage.Degraded
            !renderedOnce -> HintStage.Empty
            else -> HintStage.Ready
        }
    }
}

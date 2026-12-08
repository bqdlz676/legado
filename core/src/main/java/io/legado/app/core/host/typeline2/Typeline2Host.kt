package io.legado.app.core.host.typeline2

/** 最近一次事件的处置标记；模块内可见，不对外暴露动作。 */
internal enum class Typeline2Mark {
    PLAIN,
    OK,
    DEGRADED,
    FAIL,
}

/**
 * 字号 × 行距倍率分行器（纯 JVM，可单测，整数运算）。
 *
 * 输入字号（px）、行距倍率（千分比）与视口高（px），收口行高、段间距与每页行数：
 * - 行高 = 字号 × 倍率 / 1000，整除截断；
 * - 段间距 = 行高 / 3，行高为正才做除法；
 * - 每页行数 = 视口高 / 行高，行高为正才做除法。
 *
 * 判据对应：
 * - 判据①：倍率 800…2000 为合法区间，越界判非法；
 * - 判据②：行高随字号与倍率联动，整除截断；
 * - 判据③：段间距取行高三分之一，整除前先判零；
 * - 判据④：每页行数由视口高与行高整除得出，装不下一行判失败；
 * - 判据⑤：倍率贴边或整页一行记降级，不混入失败；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class Typeline2Host {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。为什么：对外只暴露当前态供界面按态渲染，不开放外部直接跳转状态。 */
    var hostState: Typeline2HostState = Typeline2HostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。为什么：快照不可变，防止上层改写历史结论与最新结果。 */
    var state: Typeline2State = emptyState()
        private set

    /** 只读累计统计，不参与判定。为什么：统计与分行收口分离，避免计数变化反作用于状态判定。 */
    var stats: Typeline2Stats = Typeline2Stats.Empty
        private set

    /** 最近一次事件处置标记。 */
    private var lastMark: Typeline2Mark = Typeline2Mark.PLAIN
        private set

    private val history: MutableList<Typeline2Result> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。为什么：先打点再收口，保证事件计数不漏，判定口径单一收口在 Host。 */
    fun dispatch(event: Typeline2Event): Typeline2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Typeline2Event.Evaluate -> onEvaluate(
                fontPx = event.fontPx,
                ratioPerMille = event.ratioPerMille,
                viewportHeightPx = event.viewportHeightPx,
                nowMs = event.nowMs,
            )
            Typeline2Event.Reset -> onReset()
        }
    }

    private fun onEvaluate(fontPx: Int, ratioPerMille: Int, viewportHeightPx: Int, nowMs: Long): Typeline2State {
        val inputInvalid = fontPx <= 0 || ratioPerMille < RATIO_MIN || ratioPerMille > RATIO_MAX || viewportHeightPx <= 0
        if (inputInvalid) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            history.add(invalidResult(fontPx, ratioPerMille, viewportHeightPx, nowMs))
            lastMark = Typeline2Mark.FAIL
            refreshHostState()
            return snapshot()
        }
        // 字号 × 倍率先在 Long 上相乘再除千分比，避免 Int 乘积回绕后行高失真绕过上下行闸。
        val lineHeightPx = (fontPx.toLong() * ratioPerMille / RATIO_FULL).toInt()
        if (lineHeightPx <= 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            history.add(invalidResult(fontPx, ratioPerMille, viewportHeightPx, nowMs))
            lastMark = Typeline2Mark.FAIL
            refreshHostState()
            return snapshot()
        }
        val paragraphGapPx = lineHeightPx / GAP_DIVISOR
        val linesPerPage = viewportHeightPx / lineHeightPx
        if (linesPerPage == 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            history.add(invalidResult(fontPx, ratioPerMille, viewportHeightPx, nowMs))
            lastMark = Typeline2Mark.FAIL
            refreshHostState()
            return snapshot()
        }
        val result = Typeline2Result(
            fontPx = fontPx,
            ratioPerMille = ratioPerMille,
            viewportHeightPx = viewportHeightPx,
            lineHeightPx = lineHeightPx,
            paragraphGapPx = paragraphGapPx,
            linesPerPage = linesPerPage,
            atMs = nowMs,
        )
        history.add(result)
        val edge = ratioPerMille in RATIO_MIN..RATIO_TIGHT_MAX ||
            ratioPerMille in RATIO_LOOSE_MIN..RATIO_MAX ||
            linesPerPage == 1
        stats = if (edge) {
            stats.copy(degradedCount = stats.degradedCount + 1)
        } else {
            stats.copy(readyCount = stats.readyCount + 1)
        }
        lastMark = if (edge) Typeline2Mark.DEGRADED else Typeline2Mark.OK
        refreshHostState()
        return snapshot()
    }

    private fun invalidResult(fontPx: Int, ratioPerMille: Int, viewportHeightPx: Int, nowMs: Long): Typeline2Result =
        Typeline2Result(
            fontPx = fontPx,
            ratioPerMille = ratioPerMille,
            viewportHeightPx = viewportHeightPx,
            lineHeightPx = 0,
            paragraphGapPx = 0,
            linesPerPage = 0,
            atMs = nowMs,
        )

    private fun onReset(): Typeline2State {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = Typeline2Mark.PLAIN
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：非法入参或装不下一行为 Failed；贴边倍率或单行页为 Degraded；正常为 Ready；无记录为 Empty。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = Typeline2HostState.Empty
            return
        }
        val latest = history.last()
        val inputInvalid = latest.fontPx <= 0 ||
            latest.ratioPerMille < RATIO_MIN ||
            latest.ratioPerMille > RATIO_MAX ||
            latest.viewportHeightPx <= 0
        hostState = when {
            inputInvalid || latest.lineHeightPx == 0 || latest.linesPerPage == 0 -> Typeline2HostState.Failed
            latest.ratioPerMille in RATIO_MIN..RATIO_TIGHT_MAX ||
                latest.ratioPerMille in RATIO_LOOSE_MIN..RATIO_MAX ||
                latest.linesPerPage == 1 -> Typeline2HostState.Degraded
            else -> Typeline2HostState.Ready
        }
    }

    private fun snapshot(): Typeline2State = Typeline2State(
        latest = history.lastOrNull() ?: placeholderResult(),
        history = history.toList(),
    )

    private fun placeholderResult(): Typeline2Result = Typeline2Result(
        fontPx = 0,
        ratioPerMille = 0,
        viewportHeightPx = 0,
        lineHeightPx = 0,
        paragraphGapPx = 0,
        linesPerPage = 0,
        atMs = 0L,
    )

    private fun emptyState(): Typeline2State = Typeline2State(
        latest = placeholderResult(),
        history = emptyList(),
    )

    private companion object {
        const val RATIO_MIN = 800
        const val RATIO_MAX = 2000
        const val RATIO_FULL = 1000
        const val GAP_DIVISOR = 3
        const val RATIO_TIGHT_MAX = 900
        const val RATIO_LOOSE_MIN = 1801
    }
}

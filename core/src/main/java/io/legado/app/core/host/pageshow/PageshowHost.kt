package io.legado.app.core.host.pageshow

/** 显示总开关状态机（纯 JVM，可单测）：三模式基线矩阵叠加手动覆盖，输出各元素可见性。 */
class PageshowHost {

    var state: ShowState = ShowState(false, emptyList(), "")
        private set
    var stage: ShowStage = ShowStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: ShowMark = ShowMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: ShowStats = ShowStats.Empty
        private set

    private var baselineMode: ShowMode = ShowMode.NORMAL
    private var hasBaseline: Boolean = false
    private val overrides = mutableMapOf<ShowElement, Boolean>()

    /** 事件入口：先累计事件总数再分发；手动覆盖在下次复位前持续生效，无基线时开关只记账不落矩阵。 */
    fun dispatch(event: ShowEvent): ShowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShowEvent.Resolve -> onResolve(event.mode)
            is ShowEvent.Toggle -> onToggle(event.element, event.visible)
            is ShowEvent.Fail -> onFail(event.reason)
            ShowEvent.Reset -> onReset()
        }
    }

    private fun onResolve(mode: ShowMode): ShowState {
        baselineMode = mode
        hasBaseline = true
        rebuild()
        stats = stats.copy(resolvedCount = stats.resolvedCount + 1)
        return state
    }

    private fun onToggle(element: ShowElement, visible: Boolean): ShowState {
        stats = stats.copy(toggledCount = stats.toggledCount + 1)
        overrides[element] = visible
        if (!hasBaseline) {
            lastMark = ShowMark.EMPTY
            lastHint = "show-no-baseline"
            stage = ShowStage.Empty
            return state
        }
        rebuild()
        return state
    }

    private fun rebuild() {
        if (!hasBaseline) {
            state = ShowState(false, emptyList(), "")
            return
        }
        val mode = baselineMode
        val entries = ShowElement.values().map { element ->
            val base = baseline(mode)[element] ?: false
            val vis = overrides[element] ?: base
            ShowEntry(element, vis, base, overrides.containsKey(element) && overrides[element] != base)
        }
        state = ShowState(true, entries, mode.name)
        val anyOver = entries.any { it.overridden }
        val hidden = entries.count { !it.visible }
        stats = stats.copy(overriddenCount = entries.count { it.overridden }, hiddenCount = hidden)
        if (anyOver) {
            lastMark = ShowMark.OVERRIDDEN
            lastHint = "show-overridden"
            stage = ShowStage.Degraded
        } else {
            lastMark = ShowMark.PLAIN
            lastHint = ""
            stage = ShowStage.Ready
        }
        reason = ""
    }

    private fun onFail(reason: String): ShowState {
        stage = ShowStage.Failed
        this.reason = reason
        lastMark = ShowMark.FAILED
        lastHint = "show-failed"
        return state
    }

    private fun onReset(): ShowState {
        hasBaseline = false
        overrides.clear()
        state = ShowState(false, emptyList(), "")
        reason = ""
        lastMark = ShowMark.PLAIN
        lastHint = ""
        stage = ShowStage.Empty
        return state
    }

    private fun baseline(mode: ShowMode): Map<ShowElement, Boolean> = when (mode) {
        ShowMode.NORMAL -> mapOf(
            ShowElement.HEADER to true,
            ShowElement.FOOTER to true,
            ShowElement.CHAPTER to true,
            ShowElement.TOOLBAR to true,
        )
        ShowMode.IMMERSIVE -> mapOf(
            ShowElement.HEADER to false,
            ShowElement.FOOTER to false,
            ShowElement.CHAPTER to true,
            ShowElement.TOOLBAR to false,
        )
        ShowMode.FULLSCREEN -> mapOf(
            ShowElement.HEADER to false,
            ShowElement.FOOTER to false,
            ShowElement.CHAPTER to false,
            ShowElement.TOOLBAR to false,
        )
    }
}

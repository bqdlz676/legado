package io.legado.app.core.host.pagetheme

/** 主题令牌行：背景/正文/强调三组色值令牌键与默认过渡时长。 */
private data class ThemeRow(
    val kind: String,
    val backgroundToken: String,
    val textToken: String,
    val accentToken: String,
    val defaultMs: Int,
)

/** 主题三态状态机（纯 JVM，可单测）：纸/夜/护眼查表出令牌键，过渡时长钳位到 [80,800] 毫秒。 */
class PagethemeHost {

    var state: ThemeState = ThemeState(false, "", "", "", "", 0, "")
        private set
    var stage: ThemeStage = ThemeStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: ThemeMark = ThemeMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: ThemeStats = ThemeStats.Empty
        private set

    private val rows: Map<String, ThemeRow> = buildRows()

    /** 事件入口：先累计事件总数再分发；未知主题回落 Failed 不改动已有令牌，过渡时长越界只钳位不改查表口径。 */
    fun dispatch(event: ThemeEvent): ThemeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ThemeEvent.Switch -> onSwitch(event.kind, event.transitionMs)
            is ThemeEvent.Fail -> onFail(event.reason)
            ThemeEvent.Reset -> onReset()
        }
    }

    private fun onSwitch(kindRaw: String, overrideMs: Int): ThemeState {
        val row = rows[kindRaw.trim().lowercase()]
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ThemeMark.INVALID
            lastHint = "unknown-theme"
            reason = "theme-kind-unknown"
            stage = ThemeStage.Failed
            return state
        }
        var ms = if (overrideMs < 0) row.defaultMs else overrideMs
        var clamped = false
        if (ms < MIN_MS) { ms = MIN_MS; clamped = true }
        if (ms > MAX_MS) { ms = MAX_MS; clamped = true }
        val fromKind = state.kind
        state = ThemeState(true, row.kind, row.backgroundToken, row.textToken, row.accentToken, ms, fromKind)
        stats = stats.copy(
            switchedCount = stats.switchedCount + 1,
            transitionSnap = ms,
        )
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = ThemeMark.CLAMPED
            lastHint = "transition-ms-clamped"
            stage = ThemeStage.Degraded
        } else {
            lastMark = ThemeMark.PLAIN
            lastHint = ""
            stage = ThemeStage.Ready
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): ThemeState {
        stage = ThemeStage.Failed
        this.reason = reason
        lastMark = ThemeMark.FAILED
        lastHint = "theme-failed"
        return state
    }

    private fun onReset(): ThemeState {
        state = ThemeState(false, "", "", "", "", 0, "")
        reason = ""
        lastMark = ThemeMark.PLAIN
        lastHint = ""
        stage = ThemeStage.Empty
        return state
    }

    private fun buildRows(): Map<String, ThemeRow> {
        val paper = ThemeRow("paper", "theme.bg.paper", "theme.text.paper", "theme.accent.gold", 320)
        val night = ThemeRow("night", "theme.bg.night", "theme.text.night", "theme.accent.moon", 360)
        val eye = ThemeRow("eyecare", "theme.bg.eyecare", "theme.text.eyecare", "theme.accent.jade", 260)
        val map = HashMap<String, ThemeRow>()
        map["paper"] = paper
        map["纸"] = paper
        map["白纸"] = paper
        map["night"] = night
        map["夜"] = night
        map["夜间"] = night
        map["eyecare"] = eye
        map["护眼"] = eye
        map["绿护"] = eye
        return map
    }

    private companion object {
        const val MIN_MS: Int = 80
        const val MAX_MS: Int = 800
    }
}

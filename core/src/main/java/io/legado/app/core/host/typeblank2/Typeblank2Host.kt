package io.legado.app.core.host.typeblank2

/** 最近一次事件的处置标记；模块内可见，不对外暴露动作。 */
internal enum class Typeblank2Mark {
    PLAIN,
    OK,
    DEGRADED,
    EMPTY,
    FAIL,
}

/**
 * 排版空态评估器（纯 JVM，可单测，整数口径）。
 *
 * 覆盖三种空态：字号越界、行距非法、视口过小；每种场景收口到固定文案键与建议动作，
 * 不抛异常、不做 null 兜底。
 *
 * 判据对应：
 * - 判据①：字号低于 9 或高于 64 判 FONT_OUT_OF_RANGE；
 * - 判据②：倍率低于 800 或高于 2000 判 LINE_RATIO_INVALID；
 * - 判据③：视口高低于 24 判 VIEWPORT_TOO_SMALL；
 * - 判据④：优先级字号 → 倍率 → 视口，先命中先收口；
 * - 判据⑤：建议带严重级与可重试标记，文案键稳定供接线翻译；
 * - 判据⑥：Ready / Degraded(视口偏窄) / Empty(待补参数) / Failed(非法入参)。
 */
class Typeblank2Host {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。为什么：对外只暴露当前态供界面按态渲染，不开放外部直接跳转状态。 */
    var hostState: Typeblank2HostState = Typeblank2HostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。为什么：快照不可变，防止上层改写历史结论与最新结果。 */
    var state: Typeblank2State = emptyState()
        private set

    /** 只读累计统计，不参与判定。为什么：统计与空态收口分离，避免计数变化反作用于状态判定。 */
    var stats: Typeblank2Stats = Typeblank2Stats.Empty
        private set

    /** 最近一次事件处置标记。 */
    private var lastMark: Typeblank2Mark = Typeblank2Mark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<Typeblank2Result> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。为什么：先打点再收口，保证事件计数不漏，判定口径单一收口在 Host。 */
    fun dispatch(event: Typeblank2Event): Typeblank2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Typeblank2Event.Assess -> onAssess(
                fontPx = event.fontPx,
                ratioPerMille = event.ratioPerMille,
                viewportHeightPx = event.viewportHeightPx,
                nowMs = event.nowMs,
            )
            Typeblank2Event.Reset -> onReset()
        }
    }

    private fun onAssess(fontPx: Int, ratioPerMille: Int, viewportHeightPx: Int, nowMs: Long): Typeblank2State {
        if (fontPx < 0 || ratioPerMille < 0 || viewportHeightPx < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            history.add(invalidResult(fontPx, ratioPerMille, viewportHeightPx, nowMs))
            lastMark = Typeblank2Mark.FAIL
            lastHint = "type.input.invalid"
            refreshHostState()
            return snapshot()
        }
        val scene = resolveScene(fontPx, ratioPerMille, viewportHeightPx)
        val advice = adviceFor(scene)
        val result = Typeblank2Result(
            scene = scene,
            advice = advice,
            fontPx = fontPx,
            ratioPerMille = ratioPerMille,
            viewportHeightPx = viewportHeightPx,
            atMs = nowMs,
        )
        history.add(result)
        stats = when (scene) {
            Typeblank2Scene.NONE -> stats.copy(noneCount = stats.noneCount + 1)
            Typeblank2Scene.FONT_OUT_OF_RANGE -> stats.copy(fontCount = stats.fontCount + 1)
            Typeblank2Scene.LINE_RATIO_INVALID -> stats.copy(ratioCount = stats.ratioCount + 1)
            Typeblank2Scene.VIEWPORT_TOO_SMALL -> stats.copy(viewportCount = stats.viewportCount + 1)
        }
        lastMark = when (scene) {
            Typeblank2Scene.NONE -> Typeblank2Mark.OK
            else -> Typeblank2Mark.EMPTY
        }
        lastHint = advice.copyKey
        refreshHostState()
        return snapshot()
    }

    /** 场景优先级：字号 → 倍率 → 视口，先命中先收口。 */
    private fun resolveScene(fontPx: Int, ratioPerMille: Int, viewportHeightPx: Int): Typeblank2Scene = when {
        fontPx < FONT_MIN || fontPx > FONT_MAX -> Typeblank2Scene.FONT_OUT_OF_RANGE
        ratioPerMille < RATIO_MIN || ratioPerMille > RATIO_MAX -> Typeblank2Scene.LINE_RATIO_INVALID
        viewportHeightPx < VIEWPORT_MIN -> Typeblank2Scene.VIEWPORT_TOO_SMALL
        else -> Typeblank2Scene.NONE
    }

    private fun adviceFor(scene: Typeblank2Scene): Typeblank2Advice = when (scene) {
        Typeblank2Scene.NONE -> Typeblank2Advice(
            copyKey = "type.blank.ok",
            suggestion = "none",
            scene = scene,
            severity = 0,
            retryable = false,
        )
        Typeblank2Scene.FONT_OUT_OF_RANGE -> Typeblank2Advice(
            copyKey = "type.blank.font-range",
            suggestion = "adjust-base-font-between-9-and-64",
            scene = scene,
            severity = 2,
            retryable = true,
        )
        Typeblank2Scene.LINE_RATIO_INVALID -> Typeblank2Advice(
            copyKey = "type.blank.line-ratio",
            suggestion = "set-ratio-between-800-and-2000",
            scene = scene,
            severity = 2,
            retryable = true,
        )
        Typeblank2Scene.VIEWPORT_TOO_SMALL -> Typeblank2Advice(
            copyKey = "type.blank.viewport-small",
            suggestion = "enlarge-area-or-shrink-font",
            scene = scene,
            severity = 3,
            retryable = true,
        )
    }

    private fun invalidResult(fontPx: Int, ratioPerMille: Int, viewportHeightPx: Int, nowMs: Long): Typeblank2Result =
        Typeblank2Result(
            scene = Typeblank2Scene.NONE,
            advice = adviceFor(Typeblank2Scene.NONE).copy(
                copyKey = "type.input.invalid",
                suggestion = "retry-assess",
                severity = 0,
                retryable = false,
            ),
            fontPx = fontPx,
            ratioPerMille = ratioPerMille,
            viewportHeightPx = viewportHeightPx,
            atMs = nowMs,
        )

    private fun onReset(): Typeblank2State {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = Typeblank2Mark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：非法入参为 Failed；三类空态为 Empty；视口偏窄为 Degraded；正常为 Ready。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = Typeblank2HostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.advice.copyKey == "type.input.invalid" -> Typeblank2HostState.Failed
            latest.scene != Typeblank2Scene.NONE -> Typeblank2HostState.Empty
            latest.viewportHeightPx in VIEWPORT_MIN..VIEWPORT_TIGHT_MAX -> Typeblank2HostState.Degraded
            else -> Typeblank2HostState.Ready
        }
    }

    private fun snapshot(): Typeblank2State = Typeblank2State(
        latest = history.lastOrNull() ?: placeholderResult(),
        history = history.toList(),
    )

    private fun placeholderResult(): Typeblank2Result = Typeblank2Result(
        scene = Typeblank2Scene.NONE,
        advice = adviceFor(Typeblank2Scene.NONE),
        fontPx = 0,
        ratioPerMille = 0,
        viewportHeightPx = 0,
        atMs = 0L,
    )

    private fun emptyState(): Typeblank2State = Typeblank2State(
        latest = placeholderResult(),
        history = emptyList(),
    )

    private companion object {
        const val FONT_MIN = 9
        const val FONT_MAX = 64
        const val RATIO_MIN = 800
        const val RATIO_MAX = 2000
        const val VIEWPORT_MIN = 24
        const val VIEWPORT_TIGHT_MAX = 31
    }
}

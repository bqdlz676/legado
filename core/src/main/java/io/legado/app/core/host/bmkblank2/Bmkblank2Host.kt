package io.legado.app.core.host.bmkblank2

/** 最近一次事件的处置标记；与公开只读属性同可见性，避免私有类型外泄。 */
enum class Bmkblank2Mark {
    PLAIN,
    OK,
    DEGRADED,
    EMPTY,
    FAIL,
}

/**
 * 书签空态评估器（纯 JVM，可单测）。
 *
 * 覆盖三种空态：无书签可导出、导入文本为空、文本非空但全部坏行；
 * 每种场景收口到固定文案键与建议动作，不抛异常、不做 null 兜底。
 *
 * 判据对应：
 * - 判据①：书签计数为零判 NO_BOOKMARKS，给出补书签建议；
 * - 判据②：行数为零判 EMPTY_TEXT，给出重新粘贴建议；
 * - 判据③：好行为零且坏行大于零判 ALL_BAD_LINES，给出编码与格式建议；
 * - 判据④：计数为负判非法入参，独立原因键，不混入空态；
 * - 判据⑤：建议带严重级与可重试标记，文案键稳定供接线翻译；
 * - 判据⑥：Ready / Degraded(好坏混杂) / Empty(待补内容) / Failed(全坏或非法)。
 */
class Bmkblank2Host {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: Bmkblank2HostState = Bmkblank2HostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: Bmkblank2State = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Bmkblank2Stats = Bmkblank2Stats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: Bmkblank2Mark = Bmkblank2Mark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<Bmkblank2Result> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Bmkblank2Event): Bmkblank2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Bmkblank2Event.Assess -> onAssess(
                bookmarkCount = event.bookmarkCount,
                lineCount = event.lineCount,
                goodCount = event.goodCount,
                badCount = event.badCount,
                nowMs = event.nowMs,
            )
            Bmkblank2Event.Reset -> onReset()
        }
    }

    private fun onAssess(
        bookmarkCount: Int,
        lineCount: Int,
        goodCount: Int,
        badCount: Int,
        nowMs: Long,
    ): Bmkblank2State {
        if (bookmarkCount < 0 || lineCount < 0 || goodCount < 0 || badCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            val result = invalidResult(bookmarkCount, lineCount, goodCount, badCount, nowMs)
            history.add(result)
            lastMark = Bmkblank2Mark.FAIL
            lastHint = "blank.input.invalid"
            refreshHostState()
            state = snapshot()
            return state
        }
        val scene = resolveScene(bookmarkCount, lineCount, goodCount, badCount)
        val advice = adviceFor(scene)
        val result = Bmkblank2Result(
            scene = scene,
            advice = advice,
            bookmarkCount = bookmarkCount,
            lineCount = lineCount,
            goodCount = goodCount,
            badCount = badCount,
            checkedAtMs = nowMs,
        )
        history.add(result)
        stats = when (scene) {
            Bmkblank2Scene.NONE -> stats.copy(noneCount = stats.noneCount + 1)
            Bmkblank2Scene.NO_BOOKMARKS -> stats.copy(noBookmarkCount = stats.noBookmarkCount + 1)
            Bmkblank2Scene.EMPTY_TEXT -> stats.copy(emptyTextCount = stats.emptyTextCount + 1)
            Bmkblank2Scene.ALL_BAD_LINES -> stats.copy(allBadCount = stats.allBadCount + 1)
        }
        lastMark = when (scene) {
            Bmkblank2Scene.NONE -> if (badCount > 0) Bmkblank2Mark.DEGRADED else Bmkblank2Mark.OK
            Bmkblank2Scene.NO_BOOKMARKS, Bmkblank2Scene.EMPTY_TEXT -> Bmkblank2Mark.EMPTY
            Bmkblank2Scene.ALL_BAD_LINES -> Bmkblank2Mark.FAIL
        }
        lastHint = advice.copyKey
        refreshHostState()
        state = snapshot()
        return state
    }

    /** 场景优先级：无书签 → 空文本 → 全坏行 → 非空态。 */
    private fun resolveScene(bookmarkCount: Int, lineCount: Int, goodCount: Int, badCount: Int): Bmkblank2Scene = when {
        bookmarkCount == 0 -> Bmkblank2Scene.NO_BOOKMARKS
        lineCount == 0 -> Bmkblank2Scene.EMPTY_TEXT
        goodCount == 0 && badCount > 0 -> Bmkblank2Scene.ALL_BAD_LINES
        else -> Bmkblank2Scene.NONE
    }

    private fun adviceFor(scene: Bmkblank2Scene): Bmkblank2Advice = when (scene) {
        Bmkblank2Scene.NONE -> Bmkblank2Advice(
            copyKey = "blank.content.ok",
            suggestion = "none",
            scene = scene,
            severity = 0,
            retryable = false,
        )
        Bmkblank2Scene.NO_BOOKMARKS -> Bmkblank2Advice(
            copyKey = "blank.bookmark.none",
            suggestion = "open-shelf-and-add",
            scene = scene,
            severity = 1,
            retryable = false,
        )
        Bmkblank2Scene.EMPTY_TEXT -> Bmkblank2Advice(
            copyKey = "blank.import.empty",
            suggestion = "paste-exported-text",
            scene = scene,
            severity = 2,
            retryable = true,
        )
        Bmkblank2Scene.ALL_BAD_LINES -> Bmkblank2Advice(
            copyKey = "blank.import.all-bad",
            suggestion = "check-encoding-and-format",
            scene = scene,
            severity = 3,
            retryable = true,
        )
    }

    private fun invalidResult(bookmarkCount: Int, lineCount: Int, goodCount: Int, badCount: Int, nowMs: Long): Bmkblank2Result = Bmkblank2Result(
        scene = Bmkblank2Scene.NONE,
        advice = Bmkblank2Advice(
            copyKey = "blank.input.invalid",
            suggestion = "retry-assess",
            scene = Bmkblank2Scene.NONE,
            severity = 0,
            retryable = false,
        ),
        bookmarkCount = bookmarkCount,
        lineCount = lineCount,
        goodCount = goodCount,
        badCount = badCount,
        checkedAtMs = nowMs,
    )

    private fun onReset(): Bmkblank2State {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = Bmkblank2Mark.PLAIN
        lastHint = ""
        refreshHostState()
        state = snapshot()
        return state
    }

    /** 判据⑥：全坏行或非法入参为 Failed；待补内容为 Empty；好坏混杂为 Degraded；正常为 Ready。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = Bmkblank2HostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.advice.copyKey == "blank.input.invalid" -> Bmkblank2HostState.Failed
            latest.scene == Bmkblank2Scene.ALL_BAD_LINES -> Bmkblank2HostState.Failed
            latest.scene == Bmkblank2Scene.NO_BOOKMARKS -> Bmkblank2HostState.Empty
            latest.scene == Bmkblank2Scene.EMPTY_TEXT -> Bmkblank2HostState.Empty
            latest.badCount > 0 -> Bmkblank2HostState.Degraded
            else -> Bmkblank2HostState.Ready
        }
    }

    private fun snapshot(): Bmkblank2State = Bmkblank2State(
        latest = history.lastOrNull() ?: placeholderResult(0L),
        history = history.toList(),
    )

    private fun placeholderResult(nowMs: Long): Bmkblank2Result = Bmkblank2Result(
        scene = Bmkblank2Scene.NONE,
        advice = adviceFor(Bmkblank2Scene.NONE),
        bookmarkCount = 0,
        lineCount = 0,
        goodCount = 0,
        badCount = 0,
        checkedAtMs = nowMs,
    )

    private fun emptyState(): Bmkblank2State = Bmkblank2State(
        latest = placeholderResult(0L),
        history = emptyList(),
    )
}

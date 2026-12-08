package io.legado.app.core.host.creaseblank

/**
 * 折痕空态装配器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：strength / width / height 不得为负，否则落 Failed；
 * 声明无折痕却带正强度视为自相矛盾，记 Degraded；
 * 画布低于最小尺寸记 TOO_SMALL；其次判无折痕、强度为零；其余为有效折痕 Ready。
 * 每个空态都给固定文案键与建议动作键，不允许白屏。
 */
class CreaseblankHost {

    /** 当前装配报告（不可变，外部只读）。 */
    var report: BlankReport = BlankReport(kind = BlankKind.NONE_BLANK, textKey = "", adviceKey = "", retryable = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CreaseblankStats = CreaseblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankReport {
        if (e.strength < 0 || e.width < 0 || e.height < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "invalid-blank-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return report
        }
        if (!e.hasCrease && e.strength > 0) {
            report = BlankReport(
                kind = BlankKind.NONE_CREASE,
                textKey = KEY_NONE_CREASE,
                adviceKey = ADVICE_RECHECK,
                retryable = true,
            )
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = BlankMark.INCONSISTENT
            lastHint = "inconsistent-crease"
            reasonCode = 0
            stage = BlankStage.Degraded
            return report
        }
        if (e.width < MIN_W || e.height < MIN_H) {
            report = BlankReport(
                kind = BlankKind.TOO_SMALL,
                textKey = KEY_TOO_SMALL,
                adviceKey = ADVICE_ENLARGE,
                retryable = true,
            )
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = BlankMark.BLANK_SMALL
            lastHint = "canvas-too-small"
            reasonCode = 0
            stage = BlankStage.Empty
            return report
        }
        if (!e.hasCrease) {
            report = BlankReport(
                kind = BlankKind.NONE_CREASE,
                textKey = KEY_NONE_CREASE,
                adviceKey = ADVICE_ADD_CREASE,
                retryable = true,
            )
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = BlankMark.BLANK_NONE
            lastHint = ""
            reasonCode = 0
            stage = BlankStage.Empty
            return report
        }
        if (e.strength == 0) {
            report = BlankReport(
                kind = BlankKind.ZERO_STRENGTH,
                textKey = KEY_ZERO_STRENGTH,
                adviceKey = ADVICE_RAISE_STRENGTH,
                retryable = true,
            )
            stats = stats.copy(blankCount = stats.blankCount + 1)
            lastMark = BlankMark.BLANK_ZERO
            lastHint = ""
            reasonCode = 0
            stage = BlankStage.Empty
            return report
        }
        report = BlankReport(
            kind = BlankKind.NONE_BLANK,
            textKey = KEY_NONE_BLANK,
            adviceKey = ADVICE_NONE,
            retryable = false,
        )
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        lastHint = ""
        reasonCode = 0
        stage = BlankStage.Ready
        return report
    }

    private fun onReset(): BlankReport {
        report = BlankReport(kind = BlankKind.NONE_BLANK, textKey = "", adviceKey = "", retryable = false)
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        lastHint = ""
        return report
    }

    companion object {
        const val MIN_W = 24
        const val MIN_H = 24
        const val CODE_INVALID_INPUT = 1
        const val KEY_TOO_SMALL = "crease.blank.small"
        const val KEY_NONE_CREASE = "crease.blank.none_crease"
        const val KEY_ZERO_STRENGTH = "crease.blank.zero"
        const val KEY_NONE_BLANK = "crease.blank.none"
        const val ADVICE_ENLARGE = "crease.advice.enlarge_canvas"
        const val ADVICE_ADD_CREASE = "crease.advice.add_crease"
        const val ADVICE_RAISE_STRENGTH = "crease.advice.raise_strength"
        const val ADVICE_RECHECK = "crease.advice.recheck_input"
        const val ADVICE_NONE = "crease.advice.none"
    }
}

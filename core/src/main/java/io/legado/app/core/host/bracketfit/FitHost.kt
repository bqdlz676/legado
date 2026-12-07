package io.legado.app.core.host.bracketfit

/**
 * 书档托架 · 配隙宿主（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：书厚与档距 → 余隙、是否需收档、建议档位）：
 * - 先判零与非法：书厚 ≤ 0、档距 ≤ 0、书厚 > 档距分别落已知问题态；
 * - 合法输入算余隙，余隙 > 书厚 1/3 才收档，建议档位按每档固定节距向上取整；
 * - 全整数运算，除法前先判零；时间戳由事件入参带入，宿主不读系统时钟；
 * - 未识别分类落 [FitStage.Failed]，已知分类附非空明细时降为 [FitStage.Degraded]。
 */
class FitHost {

    private companion object {
        /** 每一档沿收档方向收进的厚度单位；建议格数按此节距向上取整。 */
        const val PITCH = 8

        const val KEY_THICKNESS_ZERO = "bracket.fit.thickness_zero"
        const val KEY_GAP_ILLEGAL = "bracket.fit.gap_illegal"
        const val KEY_OVERSIZE = "bracket.fit.oversize"
        const val KEY_OK_FIT = "bracket.fit.ok_fit"
        const val KEY_OK_RETRACT = "bracket.fit.ok_retract"
        const val KEY_UNKNOWN = "bracket.fit.unknown"

        const val SUGGEST_THICKNESS_ZERO = "书厚为零，请重新量取书脊厚度后再配档"
        const val SUGGEST_GAP_ILLEGAL = "档距需为正值，请把格板间距调到有效量程"
        const val SUGGEST_OVERSIZE = "书厚超出档距，请放宽档距或更换更小格板"
        const val SUGGEST_UNKNOWN = "配隙原因未识别，请检查托架配置后重试"
    }

    /** 当前配隙快照（不可变，外部只读）；初始为零哨兵，不做 null 兜底。 */
    var state: FitState = FitState(
        bookThickness = 0,
        slotGap = 0,
        remainder = 0,
        needRetract = false,
        suggestedSlot = 0,
        issue = FitIssue.UNKNOWN,
        textKey = "",
        suggestion = "",
        detail = "",
    )
        private set

    /** 宿主显式状态。 */
    var stage: FitStage = FitStage.Ready
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FitVerdict = FitVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: FitStats = FitStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: FitEvent): FitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is FitEvent.Measure -> onMeasure(event.bookThickness, event.slotGap, event.nowMs)
            is FitEvent.Resolve -> onResolve(event.issue, event.detail, event.nowMs)
            FitEvent.Reset -> onReset()
        }
        return state
    }

    /** 实测分支：先拦非法，再算余隙与收档建议。 */
    private fun onMeasure(bookThickness: Int, slotGap: Int, nowMs: Long) {
        lastEventMs = nowMs
        when {
            bookThickness <= 0 -> onThicknessZero(bookThickness)
            slotGap <= 0 -> onGapIllegal(slotGap)
            bookThickness > slotGap -> onOversize(bookThickness, slotGap)
            else -> onFit(bookThickness, slotGap)
        }
    }

    /** 书厚为零：出对应文案键与重新量厚建议，不进入 1/3 除法。 */
    private fun onThicknessZero(bookThickness: Int) {
        stage = FitStage.Empty
        lastMark = FitVerdict.INVALID
        publish(
            issue = FitIssue.THICKNESS_ZERO,
            remainder = 0,
            needRetract = false,
            suggestedSlot = 0,
            textKey = KEY_THICKNESS_ZERO,
            suggestion = SUGGEST_THICKNESS_ZERO,
            detail = bookThickness.toString(),
            bookThickness = bookThickness,
            slotGap = 0,
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_THICKNESS_ZERO,
        )
    }

    /** 档距非法（≤0）：出拦截建议，非法原值转明细携带。 */
    private fun onGapIllegal(slotGap: Int) {
        stage = FitStage.Empty
        lastMark = FitVerdict.INVALID
        publish(
            issue = FitIssue.GAP_ILLEGAL,
            remainder = 0,
            needRetract = false,
            suggestedSlot = 0,
            textKey = KEY_GAP_ILLEGAL,
            suggestion = SUGGEST_GAP_ILLEGAL,
            detail = slotGap.toString(),
            bookThickness = 0,
            slotGap = slotGap,
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = KEY_GAP_ILLEGAL,
        )
    }

    /** 书厚超档距：余隙为负，提示放宽档距，不出收档建议。 */
    private fun onOversize(bookThickness: Int, slotGap: Int) {
        val remainder = slotGap - bookThickness
        stage = FitStage.Empty
        lastMark = FitVerdict.INVALID
        publish(
            issue = FitIssue.OVERSIZE,
            remainder = remainder,
            needRetract = false,
            suggestedSlot = 0,
            textKey = KEY_OVERSIZE,
            suggestion = SUGGEST_OVERSIZE,
            detail = "${bookThickness}/${slotGap}",
            bookThickness = bookThickness,
            slotGap = slotGap,
        )
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastRemainder = remainder,
            lastTextKey = KEY_OVERSIZE,
        )
    }

    /** 合法配隙：算余隙、1/3 阈值与建议档位；除法前书厚已确认 > 0。 */
    private fun onFit(bookThickness: Int, slotGap: Int) {
        val remainder = slotGap - bookThickness
        val third = bookThickness / 3
        val needRetract = remainder > third
        val suggestedSlot = if (needRetract) {
            (remainder + PITCH - 1) / PITCH
        } else {
            0
        }
        val textKey = if (needRetract) KEY_OK_RETRACT else KEY_OK_FIT
        val suggestion = if (needRetract) {
            "余隙偏大，建议向收档方向推进 $suggestedSlot 格"
        } else {
            "余隙合适，托架保持当前档位"
        }
        stage = FitStage.Ready
        lastMark = if (needRetract) FitVerdict.RETRACT else FitVerdict.PLAIN
        publish(
            issue = FitIssue.UNKNOWN,
            remainder = remainder,
            needRetract = needRetract,
            suggestedSlot = suggestedSlot,
            textKey = textKey,
            suggestion = suggestion,
            detail = "",
            bookThickness = bookThickness,
            slotGap = slotGap,
        )
        stats = stats.copy(
            fitCount = stats.fitCount + 1,
            retractCount = stats.retractCount + if (needRetract) 1 else 0,
            lastRemainder = remainder,
            lastTextKey = textKey,
        )
    }

    /** 通用解析：未识别分类落 Failed；已知分类按明细是否为空区分 Empty / Degraded。 */
    private fun onResolve(issue: FitIssue, detail: String, nowMs: Long) {
        lastEventMs = nowMs
        if (issue == FitIssue.UNKNOWN) {
            stage = FitStage.Failed
            lastMark = FitVerdict.INVALID
            publish(issue, 0, false, 0, KEY_UNKNOWN, SUGGEST_UNKNOWN, detail, 0, 0)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        val degraded = detail.isNotEmpty()
        stage = if (degraded) FitStage.Degraded else FitStage.Empty
        lastMark = if (degraded) FitVerdict.DEGRADED else FitVerdict.PLAIN
        val key = keyFor(issue)
        publish(issue, 0, false, 0, key, suggestionFor(issue), detail, 0, 0)
        stats = stats.copy(
            issueCount = stats.issueCount + 1,
            lastTextKey = key,
        )
    }

    private fun onReset() {
        stage = FitStage.Ready
        lastMark = FitVerdict.PLAIN
        publish(FitIssue.UNKNOWN, 0, false, 0, "", "", "", 0, 0)
    }

    private fun keyFor(issue: FitIssue): String = when (issue) {
        FitIssue.THICKNESS_ZERO -> KEY_THICKNESS_ZERO
        FitIssue.GAP_ILLEGAL -> KEY_GAP_ILLEGAL
        FitIssue.OVERSIZE -> KEY_OVERSIZE
        FitIssue.UNKNOWN -> KEY_UNKNOWN
    }

    private fun suggestionFor(issue: FitIssue): String = when (issue) {
        FitIssue.THICKNESS_ZERO -> SUGGEST_THICKNESS_ZERO
        FitIssue.GAP_ILLEGAL -> SUGGEST_GAP_ILLEGAL
        FitIssue.OVERSIZE -> SUGGEST_OVERSIZE
        FitIssue.UNKNOWN -> SUGGEST_UNKNOWN
    }

    private fun publish(
        issue: FitIssue,
        remainder: Int,
        needRetract: Boolean,
        suggestedSlot: Int,
        textKey: String,
        suggestion: String,
        detail: String,
        bookThickness: Int,
        slotGap: Int,
    ) {
        state = FitState(
            bookThickness = bookThickness,
            slotGap = slotGap,
            remainder = remainder,
            needRetract = needRetract,
            suggestedSlot = suggestedSlot,
            issue = issue,
            textKey = textKey,
            suggestion = suggestion,
            detail = detail,
        )
    }
}

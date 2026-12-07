package io.legado.app.core.host.earblank

/**
 * 书耳空态 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、文案键与建议快照出，
 * 三种落空态的命中优先级收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算）。
 *
 * 口径要点：
 * - ① 耳宽为 0 命中 ZeroWidth；字高 ≤ 0 命中 BadHeight；行宽为 0 命中 ZeroLine。
 * - ② 多态同时命中时按 耳宽 → 字高 → 行宽 的固定优先级取第一个。
 * - ③ 耳宽为负或行宽为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 空态挂起记 Degraded；三项均有效记 Ready。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class EarblankHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1

        /** 就绪文案键。 */
        const val KEY_READY = "ear.blank.ready"

        /** 耳宽为 0 文案键。 */
        const val KEY_ZERO_WIDTH = "ear.blank.zero_width"

        /** 字高非法文案键。 */
        const val KEY_BAD_HEIGHT = "ear.blank.bad_height"

        /** 行宽为 0 文案键。 */
        const val KEY_ZERO_LINE = "ear.blank.zero_line"

        /** 耳宽为 0 建议。 */
        const val ADVICE_ZERO_WIDTH = "请加宽书耳折口至二十像素以上"

        /** 字高非法建议。 */
        const val ADVICE_BAD_HEIGHT = "字高须为正整数，请回退默认字高"

        /** 行宽为 0 建议。 */
        const val ADVICE_ZERO_LINE = "行宽未取到，请重取护封尺寸"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: EarblankResult = EarblankResult(
        earW = 0,
        charH = 0,
        lineW = 0,
        copyKey = "",
        advice = "",
        kind = EarblankKind.None,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EarblankStage = EarblankStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EarblankMark = EarblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EarblankStats = EarblankStats.Empty
        private set

    /** 当前耳宽 px。 */
    private var earW: Int = 0

    /** 当前字高 px。 */
    private var charH: Int = 0

    /** 当前行宽 px。 */
    private var lineW: Int = 0

    /** 是否已携入规格（判据⑥ Empty 口径）。 */
    private var blankKnown: Boolean = false

    /** 上一条原始耳宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawEar: Int = RAW_NONE

    /** 上一条原始字高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawCharH: Int = RAW_NONE

    /** 上一条原始行宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLineW: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EarblankEvent): EarblankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EarblankEvent.CheckBlank -> onCheck(event.earW, event.charH, event.lineW, event.nowMs)
            is EarblankEvent.Reset -> onReset()
        }
    }

    private fun onCheck(rawEar: Int, rawCharH: Int, rawLineW: Int, nowMs: Long): EarblankResult {
        if (stage == EarblankStage.Failed) {
            return reject()
        }
        if (rawEar < 0 || rawLineW < 0) {
            fail("空态规格非法：earW=$rawEar lineW=$rawLineW")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawEar == lastRawEar && rawCharH == lastRawCharH && rawLineW == lastRawLineW) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = EarblankMark.IDEMPOTENT
            return publish()
        }
        lastRawEar = rawEar
        lastRawCharH = rawCharH
        lastRawLineW = rawLineW
        blankKnown = true
        earW = rawEar
        charH = rawCharH
        lineW = rawLineW

        when {
            rawEar == 0 -> {
                stats = stats.copy(blankWidthCount = stats.blankWidthCount + 1)
                lastMark = EarblankMark.BLANK_WIDTH
                stage = EarblankStage.Degraded
            }
            rawCharH <= 0 -> {
                stats = stats.copy(blankHeightCount = stats.blankHeightCount + 1)
                lastMark = EarblankMark.BLANK_HEIGHT
                stage = EarblankStage.Degraded
            }
            rawLineW == 0 -> {
                stats = stats.copy(blankLineCount = stats.blankLineCount + 1)
                lastMark = EarblankMark.BLANK_LINE
                stage = EarblankStage.Degraded
            }
            else -> {
                lastMark = EarblankMark.PLAIN
                stats = stats.copy(successCount = stats.successCount + 1)
                stage = EarblankStage.Ready
            }
        }
        return publish()
    }

    private fun onReset(): EarblankResult {
        earW = 0
        charH = 0
        lineW = 0
        blankKnown = false
        lastRawEar = RAW_NONE
        lastRawCharH = RAW_NONE
        lastRawLineW = RAW_NONE
        stage = EarblankStage.Empty
        reason = ""
        lastMark = EarblankMark.RESET
        return publish()
    }

    private fun reject(): EarblankResult {
        lastMark = EarblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = EarblankStage.Failed
        lastMark = EarblankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): EarblankResult {
        val kind: EarblankKind
        val key: String
        val advice: String
        when {
            earW == 0 && blankKnown -> {
                kind = EarblankKind.ZeroWidth
                key = KEY_ZERO_WIDTH
                advice = ADVICE_ZERO_WIDTH
            }
            charH <= 0 && blankKnown -> {
                kind = EarblankKind.BadHeight
                key = KEY_BAD_HEIGHT
                advice = ADVICE_BAD_HEIGHT
            }
            lineW == 0 && blankKnown -> {
                kind = EarblankKind.ZeroLine
                key = KEY_ZERO_LINE
                advice = ADVICE_ZERO_LINE
            }
            blankKnown -> {
                kind = EarblankKind.Ready
                key = KEY_READY
                advice = ""
            }
            else -> {
                kind = EarblankKind.None
                key = ""
                advice = ""
            }
        }
        val result = EarblankResult(
            earW = earW,
            charH = charH,
            lineW = lineW,
            copyKey = key,
            advice = advice,
            kind = kind,
        )
        state = result
        return result
    }
}

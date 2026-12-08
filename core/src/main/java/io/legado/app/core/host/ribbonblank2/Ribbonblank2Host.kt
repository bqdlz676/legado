package io.legado.app.core.host.ribbonblank2

/**
 * 丝带空态状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，三种空态的文案键、建议与
 * 原因码收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三案文案键：zero / width / phase 各归其位，成对给出建议文案键。
 * - ② 原因码：1 长为零 / 2 带宽非法 / 3 相位缺失。
 * - ③ 相位缺失优先级最高，带宽非法次之，长为零再次；同输入只出一个主案。
 * - ④ 长为零落 Empty；带宽非法与相位缺失落 Degraded；长度为负进 Failed。
 * - ⑤ 四态 Ready / Degraded / Empty / Failed；Failed 后事件一律拒入。
 * - ⑥ 时间由 nowMs 入参注入，不读系统时钟；本包与 core/host 其他子包互不 import。
 */
class Ribbonblank2Host {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: Blank2State = Blank2State(Blank2Kind.None, "", "", 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Ribbonblank2Stage = Ribbonblank2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Ribbonblank2Mark = Ribbonblank2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Ribbonblank2Stats = Ribbonblank2Stats.Empty
        private set

    /** 是否已评估过一次空态。 */
    private var assessed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Ribbonblank2Event): Blank2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Ribbonblank2Event.Assess -> onAssess(event.length, event.width, event.phasePresent, event.nowMs)
            Ribbonblank2Event.Reset -> onReset()
        }
    }

    private fun onAssess(length: Int, width: Int, phasePresent: Boolean, nowMs: Long): Blank2State {
        if (stage == Ribbonblank2Stage.Failed) {
            return reject()
        }
        if (length < 0) {
            fail("丝带长度为负：$length")
            return state
        }

        val next = classify(length, width, phasePresent)
        if (assessed && next == state) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = Ribbonblank2Mark.IDEMPOTENT
            return publish()
        }

        state = next
        assessed = true
        val degradedBranch = next.kind == Blank2Kind.IllegalWidth || next.kind == Blank2Kind.MissingPhase
        if (degradedBranch) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = if (degradedBranch) Ribbonblank2Mark.INVALID else Ribbonblank2Mark.PLAIN
        stats = stats.copy(
            assessedCount = stats.assessedCount + 1,
            successCount = stats.successCount + 1,
            lastStamp = nowMs,
        )
        refreshStage()
        return publish()
    }

    /** 分支优先级：相位缺失 > 带宽非法 > 长为零 > 正常（判据①②③）。 */
    private fun classify(length: Int, width: Int, phasePresent: Boolean): Blank2State = when {
        !phasePresent -> Blank2State(
            kind = Blank2Kind.MissingPhase,
            copyKey = "ribbon.blank2.phase",
            suggestion = "ribbon.blank2.phase.tip",
            reasonCode = 3,
        )
        width <= 0 -> Blank2State(
            kind = Blank2Kind.IllegalWidth,
            copyKey = "ribbon.blank2.width",
            suggestion = "ribbon.blank2.width.tip",
            reasonCode = 2,
        )
        length == 0 -> Blank2State(
            kind = Blank2Kind.ZeroLength,
            copyKey = "ribbon.blank2.zero",
            suggestion = "ribbon.blank2.zero.tip",
            reasonCode = 1,
        )
        else -> Blank2State(kind = Blank2Kind.None, copyKey = "", suggestion = "", reasonCode = 0)
    }

    private fun onReset(): Blank2State {
        assessed = false
        state = Blank2State(Blank2Kind.None, "", "", 0)
        stage = Ribbonblank2Stage.Empty
        reason = ""
        lastMark = Ribbonblank2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Ribbonblank2Stage.Failed) {
            return
        }
        stage = when (state.kind) {
            Blank2Kind.None -> Ribbonblank2Stage.Ready
            Blank2Kind.ZeroLength -> Ribbonblank2Stage.Empty
            Blank2Kind.IllegalWidth, Blank2Kind.MissingPhase -> Ribbonblank2Stage.Degraded
        }
    }

    private fun reject(): Blank2State {
        lastMark = Ribbonblank2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Ribbonblank2Stage.Failed
        lastMark = Ribbonblank2Mark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Blank2State {
        return state
    }
}

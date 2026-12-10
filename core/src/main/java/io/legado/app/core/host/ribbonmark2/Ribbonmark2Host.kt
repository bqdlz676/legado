package io.legado.app.core.host.ribbonmark2

import kotlin.math.min

/**
 * 夹绸书签状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，露出长、够夹判定与建议深度
 * 公式及钳位回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ribbonLen <= 0 或 thickness <= 0 判非法输入，进 Failed。
 * - ② depth 钳到 [0, ribbonLen]，越界计 clamped / invalid。
 * - ③ 露出长 exposed = ribbonLen - depth。
 * - ④ 够夹判据：depth >= 2 * thickness；欠夹时 gripOk 为 false。
 * - ⑤ 建议深度：欠夹补到 2 * thickness，封顶 ribbonLen。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed；包间互不 import。
 */
class Ribbonmark2Host {

    private companion object {
        /** 够夹所需页数倍数：至少夹住两页厚（判据④）。 */
        const val GRIP_PAGES = 2

        /** 默认丝带总长（px，未 Place 时兜底）。 */
        const val DEFAULT_LEN = 120
    }

    /** 当前夹持评估快照（不可变，外部只读）。 */
    var state: Ribbonmark2State = Ribbonmark2State(
        spec = Ribbonmark2Spec(depth = 0, ribbonLen = 0, thickness = 0),
        exposed = 0,
        gripOk = false,
        suggestedDepth = 0,
        gripMargin = 0,
        clamped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Ribbonmark2Stage = Ribbonmark2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Ribbonmark2Mark = Ribbonmark2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Ribbonmark2Stats = Ribbonmark2Stats.Empty
        private set

    /** 是否已落位；未落位落 Empty（判据⑥）。 */
    private var placed: Boolean = false

    /** 当前归一后的夹入深度。 */
    private var depth: Int = 0

    /** 当前丝带总长。 */
    private var ribbonLen: Int = 0

    /** 当前单页厚。 */
    private var thickness: Int = 0

    /** 降级置位：发生过 clamped / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Ribbonmark2Event): Ribbonmark2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Ribbonmark2Event.Place -> onPlace(event.depth, event.ribbonLen, event.thickness, event.nowMs)
            is Ribbonmark2Event.TuneDepth -> onTune(event.depth, event.nowMs)
            Ribbonmark2Event.Reset -> onReset()
        }
    }

    private fun onPlace(depthIn: Int, lenIn: Int, thickIn: Int, nowMs: Long): Ribbonmark2State {
        if (stage == Ribbonmark2Stage.Failed) {
            return reject()
        }
        if (lenIn <= 0) {
            fail("丝带总长必须为正：$lenIn")
            return state
        }
        if (thickIn <= 0) {
            fail("单页厚必须为正：$thickIn")
            return state
        }

        val invalid = depthIn < 0
        val upperClamped = depthIn > lenIn
        val d = depthIn.coerceIn(0, lenIn)
        // 判据⑤配套：归一后与当前规格完全相同则幂等，不改状态。
        if (placed && d == depth && lenIn == ribbonLen && thickIn == thickness) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = Ribbonmark2Mark.IDEMPOTENT
            return publish()
        }

        depth = d
        ribbonLen = lenIn
        thickness = thickIn
        placed = true
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> Ribbonmark2Mark.INVALID
            upperClamped -> Ribbonmark2Mark.CLAMPED
            else -> Ribbonmark2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    private fun onTune(depthIn: Int, nowMs: Long): Ribbonmark2State {
        if (stage == Ribbonmark2Stage.Failed) {
            return reject()
        }
        if (!placed) {
            return reject()
        }

        val invalid = depthIn < 0
        val upperClamped = depthIn > ribbonLen
        val d = depthIn.coerceIn(0, ribbonLen)
        if (!invalid && !upperClamped && d == depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = Ribbonmark2Mark.IDEMPOTENT
            return publish()
        }

        depth = d
        recompute()
        if (invalid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else if (upperClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            invalid -> Ribbonmark2Mark.INVALID
            upperClamped -> Ribbonmark2Mark.CLAMPED
            else -> Ribbonmark2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        refreshStage()
        return publish()
    }

    /** 露出长、夹持余量与建议深度自规格推出（判据③④⑤）；除法不涉及，乘法先判厚为正。 */
    private fun recompute() {
        val exposed = ribbonLen - depth
        val gripNeed = GRIP_PAGES * thickness
        val gripOk = depth >= gripNeed
        val gripMargin = depth - gripNeed
        val suggested = if (gripOk) depth else min(gripNeed, ribbonLen)
        state = state.copy(
            exposed = exposed,
            gripOk = gripOk,
            suggestedDepth = suggested,
            gripMargin = gripMargin,
        )
    }

    private fun onReset(): Ribbonmark2State {
        placed = false
        depth = 0
        ribbonLen = 0
        thickness = 0
        degraded = false
        stage = Ribbonmark2Stage.Empty
        reason = ""
        lastMark = Ribbonmark2Mark.PLAIN
        state = Ribbonmark2State(
            spec = Ribbonmark2Spec(depth = 0, ribbonLen = 0, thickness = 0),
            exposed = 0,
            gripOk = false,
            suggestedDepth = 0,
            gripMargin = 0,
            clamped = false,
        )
        return publish()
    }

    private fun refreshStage() {
        if (stage == Ribbonmark2Stage.Failed) {
            return
        }
        stage = when {
            !placed -> Ribbonmark2Stage.Empty
            degraded -> Ribbonmark2Stage.Degraded
            else -> Ribbonmark2Stage.Ready
        }
    }

    private fun reject(): Ribbonmark2State {
        lastMark = Ribbonmark2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Ribbonmark2Stage.Failed
        lastMark = Ribbonmark2Mark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Ribbonmark2State {
        state = Ribbonmark2State(
            spec = Ribbonmark2Spec(depth = depth, ribbonLen = ribbonLen, thickness = thickness),
            exposed = state.exposed,
            gripOk = state.gripOk,
            suggestedDepth = state.suggestedDepth,
            gripMargin = state.gripMargin,
            clamped = degraded,
        )
        return state
    }
}

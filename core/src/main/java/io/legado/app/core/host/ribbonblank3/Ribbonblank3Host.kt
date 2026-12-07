package io.legado.app.core.host.ribbonblank3

/**
 * 绸带空态状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，三种空态的文案键、建议与
 * 原因码收口在本类，接线侧只能发事件不能就地改快照；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 三案文案键：depth_zero / thickness_illegal / opening_zero 各归其位。
 * - ② 建议文案随文案键成对给出，交壳层本地化。
 * - ③ 原因码：1 深度为零 / 2 页厚非法 / 3 开口为零；同输入只出一个主案。
 * - ④ 优先级：页厚非法最高，深度为零次之，开口为零再次；深度 / 开口为负进 Failed。
 * - ⑤ 四态 Ready / Degraded（越界钳制）/ Empty（零值空态）/ Failed；Failed 后事件一律拒入。
 * - ⑥ 时间由 nowMs 入参注入，不读系统时钟；本包与 core/host 其他子包互不 import。
 */
class Ribbonblank3Host {

    private companion object {
        /** 深度上界（px），越界钳回并计降级。 */
        const val DEPTH_MAX = 400

        /** 开口上界（px），越界钳回并计降级。 */
        const val OPEN_MAX = 200
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: Blank3State = Blank3State(Blank3Kind.None, "", "", 0, 0, 0, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Ribbonblank3Stage = Ribbonblank3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不使用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Ribbonblank3Mark = Ribbonblank3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Ribbonblank3Stats = Ribbonblank3Stats.Empty
        private set

    /** 是否已评估过一次空态。 */
    private var assessed: Boolean = false

    /** 降级置位：发生过越界钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Ribbonblank3Event): Blank3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Ribbonblank3Event.Assess -> onAssess(event.depth, event.thickness, event.opening, event.nowMs)
            Ribbonblank3Event.Reset -> onReset()
        }
    }

    private fun onAssess(depthIn: Int, thickIn: Int, openIn: Int, nowMs: Long): Blank3State {
        if (stage == Ribbonblank3Stage.Failed) {
            return reject()
        }
        if (depthIn < 0) {
            fail("夹入深度为负：$depthIn")
            return state
        }
        if (openIn < 0) {
            fail("开口为负：$openIn")
            return state
        }

        val upperClamped = depthIn > DEPTH_MAX || openIn > OPEN_MAX
        val d = depthIn.coerceIn(0, DEPTH_MAX)
        val o = openIn.coerceIn(0, OPEN_MAX)
        val next = classify(d, thickIn, o)

        if (assessed && next.kind == state.kind && d == state.depth && thickIn == state.thickness && o == state.opening) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1, lastStamp = nowMs)
            lastMark = Ribbonblank3Mark.IDEMPOTENT
            return publish()
        }

        assessed = true
        state = next
        if (next.kind == Blank3Kind.ThicknessIllegal) {
            stage = Ribbonblank3Stage.Failed
            lastMark = Ribbonblank3Mark.FAILED_INPUT
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        } else {
            if (upperClamped) {
                degraded = true
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                lastMark = Ribbonblank3Mark.INVALID
            } else {
                lastMark = Ribbonblank3Mark.PLAIN
            }
            refreshStage(next.kind)
            stats = stats.copy(successCount = stats.successCount + 1, lastStamp = nowMs)
        }
        return publish()
    }

    /** 按优先级归主案：页厚非法 > 深度为零 > 开口为零 > 正常（判据④）。 */
    private fun classify(depth: Int, thickness: Int, opening: Int): Blank3State {
        if (thickness <= 0) {
            return Blank3State(
                kind = Blank3Kind.ThicknessIllegal,
                copyKey = "ribbon3.blank.thickness_illegal",
                suggestion = "页厚读数无效，请重新量取",
                reasonCode = 2,
                depth = depth,
                thickness = thickness,
                opening = opening,
            )
        }
        if (depth == 0) {
            return Blank3State(
                kind = Blank3Kind.DepthZero,
                copyKey = "ribbon3.blank.depth_zero",
                suggestion = "请将书签再向内夹入至少两页厚",
                reasonCode = 1,
                depth = depth,
                thickness = thickness,
                opening = opening,
            )
        }
        if (opening == 0) {
            return Blank3State(
                kind = Blank3Kind.OpeningZero,
                copyKey = "ribbon3.blank.opening_zero",
                suggestion = "夹子开口为零，请松开后再量",
                reasonCode = 3,
                depth = depth,
                thickness = thickness,
                opening = opening,
            )
        }
        return Blank3State(
            kind = Blank3Kind.None,
            copyKey = "",
            suggestion = "",
            reasonCode = 0,
            depth = depth,
            thickness = thickness,
            opening = opening,
        )
    }

    private fun refreshStage(kind: Blank3Kind) {
        stage = when {
            degraded -> Ribbonblank3Stage.Degraded
            kind == Blank3Kind.None -> Ribbonblank3Stage.Ready
            else -> Ribbonblank3Stage.Empty
        }
    }

    private fun onReset(): Blank3State {
        assessed = false
        degraded = false
        stage = Ribbonblank3Stage.Empty
        reason = ""
        lastMark = Ribbonblank3Mark.PLAIN
        state = Blank3State(Blank3Kind.None, "", "", 0, 0, 0, 0)
        return publish()
    }

    private fun reject(): Blank3State {
        lastMark = Ribbonblank3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Ribbonblank3Stage.Failed
        lastMark = Ribbonblank3Mark.FAILED_INPUT
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Blank3State = state
}

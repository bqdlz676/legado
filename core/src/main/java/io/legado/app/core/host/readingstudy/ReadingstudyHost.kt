package io.legado.app.core.host.readingstudy

import io.legado.app.core.host.readingstudy.ReadingstudyEvent
import io.legado.app.core.host.readingstudy.ReadingstudyMark
import io.legado.app.core.host.readingstudy.ReadingstudyStage
import io.legado.app.core.host.readingstudy.ReadingstudyStats
import io.legado.app.core.host.readingstudy.StudySpec
import io.legado.app.core.host.readingstudy.StudyState
import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读书斋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，书案 / 窗光钳制、
 * 静读专注折算与眩光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① deskCount 钳到 [1, 6]，越界计 clamped。
 * - ② windowLightRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ focus = min(1, 书案/6×0.4 + (1 − |窗光−0.45|/1.0)×0.6)，钳到 [0, 1]。
 * - ④ 窗光比 > 0.85 时 glare=true，计 glare。
 * - ⑤ 同案同光幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / glare）/ Empty（未设书案）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class ReadingstudyHost {

    private companion object {
        /** 书案数下限（判据①）。 */
        const val DESK_MIN = 1

        /** 书案数上限（判据①）。 */
        const val DESK_MAX = 6

        /** 书案折算基准：6 案时案项为 1（判据③）。 */
        const val DESK_BASE = 6

        /** 窗光比下限（判据②）。 */
        const val LIGHT_MIN = 0f

        /** 窗光比上限（判据②）。 */
        const val LIGHT_MAX = 1f

        /** 书案项权重（判据③）。 */
        const val DESK_WEIGHT = 0.4f

        /** 窗光项权重（判据③）。 */
        const val LIGHT_WEIGHT = 0.6f

        /** 专注度下限（判据③）。 */
        const val FOCUS_MIN = 0f

        /** 专注度上限（判据③）。 */
        const val FOCUS_MAX = 1f

        /** 窗光理想值：越近光项越高（判据③）。 */
        const val LIGHT_IDEAL = 0.45f

        /** 窗光离差折算跨度：|窗光−0.45| 除以 1.0（判据③）。 */
        const val LIGHT_SPAN = 1.0f

        /** 眩光闸门：窗光比严格大于 0.85 才计入（判据④）。 */
        const val GLARE_GATE = 0.85f
    }

    /** 当前书斋快照（不可变，外部只读）。 */
    var state: StudyState = StudyState(
        spec = StudySpec(deskCount = DESK_MIN, windowLightRatio = LIGHT_MIN),
        focus = 0f,
        glare = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingstudyStage = ReadingstudyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingstudyMark = ReadingstudyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingstudyStats = ReadingstudyStats.Empty
        private set

    /** 当前书案数（已钳制）。 */
    private var desks: Int = DESK_MIN

    /** 当前窗光比（已钳制）。 */
    private var light: Float = LIGHT_MIN

    /** 是否已设书案（判据⑥ Empty 口径）。 */
    private var deskKnown: Boolean = false

    /** 是否已设窗光；未设前不触发眩光标记，避免空数据误报。 */
    private var lightKnown: Boolean = false

    /** 当前眩光标记（快照回读）。 */
    private var glare: Boolean = false

    /** 当前静读专注度（快照回读）。 */
    private var focus: Float = 0f

    /** 上一条原始书案数；用于判据⑤幂等比对。 */
    private var rawDesk: Int? = null

    /** 上一条原始窗光比；用于判据⑤幂等比对。 */
    private var rawLight: Float? = null

    /** 降级置位：发生过 clamped / glare 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingstudyEvent): StudyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingstudyEvent.SetDesks -> onSetDesks(event.n)
            is ReadingstudyEvent.SetLight -> onSetLight(event.r)
            ReadingstudyEvent.Reset -> onReset()
        }
    }

    private fun onSetDesks(n: Int): StudyState {
        if (stage == ReadingstudyStage.Failed) {
            return reject()
        }
        deskKnown = true

        // 判据⑤：连续同案同光幂等，早退不改状态，避免重复累加眩光 / 钳制计数。
        val idempotent = rawDesk != null && rawDesk == n && rawLight != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstudyMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DESK_MIN || n > DESK_MAX
        desks = n.coerceIn(DESK_MIN, DESK_MAX)
        rawDesk = n

        recomputeFocus()
        // 眩光由窗光闸门共同判定：书案事件只回读快照标记，不重复累计眩光计数，避免同态双计。
        glare = lightKnown && light > GLARE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingstudyMark.CLAMPED
        } else {
            lastMark = ReadingstudyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLight(r: Float): StudyState {
        if (stage == ReadingstudyStage.Failed) {
            return reject()
        }
        // 判据⑥：未设书案时窗光上报被拒，快照保持 Empty。
        if (!deskKnown) {
            return reject()
        }
        if (!r.isFinite()) {
            fail("窗光比含非有限浮点值：$r")
            return publish()
        }
        lightKnown = true

        // 判据⑤：连续同光同案幂等，早退不改状态。
        val idempotent = rawDesk != null && rawLight != null && rawLight == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstudyMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < LIGHT_MIN || r > LIGHT_MAX
        light = r.coerceIn(LIGHT_MIN, LIGHT_MAX)
        rawLight = r

        recomputeFocus()
        glare = light > GLARE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingstudyMark.CLAMPED
            }
            glare -> {
                degraded = true
                stats = stats.copy(glareCount = stats.glareCount + 1)
                lastMark = ReadingstudyMark.GLARE
            }
            else -> lastMark = ReadingstudyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：专注度 = min(1, 书案/6×0.4 + (1 − |窗光−0.45|/1.0)×0.6)，再钳到 [0, 1]。 */
    private fun recomputeFocus() {
        val deskPart = desks.toFloat() / DESK_BASE * DESK_WEIGHT
        val lightPart = (1 - abs(light - LIGHT_IDEAL) / LIGHT_SPAN) * LIGHT_WEIGHT
        val rawFocus = deskPart + lightPart
        focus = min(FOCUS_MAX, rawFocus.coerceIn(FOCUS_MIN, FOCUS_MAX))
    }

    private fun onReset(): StudyState {
        desks = DESK_MIN
        light = LIGHT_MIN
        deskKnown = false
        lightKnown = false
        glare = false
        focus = 0f
        rawDesk = null
        rawLight = null
        degraded = false
        stage = ReadingstudyStage.Empty
        reason = null
        lastMark = ReadingstudyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingstudyStage.Failed) {
            return
        }
        stage = when {
            !deskKnown -> ReadingstudyStage.Empty
            degraded -> ReadingstudyStage.Degraded
            else -> ReadingstudyStage.Ready
        }
    }

    private fun reject(): StudyState {
        lastMark = ReadingstudyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingstudyStage.Failed
        lastMark = ReadingstudyMark.INVALID
    }

    private fun publish(): StudyState {
        val next = StudyState(
            spec = StudySpec(deskCount = desks, windowLightRatio = light),
            focus = focus,
            glare = glare,
        )
        state = next
        return next
    }
}

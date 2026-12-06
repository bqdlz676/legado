package io.legado.app.core.host.readingpinacotheca

import io.legado.app.core.host.readingpinacotheca.PinacothecaSpec
import io.legado.app.core.host.readingpinacotheca.PinacothecaState
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaEvent
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaMark
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaStage
import io.legado.app.core.host.readingpinacotheca.ReadingpinacothecaStats
import kotlin.math.min

/**
 * 阅读图画陈列廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，画框数 / 顶灯排数钳制、
 * 动线顺畅度折算与眩光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① frameCount 钳到 [4, 120]，越界计 clamped。
 * - ② trackLightRows 钳到 [1, 8]，越界计 clamped。
 * - ③ circulation = min(1, 画框数/120×0.5 + 顶灯排数/8×0.5)，钳到 [0, 1]。
 * - ④ trackLightRows > 6 时 glaring=true，计 glaring。
 * - ⑤ 同框同灯幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / glaring）/ Empty（未设画框）/ Failed。
 */
class ReadingpinacothecaHost {

    private companion object {
        /** 画框数下限（判据①）。 */
        const val FRAME_MIN = 4

        /** 画框数上限（判据①）。 */
        const val FRAME_MAX = 120

        /** 画框数折算基准：120 框时画框项为 1（判据③）。 */
        const val FRAME_BASE = 120f

        /** 画框项权重（判据③）。 */
        const val FRAME_WEIGHT = 0.5f

        /** 顶灯排数下限（判据②）。 */
        const val LIGHT_MIN = 1

        /** 顶灯排数上限（判据②）。 */
        const val LIGHT_MAX = 8

        /** 顶灯排数折算基准：8 排时灯效为 1（判据③）。 */
        const val LIGHT_BASE = 8f

        /** 顶灯排数项权重（判据③）。 */
        const val LIGHT_WEIGHT = 0.5f

        /** 动线顺畅度下限（判据③）。 */
        const val CIRC_MIN = 0f

        /** 动线顺畅度上限（判据③）。 */
        const val CIRC_MAX = 1f

        /** 眩光闸门：顶灯排数严格大于 6 才计入（判据④）。 */
        const val GLARE_GATE = 6
    }

    /** 当前陈列廊快照（不可变，外部只读）。 */
    var state: PinacothecaState = PinacothecaState(
        spec = PinacothecaSpec(frameCount = FRAME_MIN, trackLightRows = LIGHT_MIN),
        circulation = 0f,
        glaring = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpinacothecaStage = ReadingpinacothecaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpinacothecaMark = ReadingpinacothecaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpinacothecaStats = ReadingpinacothecaStats.Empty
        private set

    /** 当前画框数（已钳制）。 */
    private var frames: Int = FRAME_MIN

    /** 当前顶灯排数（已钳制）。 */
    private var lights: Int = LIGHT_MIN

    /** 是否已设画框数（判据⑥ Empty 口径）。 */
    private var framesKnown: Boolean = false

    /** 当前眩光标记（快照回读）。 */
    private var glaring: Boolean = false

    /** 当前动线顺畅度（快照回读）。 */
    private var circulation: Float = 0f

    /** 上一条原始画框数；用于判据⑤幂等比对。 */
    private var rawFrames: Int? = null

    /** 上一条原始顶灯排数；用于判据⑤幂等比对。 */
    private var rawLights: Int? = null

    /** 降级置位：发生过 clamped / glaring 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpinacothecaEvent): PinacothecaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpinacothecaEvent.SetFrames -> onSetFrames(event.n)
            is ReadingpinacothecaEvent.SetLights -> onSetLights(event.r)
            ReadingpinacothecaEvent.Reset -> onReset()
        }
    }

    private fun onSetFrames(n: Int): PinacothecaState {
        if (stage == ReadingpinacothecaStage.Failed) {
            return reject()
        }
        framesKnown = true

        // 判据⑤：连续同框同灯幂等，早退不改状态，避免重复累加眩光 / 钳制计数。
        val idempotent = rawFrames != null && rawFrames == n && rawLights != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpinacothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < FRAME_MIN || n > FRAME_MAX
        frames = n.coerceIn(FRAME_MIN, FRAME_MAX)
        rawFrames = n

        recomputeCirculation()
        // 眩光由顶灯排数闸门判定：画框事件只回读快照标记，不重复累计眩光计数，避免同态双计。
        glaring = lights > GLARE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpinacothecaMark.CLAMPED
            }
            glaring -> {
                degraded = true
                stats = stats.copy(glaringCount = stats.glaringCount + 1)
                lastMark = ReadingpinacothecaMark.GLARING
            }
            else -> lastMark = ReadingpinacothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLights(r: Int): PinacothecaState {
        if (stage == ReadingpinacothecaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设画框数时顶灯排数上报被拒，快照保持 Empty。
        if (!framesKnown) {
            return reject()
        }

        // 判据⑤：连续同灯同框幂等，早退不改状态。
        val idempotent = rawFrames != null && rawLights != null && rawLights == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpinacothecaMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < LIGHT_MIN || r > LIGHT_MAX
        lights = r.coerceIn(LIGHT_MIN, LIGHT_MAX)
        rawLights = r

        recomputeCirculation()
        glaring = lights > GLARE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpinacothecaMark.CLAMPED
            }
            glaring -> {
                degraded = true
                stats = stats.copy(glaringCount = stats.glaringCount + 1)
                lastMark = ReadingpinacothecaMark.GLARING
            }
            else -> lastMark = ReadingpinacothecaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：动线顺畅度 = min(1, 画框数/120×0.5 + 顶灯排数/8×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCirculation() {
        val framePart = frames.toFloat() / FRAME_BASE * FRAME_WEIGHT
        val lightPart = lights.toFloat() / LIGHT_BASE * LIGHT_WEIGHT
        val rawCirculation = framePart + lightPart
        circulation = min(CIRC_MAX, rawCirculation.coerceIn(CIRC_MIN, CIRC_MAX))
    }

    private fun onReset(): PinacothecaState {
        frames = FRAME_MIN
        lights = LIGHT_MIN
        framesKnown = false
        glaring = false
        circulation = 0f
        rawFrames = null
        rawLights = null
        degraded = false
        stage = ReadingpinacothecaStage.Empty
        reason = null
        lastMark = ReadingpinacothecaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpinacothecaStage.Failed) {
            return
        }
        stage = when {
            !framesKnown -> ReadingpinacothecaStage.Empty
            degraded -> ReadingpinacothecaStage.Degraded
            else -> ReadingpinacothecaStage.Ready
        }
    }

    private fun reject(): PinacothecaState {
        lastMark = ReadingpinacothecaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingpinacothecaStage.Failed
        lastMark = ReadingpinacothecaMark.INVALID
    }

    private fun publish(): PinacothecaState {
        state = PinacothecaState(
            spec = PinacothecaSpec(frameCount = frames, trackLightRows = lights),
            circulation = circulation,
            glaring = glaring,
        )
        return state
    }
}

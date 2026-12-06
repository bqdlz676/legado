package io.legado.app.core.host.readingvestibulum

import io.legado.app.core.host.readingvestibulum.VestibulumSpec
import io.legado.app.core.host.readingvestibulum.VestibulumState
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumEvent
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumMark
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumStage
import io.legado.app.core.host.readingvestibulum.ReadingvestibulumStats
import kotlin.math.min

/**
 * 阅读前厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门洞 / 影壁钳制、
 * 过渡缓冲折算与穿堂风判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① doorWidthMm 钳到 [600, 3600]，越界计 clamped。
 * - ② screenCount 钳到 [0, 3]，越界计 clamped。
 * - ③ buffer = min(1, 门洞/3600×0.4 + 影壁/3×0.6)，钳到 [0, 1]。
 * - ④ screenCount == 0 时 draft = true，计 draft。
 * - ⑤ 同门洞同窗影幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / draft）/ Empty（未设门洞）/ Failed。
 */
class ReadingvestibulumHost {

    private companion object {
        /** 门洞宽度下限（毫米，判据①）。 */
        const val DOOR_MIN = 600

        /** 门洞宽度上限（毫米，判据①）。 */
        const val DOOR_MAX = 3600

        /** 门洞折算基准：3600mm 时门洞项为 1（判据③）。 */
        const val DOOR_BASE = 3600f

        /** 门洞项权重（判据③）。 */
        const val DOOR_WEIGHT = 0.4f

        /** 影壁数下限（判据②）。 */
        const val SCREEN_MIN = 0

        /** 影壁数上限（判据②）。 */
        const val SCREEN_MAX = 3

        /** 影壁折算基准：3 壁时影壁项为 1（判据③）。 */
        const val SCREEN_BASE = 3f

        /** 影壁项权重（判据③）。 */
        const val SCREEN_WEIGHT = 0.6f

        /** 缓冲下限（判据③）。 */
        const val BUFFER_MIN = 0f

        /** 缓冲上限（判据③）。 */
        const val BUFFER_MAX = 1f

        /** 穿堂风闸门：影壁数等于 0 才计入穿堂风（判据④）。 */
        const val DRAFT_GATE = 0
    }

    /** 当前阅读前厅快照（不可变，外部只读）。 */
    var state: VestibulumState = VestibulumState(
        spec = VestibulumSpec(doorWidthMm = DOOR_MIN, screenCount = SCREEN_MIN),
        buffer = 0f,
        draft = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingvestibulumStage = ReadingvestibulumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingvestibulumMark = ReadingvestibulumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingvestibulumStats = ReadingvestibulumStats.Empty
        private set

    /** 当前门洞宽度（已钳制）。 */
    private var door: Int = DOOR_MIN

    /** 当前影壁数（已钳制）。 */
    private var screens: Int = SCREEN_MIN

    /** 是否已设门洞（判据⑥ Empty 口径）。 */
    private var doorKnown: Boolean = false

    /** 是否已设影壁；未设前不触发穿堂风标记，避免空数据误报。 */
    private var screensKnown: Boolean = false

    /** 当前穿堂风标记（快照回读）。 */
    private var draft: Boolean = false

    /** 当前过渡缓冲（快照回读）。 */
    private var buffer: Float = 0f

    /** 上一条原始门洞宽度；用于判据⑤幂等比对。 */
    private var rawDoor: Int? = null

    /** 上一条原始影壁数；用于判据⑤幂等比对。 */
    private var rawScreens: Int? = null

    /** 降级置位：发生过 clamped / draft 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingvestibulumEvent): VestibulumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingvestibulumEvent.SetDoor -> onSetDoor(event.n)
            is ReadingvestibulumEvent.SetScreens -> onSetScreens(event.n)
            ReadingvestibulumEvent.Reset -> onReset()
        }
    }

    private fun onSetDoor(n: Int): VestibulumState {
        if (stage == ReadingvestibulumStage.Failed) {
            return reject()
        }
        doorKnown = true

        // 判据⑤：连续同门同窗幂等，早退不改状态，避免重复累加穿堂风 / 钳制计数。
        val idempotent = rawDoor != null && rawDoor == n && rawScreens != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestibulumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DOOR_MIN || n > DOOR_MAX
        door = n.coerceIn(DOOR_MIN, DOOR_MAX)
        rawDoor = n

        recomputeBuffer()
        // 穿堂风由影壁闸门判定：门洞事件只回读快照标记，不重复累计穿堂风计数，避免同态双计。
        draft = screensKnown && screens == DRAFT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestibulumMark.CLAMPED
            }
            draft -> {
                degraded = true
                stats = stats.copy(draftCount = stats.draftCount + 1)
                lastMark = ReadingvestibulumMark.DRAFT
            }
            else -> lastMark = ReadingvestibulumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetScreens(n: Int): VestibulumState {
        if (stage == ReadingvestibulumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设门洞时影壁上报被拒，快照保持 Empty。
        if (!doorKnown) {
            return reject()
        }

        // 判据⑤：连续同窗同门幂等，早退不改状态。
        val idempotent = rawDoor != null && rawScreens != null && rawScreens == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestibulumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SCREEN_MIN || n > SCREEN_MAX
        screens = n.coerceIn(SCREEN_MIN, SCREEN_MAX)
        rawScreens = n

        recomputeBuffer()
        draft = screens == DRAFT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestibulumMark.CLAMPED
            }
            draft -> {
                degraded = true
                stats = stats.copy(draftCount = stats.draftCount + 1)
                lastMark = ReadingvestibulumMark.DRAFT
            }
            else -> lastMark = ReadingvestibulumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：缓冲 = 门洞/3600×0.4 + 影壁/3×0.6，再钳到 [0, 1]。 */
    private fun recomputeBuffer() {
        val doorPart = door.toFloat() / DOOR_BASE * DOOR_WEIGHT
        val screenPart = screens.toFloat() / SCREEN_BASE * SCREEN_WEIGHT
        val rawBuffer = doorPart + screenPart
        buffer = min(BUFFER_MAX, rawBuffer.coerceIn(BUFFER_MIN, BUFFER_MAX))
    }

    private fun onReset(): VestibulumState {
        door = DOOR_MIN
        screens = SCREEN_MIN
        doorKnown = false
        screensKnown = false
        draft = false
        buffer = 0f
        rawDoor = null
        rawScreens = null
        degraded = false
        stage = ReadingvestibulumStage.Empty
        reason = null
        lastMark = ReadingvestibulumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingvestibulumStage.Failed) {
            return
        }
        stage = when {
            !doorKnown -> ReadingvestibulumStage.Empty
            degraded -> ReadingvestibulumStage.Degraded
            else -> ReadingvestibulumStage.Ready
        }
    }

    private fun reject(): VestibulumState {
        lastMark = ReadingvestibulumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingvestibulumStage.Failed
        lastMark = ReadingvestibulumMark.INVALID
    }

    private fun publish(): VestibulumState {
        state = VestibulumState(
            spec = VestibulumSpec(doorWidthMm = door, screenCount = screens),
            buffer = buffer,
            draft = draft,
        )
        return state
    }
}

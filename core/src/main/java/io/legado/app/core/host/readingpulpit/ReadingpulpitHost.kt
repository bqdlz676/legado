package io.legado.app.core.host.readingpulpit

import io.legado.app.core.host.readingpulpit.ReadingpulpitEvent
import io.legado.app.core.host.readingpulpit.ReadingpulpitMark
import io.legado.app.core.host.readingpulpit.ReadingpulpitStage
import io.legado.app.core.host.readingpulpit.ReadingpulpitStats
import io.legado.app.core.host.readingpulpit.PulpitSpec
import io.legado.app.core.host.readingpulpit.PulpitState
import kotlin.math.abs
import kotlin.math.min

/**
 * 讲经台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倾角 / 扶手钳制、
 * 舒适度折算与压腕判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① topTiltDeg 钳到 [0, 45]，越界计 clamped。
 * - ② railHeightMm 钳到 [600, 1200]，越界计 clamped。
 * - ③ recitalComfort = min(1, (1 − |倾角−15|/45)×0.5 + 扶手/1200×0.5)，钳到 [0, 1]。
 * - ④ railHeightMm < 750 时 wristPressed=true，计 wristPressed。
 * - ⑤ 同角同扶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / wristPressed）/ Empty（未设倾角）/ Failed。
 */
class ReadingpulpitHost {

    private companion object {
        /** 倾角下限（度，判据①）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（度，判据①）。 */
        const val TILT_MAX = 45f

        /** 倾角理想值（度，判据③：偏离 15° 越远倾角项越低）。 */
        const val TILT_IDEAL = 15f

        /** 倾角折算跨度：偏离 45° 时倾角项归一到 0（判据③）。 */
        const val TILT_SPAN = 45f

        /** 扶手高下限（毫米，判据②）。 */
        const val RAIL_MIN = 600f

        /** 扶手高上限（毫米，判据②）。 */
        const val RAIL_MAX = 1200f

        /** 扶手高折算基准：1200mm 时扶手项为 1（判据③）。 */
        const val RAIL_BASE = 1200f

        /** 舒适度下限（判据③）。 */
        const val COMFORT_MIN = 0f

        /** 舒适度上限（判据③）。 */
        const val COMFORT_MAX = 1f

        /** 倾角项权重（判据③）。 */
        const val TILT_WEIGHT = 0.5f

        /** 扶手项权重（判据③）。 */
        const val RAIL_WEIGHT = 0.5f

        /** 压腕闸门：扶手高严格小于 750mm 才判压腕（判据④）。 */
        const val WRIST_GATE = 750f
    }

    /** 当前讲经台快照（不可变，外部只读）。 */
    var state: PulpitState = PulpitState(
        spec = PulpitSpec(topTiltDeg = TILT_MIN, railHeightMm = RAIL_MIN),
        recitalComfort = 0f,
        wristPressed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpulpitStage = ReadingpulpitStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpulpitMark = ReadingpulpitMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpulpitStats = ReadingpulpitStats.Empty
        private set

    /** 当前倾角（已钳制）。 */
    private var tilt: Float = TILT_MIN

    /** 当前扶手高（已钳制）。 */
    private var rail: Float = RAIL_MIN

    /** 是否已设倾角（判据⑥ Empty 口径）。 */
    private var tiltKnown: Boolean = false

    /** 是否已设扶手高；未设前不触发压腕标记，避免空数据误报。 */
    private var railKnown: Boolean = false

    /** 当前压腕标记（快照回读）。 */
    private var wristPressed: Boolean = false

    /** 当前诵读舒适度（快照回读）。 */
    private var recitalComfort: Float = 0f

    /** 上一条原始倾角；用于判据⑤幂等比对。 */
    private var rawTilt: Float? = null

    /** 上一条原始扶手高；用于判据⑤幂等比对。 */
    private var rawRail: Float? = null

    /** 降级置位：发生过 clamped / wristPressed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpulpitEvent): PulpitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpulpitEvent.SetTilt -> onSetTilt(event.a)
            is ReadingpulpitEvent.SetRail -> onSetRail(event.h)
            ReadingpulpitEvent.Reset -> onReset()
        }
    }

    private fun onSetTilt(a: Float): PulpitState {
        if (stage == ReadingpulpitStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("台面倾角非有限值：$a")
            return state
        }
        tiltKnown = true

        // 判据⑤：连续同角同扶幂等，早退不改状态，避免重复累加压腕 / 钳制计数。
        val idempotent = rawTilt != null && rawTilt == a && rawRail != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpulpitMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < TILT_MIN || a > TILT_MAX
        tilt = a.coerceIn(TILT_MIN, TILT_MAX)
        rawTilt = a

        recomputeComfort()
        // 压腕由扶手闸门共同判定：倾角事件只回读快照标记，不重复累计压腕计数，避免同态双计。
        wristPressed = railKnown && rail < WRIST_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingpulpitMark.CLAMPED
        } else {
            lastMark = ReadingpulpitMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRail(h: Float): PulpitState {
        if (stage == ReadingpulpitStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("扶手高非有限值：$h")
            return state
        }
        // 判据⑥：未设倾角时扶手上报被拒，快照保持 Empty。
        if (!tiltKnown) {
            return reject()
        }
        railKnown = true

        // 判据⑤：连续同扶同角幂等，早退不改状态。
        val idempotent = rawTilt != null && rawRail != null && rawRail == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpulpitMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < RAIL_MIN || h > RAIL_MAX
        rail = h.coerceIn(RAIL_MIN, RAIL_MAX)
        rawRail = h

        recomputeComfort()
        wristPressed = rail < WRIST_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpulpitMark.CLAMPED
            }
            wristPressed -> {
                degraded = true
                stats = stats.copy(wristPressedCount = stats.wristPressedCount + 1)
                lastMark = ReadingpulpitMark.WRIST_PRESSED
            }
            else -> lastMark = ReadingpulpitMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：舒适度 = min(1, (1 − |倾角−15|/45)×0.5 + 扶手/1200×0.5)，再钳到 [0, 1]。 */
    private fun recomputeComfort() {
        val tiltPart = (1f - abs(tilt - TILT_IDEAL) / TILT_SPAN) * TILT_WEIGHT
        val railPart = rail / RAIL_BASE * RAIL_WEIGHT
        val rawComfort = tiltPart + railPart
        recitalComfort = min(COMFORT_MAX, rawComfort.coerceIn(COMFORT_MIN, COMFORT_MAX))
    }

    private fun onReset(): PulpitState {
        tilt = TILT_MIN
        rail = RAIL_MIN
        tiltKnown = false
        railKnown = false
        wristPressed = false
        recitalComfort = 0f
        rawTilt = null
        rawRail = null
        degraded = false
        stage = ReadingpulpitStage.Empty
        reason = null
        lastMark = ReadingpulpitMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpulpitStage.Failed) {
            return
        }
        stage = when {
            !tiltKnown -> ReadingpulpitStage.Empty
            degraded -> ReadingpulpitStage.Degraded
            else -> ReadingpulpitStage.Ready
        }
    }

    private fun reject(): PulpitState {
        lastMark = ReadingpulpitMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingpulpitStage.Failed
        lastMark = ReadingpulpitMark.INVALID
    }

    private fun publish(): PulpitState {
        state = PulpitState(
            spec = PulpitSpec(topTiltDeg = tilt, railHeightMm = rail),
            recitalComfort = recitalComfort,
            wristPressed = wristPressed,
        )
        return state
    }
}

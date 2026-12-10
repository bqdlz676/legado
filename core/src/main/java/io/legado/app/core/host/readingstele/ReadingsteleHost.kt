package io.legado.app.core.host.readingstele

import io.legado.app.core.host.readingstele.ReadingsteleEvent
import io.legado.app.core.host.readingstele.ReadingsteleMark
import io.legado.app.core.host.readingstele.ReadingsteleStage
import io.legado.app.core.host.readingstele.ReadingsteleStats
import io.legado.app.core.host.readingstele.SteleSpec
import io.legado.app.core.host.readingstele.SteleState
import kotlin.math.min

/**
 * 阅读碑座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，稳定性与托架
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① steleHeightMm 钳到 [300, 2000]，越界计 clamped。
 * - ② tiltDeg 钳到 [0, 45]，越界计 clamped。
 * - ③ stability = min(1, 1 - (steleHeightMm/2000 × tiltDeg/45))，钳到 [0, 1]。
 * - ④ stability < 0.4 时 needCradle=true，计 needCradle。
 * - ⑤ 同 height+tilt 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needCradle）/ Empty（未设碑高）/ Failed。
 */
class ReadingsteleHost {

    private companion object {
        /** 碑高下限 mm（判据①）。 */
        const val HEIGHT_MIN = 300f

        /** 碑高上限 mm（判据①）。 */
        const val HEIGHT_MAX = 2000f

        /** 倾角下限（判据②）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（判据②）。 */
        const val TILT_MAX = 45f

        /** 碑高折算基准高度（判据③）。 */
        const val HEIGHT_BASE = 2000f

        /** 倾角折算基准角度（判据③）。 */
        const val TILT_BASE = 45f

        /** 稳定性归一上限（判据③）。 */
        const val STABILITY_MAX = 1f

        /** 托架稳定性阈值（判据④）。 */
        const val CRADLE_THRESHOLD = 0.4f
    }

    /** 当前碑座快照（不可变，外部只读）。 */
    var state: SteleState = SteleState(
        spec = SteleSpec(steleHeightMm = HEIGHT_MIN, tiltDeg = TILT_MIN),
        stability = 0f,
        needCradle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingsteleStage = ReadingsteleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingsteleMark = ReadingsteleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingsteleStats = ReadingsteleStats.Empty
        private set

    /** 碑高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightKnown: Boolean = false

    /** 当前碑高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前倾角（钳制后）。 */
    private var tilt: Float = TILT_MIN

    /** 上一条原始碑高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 上一条原始倾角；用于判据⑤幂等比对。 */
    private var lastRawTilt: Float? = null

    /** 降级置位：发生过 clamped / needCradle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧需托座状态：false→true 边沿才累计，延续态不重复计数。 */
    private var wasCradle: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingsteleEvent): SteleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingsteleEvent.SetHeight -> onSetHeight(event.mm)
            is ReadingsteleEvent.SetTilt -> onSetTilt(event.deg)
            ReadingsteleEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(mm: Float): SteleState {
        if (stage == ReadingsteleStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("碑高非有限值：$mm")
            return state
        }

        val clamped = mm < HEIGHT_MIN || mm > HEIGHT_MAX
        height = mm.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightKnown = true
        val idempotent = lastRawHeight != null && lastRawTilt != null &&
            lastRawHeight == mm && lastRawTilt == tilt
        lastRawHeight = mm
        lastRawTilt = tilt

        val below = computeStability() < CRADLE_THRESHOLD - 1e-6f
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingsteleMark.CLAMPED
            }
            below && !wasCradle -> {
                degraded = true
                stats = stats.copy(needCradleCount = stats.needCradleCount + 1)
                lastMark = ReadingsteleMark.NEED_CRADLE
            }
            below -> degraded = true
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingsteleMark.IDEMPOTENT
            }
            else -> lastMark = ReadingsteleMark.PLAIN
        }
        wasCradle = below
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTilt(deg: Float): SteleState {
        if (stage == ReadingsteleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设碑高时倾角动作被拒，快照保持空态。
        if (!heightKnown) {
            return reject()
        }

        val clamped = deg < TILT_MIN || deg > TILT_MAX
        tilt = deg.coerceIn(TILT_MIN, TILT_MAX)
        val idempotent = lastRawHeight != null && lastRawTilt != null &&
            lastRawHeight == height && lastRawTilt == deg
        lastRawHeight = height
        lastRawTilt = deg

        val below = computeStability() < CRADLE_THRESHOLD - 1e-6f
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingsteleMark.CLAMPED
            }
            below && !wasCradle -> {
                degraded = true
                stats = stats.copy(needCradleCount = stats.needCradleCount + 1)
                lastMark = ReadingsteleMark.NEED_CRADLE
            }
            below -> degraded = true
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingsteleMark.IDEMPOTENT
            }
            else -> lastMark = ReadingsteleMark.PLAIN
        }
        wasCradle = below
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SteleState {
        height = HEIGHT_MIN
        tilt = TILT_MIN
        heightKnown = false
        lastRawHeight = null
        lastRawTilt = null
        wasCradle = false
        degraded = false
        stage = ReadingsteleStage.Empty
        reason = null
        lastMark = ReadingsteleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingsteleStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ReadingsteleStage.Empty
            degraded -> ReadingsteleStage.Degraded
            else -> ReadingsteleStage.Ready
        }
    }

    private fun reject(): SteleState {
        lastMark = ReadingsteleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingsteleStage.Failed
        lastMark = ReadingsteleMark.INVALID
    }

    private fun publish(): SteleState {
        val stability = computeStability()
        state = SteleState(
            spec = SteleSpec(steleHeightMm = height, tiltDeg = tilt),
            stability = stability,
            needCradle = stability < CRADLE_THRESHOLD - 1e-6f,
        )
        return state
    }

    /** 稳定性 = min(1, 1 - (碑高/2000 × 倾角/45))，钳到 [0, 1]（判据③）。 */
    private fun computeStability(): Float {
        val raw = 1f - (height / HEIGHT_BASE * tilt / TILT_BASE)
        return min(STABILITY_MAX, raw.coerceIn(0f, STABILITY_MAX))
    }
}

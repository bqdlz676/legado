package io.legado.app.core.host.readingscriptorium3

import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Mark
import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Stage
import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Stats
import io.legado.app.core.host.readingscriptorium3.Readingscriptorium3Event
import io.legado.app.core.host.readingscriptorium3.Scriptorium3Spec
import io.legado.app.core.host.readingscriptorium3.Scriptorium3State
import kotlin.math.min

/**
 * 缮写室（scriptorium3）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，案数 / 窗宽钳制与昏暗判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① desks 钳到 [2, 12]，越界计 clamped。
 * - ② windowMm 钳到 [600, 3600]，越界计 clamped。
 * - ③ clarity = min(1, 案数/12×0.4 + 窗宽/3600×0.6)，钳到 [0,1]。
 * - ④ windowMm 严格小于 1000 时 dim=true，计 dim（1000 不判）。
 * - ⑤ 同一 (desks, windowMm) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / dim）/ Empty（未设案数）/ Failed。
 * - ⑦ 未设案数时窗宽动作被拒，计 rejected。
 */
class ReadingScriptorium3Host {

    private companion object {
        /** 案数下限（判据①）。 */
        const val DESKS_MIN = 2

        /** 案数上限（判据①）。 */
        const val DESKS_MAX = 12

        /** 窗宽下限（判据②）。 */
        const val WINDOW_MIN = 600

        /** 窗宽上限（判据②）。 */
        const val WINDOW_MAX = 3600

        /** 昏暗阈值：窗宽严格小于此值判 dim（判据④）。 */
        const val DIM_BELOW = 1000

        /** 案数折合明亮感权重（判据③）。 */
        const val WEIGHT_DESKS = 0.4f

        /** 窗宽折合明亮感权重（判据③）。 */
        const val WEIGHT_WINDOW = 0.6f

        /** 案数归一满量程（判据③）。 */
        const val DESKS_FULL = 12f

        /** 窗宽归一满量程（判据③）。 */
        const val WINDOW_FULL = 3600f
    }

    /** 当前缮写室快照（不可变，外部只读）；未设案数时规格为零值。 */
    var state: Scriptorium3State = Scriptorium3State(
        spec = Scriptorium3Spec(desks = 0, windowMm = 0),
        clarity = 0f,
        dim = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingScriptorium3Stage = ReadingScriptorium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingScriptorium3Mark = ReadingScriptorium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingScriptorium3Stats = ReadingScriptorium3Stats.Empty
        private set

    /** 当前案数；null 表示未设案数（Empty）。 */
    private var desks: Int? = null

    /** 当前归一后的窗宽 mm（判据②）。 */
    private var window: Int = WINDOW_MIN

    /** 窗宽是否已设过；用于昏暗守卫与首次下发区分。 */
    private var windowSet: Boolean = false

    /** 降级置位：发生过 clamped / dim 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingscriptorium3Event): Scriptorium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingscriptorium3Event.SetDesks -> onSetDesks(event.n)
            is Readingscriptorium3Event.SetWindow -> onSetWindow(event.mm)
            Readingscriptorium3Event.Reset -> onReset()
        }
    }

    private fun onSetDesks(raw: Int): Scriptorium3State {
        if (stage == ReadingScriptorium3Stage.Failed) {
            return reject()
        }
        val stored = desks
        val clamped = raw < DESKS_MIN || raw > DESKS_MAX
        val desksClamped = raw.coerceIn(DESKS_MIN, DESKS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && desksClamped == stored && window == this.window) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingScriptorium3Mark.IDEMPOTENT
            return publish()
        }

        desks = desksClamped
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 昏暗只由窗宽决定，案数 setter 不触发 dim 计数与 DIM 标记（W586 守卫口径）。
        lastMark = if (clamped) ReadingScriptorium3Mark.CLAMPED else ReadingScriptorium3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWindow(raw: Int): Scriptorium3State {
        if (stage == ReadingScriptorium3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设案数时窗宽动作被拒，快照保持空态。
        if (desks == null) {
            return reject()
        }

        val clamped = raw < WINDOW_MIN || raw > WINDOW_MAX
        val windowClamped = raw.coerceIn(WINDOW_MIN, WINDOW_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (windowSet && windowClamped == window && desks == this.desks) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingScriptorium3Mark.IDEMPOTENT
            return publish()
        }

        window = windowClamped
        windowSet = true
        val dim = dimOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (dim) {
            degraded = true
            stats = stats.copy(dimCount = stats.dimCount + 1)
        }
        lastMark = when {
            dim -> ReadingScriptorium3Mark.DIM
            clamped -> ReadingScriptorium3Mark.CLAMPED
            else -> ReadingScriptorium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 明亮感：案数/12×0.4 + 窗宽/3600×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun clarityOf(): Float {
        val desksPart = (desks ?: 0).toFloat() / DESKS_FULL * WEIGHT_DESKS
        val windowPart = window.toFloat() / WINDOW_FULL * WEIGHT_WINDOW
        val raw = min(1f, desksPart + windowPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 昏暗：窗宽严格小于 1000；窗宽未设过守卫为 false（判据④）。 */
    private fun dimOf(): Boolean = windowSet && window < DIM_BELOW

    private fun onReset(): Scriptorium3State {
        desks = null
        window = WINDOW_MIN
        windowSet = false
        degraded = false
        stage = ReadingScriptorium3Stage.Empty
        reason = null
        lastMark = ReadingScriptorium3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingScriptorium3Stage.Failed) {
            return
        }
        stage = when {
            desks == null -> ReadingScriptorium3Stage.Empty
            degraded -> ReadingScriptorium3Stage.Degraded
            else -> ReadingScriptorium3Stage.Ready
        }
    }

    private fun reject(): Scriptorium3State {
        lastMark = ReadingScriptorium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingScriptorium3Stage.Failed
        lastMark = ReadingScriptorium3Mark.INVALID
    }

    private fun publish(): Scriptorium3State {
        state = Scriptorium3State(
            spec = Scriptorium3Spec(desks = desks ?: 0, windowMm = window),
            clarity = clarityOf(),
            dim = dimOf(),
        )
        return state
    }
}

package io.legado.app.core.host.inkbice2

import io.legado.app.core.host.inkbice2.Bice2Spec
import io.legado.app.core.host.inkbice2.Bice2State
import io.legado.app.core.host.inkbice2.Inkbice2Event
import io.legado.app.core.host.inkbice2.Inkbice2Mark
import io.legado.app.core.host.inkbice2.Inkbice2Stage
import io.legado.app.core.host.inkbice2.Inkbice2Stats

/**
 * 石绿（bice2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，石绿份 / 白比钳制与发粉判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 白比为浮点，非有限输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① blueParts 钳到 [0, 10]，越界计 clamped。
 * - ② whiteRatio 钳到 [0, 1]，非有限浮点进 Failed，计 invalid。
 * - ③ freshness = min(1, 石绿份/10×0.7 + (1−白比)×0.3)，钳到 [0,1]。
 * - ④ whiteRatio > 0.75 时 powdery=true，计 powdery（0.75 不判）。
 * - ⑤ 同一 (blueParts, whiteRatio) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / powdery）/ Empty（未设石绿份）/ Failed。
 * - ⑦ 未设石绿份时白比动作被拒，计 rejected。
 */
class Inkbice2Host {

    private companion object {
        /** 石绿份下限（判据①）。 */
        const val BLUE_MIN = 0

        /** 石绿份上限（判据①）。 */
        const val BLUE_MAX = 10

        /** 白比下限（判据②）。 */
        const val WHITE_MIN = 0f

        /** 白比上限（判据②）。 */
        const val WHITE_MAX = 1f

        /** 发粉阈值：白比严格大于此值判 powdery（判据④）。 */
        const val POWDERY_ABOVE = 0.75f

        /** 石绿份折合鲜度权重（判据③）。 */
        const val WEIGHT_BLUE = 0.7f

        /** 白比折合鲜度权重（判据③）。 */
        const val WEIGHT_WHITE = 0.3f

        /** 石绿份归一满量程（判据③）。 */
        const val BLUE_FULL = 10f
    }

    /** 当前石绿快照（不可变，外部只读）；未设石绿份时规格为零值。 */
    var state: Bice2State = Bice2State(
        spec = Bice2Spec(blueParts = BLUE_MIN, whiteRatio = WHITE_MIN),
        freshness = 0f,
        powdery = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkbice2Stage = Inkbice2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkbice2Mark = Inkbice2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkbice2Stats = Inkbice2Stats.Empty
        private set

    /** 石绿份是否已设置；未设置落 Empty（判据⑥）。 */
    private var blueSet: Boolean = false

    /** 当前归一后的石绿份。 */
    private var blue: Int = BLUE_MIN

    /** 当前归一后的白比。 */
    private var white: Float = WHITE_MIN

    /** 当前鲜度。 */
    private var freshness: Float = 0f

    /** 当前是否发粉。 */
    private var powdery: Boolean = false

    /** 降级置位：发生过 clamped / powdery 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkbice2Event): Bice2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkbice2Event.SetBlue -> onSetBlue(event.n)
            is Inkbice2Event.SetWhite -> onSetWhite(event.v)
            Inkbice2Event.Reset -> onReset()
        }
    }

    private fun onSetBlue(n: Int): Bice2State {
        if (stage == Inkbice2Stage.Failed) {
            return reject()
        }
        val clamped = n < BLUE_MIN || n > BLUE_MAX
        val blueClamped = n.coerceIn(BLUE_MIN, BLUE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (blueSet && !clamped && blueClamped == blue && white == this.white) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkbice2Mark.IDEMPOTENT
            return publish()
        }

        blue = blueClamped
        blueSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (powdery) {
            degraded = true
            stats = stats.copy(powderyCount = stats.powderyCount + 1)
        }
        lastMark = when {
            powdery -> Inkbice2Mark.POWDERY
            clamped -> Inkbice2Mark.CLAMPED
            else -> Inkbice2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWhite(v: Float): Bice2State {
        if (stage == Inkbice2Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设石绿份时白比动作被拒，快照保持空态。
        if (!blueSet) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (v.isNaN() || v.isInfinite()) {
            fail("白比含非有限浮点：$v")
            return state
        }

        val clamped = v < WHITE_MIN || v > WHITE_MAX
        val whiteClamped = v.coerceIn(WHITE_MIN, WHITE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (blueSet && !clamped && whiteClamped == white && blue == this.blue) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkbice2Mark.IDEMPOTENT
            return publish()
        }

        white = whiteClamped
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (powdery) {
            degraded = true
            stats = stats.copy(powderyCount = stats.powderyCount + 1)
        }
        lastMark = when {
            powdery -> Inkbice2Mark.POWDERY
            clamped -> Inkbice2Mark.CLAMPED
            else -> Inkbice2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 鲜度 = 石绿份/10×0.7 + (1−白比)×0.3，钳到 [0,1]；发粉 = 白比 > 0.75（判据③④）。 */
    private fun recompute() {
        val bluePart = blue.toFloat() / BLUE_FULL * WEIGHT_BLUE
        val whitePart = (1f - white) * WEIGHT_WHITE
        freshness = minOf(1f, bluePart + whitePart).coerceIn(0f, 1f)
        powdery = white > POWDERY_ABOVE
    }

    private fun onReset(): Bice2State {
        blueSet = false
        blue = BLUE_MIN
        white = WHITE_MIN
        freshness = 0f
        powdery = false
        degraded = false
        stage = Inkbice2Stage.Empty
        reason = null
        lastMark = Inkbice2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkbice2Stage.Failed) {
            return
        }
        stage = when {
            !blueSet -> Inkbice2Stage.Empty
            degraded -> Inkbice2Stage.Degraded
            else -> Inkbice2Stage.Ready
        }
    }

    private fun reject(): Bice2State {
        lastMark = Inkbice2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkbice2Stage.Failed
        lastMark = Inkbice2Mark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): Bice2State {
        state = Bice2State(
            spec = Bice2Spec(blueParts = blue, whiteRatio = white),
            freshness = freshness,
            powdery = powdery,
        )
        return state
    }
}

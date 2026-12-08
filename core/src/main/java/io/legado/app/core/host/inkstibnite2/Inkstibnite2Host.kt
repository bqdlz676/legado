package io.legado.app.core.host.inkstibnite2

import io.legado.app.core.host.inkstibnite2.Inkstibnite2Event
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Mark
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Stage
import io.legado.app.core.host.inkstibnite2.Inkstibnite2Stats
import io.legado.app.core.host.inkstibnite2.Stibnite2Spec
import io.legado.app.core.host.inkstibnite2.Stibnite2State

/**
 * 辉锑矿状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，针数 / 闪泽比钳制与发脆判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① needle 钳到 [0, 20]，越界计 clamped。
 * - ② sheenRatio 钳到 [0, 1]，越界计 clamped；NaN / Inf 落 Failed 计 INVALID。
 * - ③ glint = min(1, 针数/20×0.6 + 闪泽比×0.4)，钳到 [0,1]。
 * - ④ sheenRatio < 0.2f 时 brittle=true，计 brittle（0.2 不判）。
 * - ⑤ 同一 (needle, sheenRatio) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / brittle）/ Empty（未设针数）/ Failed。
 * - ⑦ 未设针数时闪泽比动作被拒，计 rejected。
 */
class Inkstibnite2Host {

    private companion object {
        /** 针数下限（判据①）。 */
        const val NEEDLE_MIN = 0

        /** 针数上限（判据①）。 */
        const val NEEDLE_MAX = 20

        /** 闪泽比下限（判据②）。 */
        const val SHEEN_MIN = 0f

        /** 闪泽比上限（判据②）。 */
        const val SHEEN_MAX = 1f

        /** 发脆阈值：闪泽比严格小于此值判 brittle（判据④）。 */
        const val BRITTLE_BELOW = 0.2f

        /** 针数折合闪泽权重（判据③）。 */
        const val WEIGHT_NEEDLE = 0.6f

        /** 闪泽比折合闪泽权重（判据③）。 */
        const val WEIGHT_SHEEN = 0.4f

        /** 针数归一满量程（判据③）。 */
        const val NEEDLE_FULL = 20f
    }

    /** 当前矿质快照（不可变，外部只读）；未设针数时规格为下限值。 */
    var state: Stibnite2State = Stibnite2State(
        spec = Stibnite2Spec(needle = NEEDLE_MIN, sheenRatio = SHEEN_MIN),
        glint = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkstibnite2Stage = Inkstibnite2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkstibnite2Mark = Inkstibnite2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkstibnite2Stats = Inkstibnite2Stats.Empty
        private set

    /** 针数是否已设置；未设置落 Empty（判据⑥）。 */
    private var needleSet: Boolean = false

    /** 当前归一后的针数。 */
    private var needle: Int = NEEDLE_MIN

    /** 当前归一后的闪泽比。 */
    private var sheen: Float = SHEEN_MIN

    /** 闪泽比是否已设过；用于区分首次下发与同值幂等。 */
    private var sheenSet: Boolean = false

    /** 当前闪泽度。 */
    private var glint: Float = 0f

    /** 当前是否发脆。 */
    private var brittle: Boolean = false

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkstibnite2Event): Stibnite2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkstibnite2Event.SetNeedle -> onSetNeedle(event.n)
            is Inkstibnite2Event.SetSheen -> onSetSheen(event.v)
            Inkstibnite2Event.Reset -> onReset()
        }
    }

    private fun onSetNeedle(n: Int): Stibnite2State {
        if (stage == Inkstibnite2Stage.Failed) {
            return reject()
        }
        val clamped = n < NEEDLE_MIN || n > NEEDLE_MAX
        val needleClamped = n.coerceIn(NEEDLE_MIN, NEEDLE_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (needleSet && needleClamped == needle && sheen == this.sheen) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstibnite2Mark.IDEMPOTENT
            return publish()
        }

        needle = needleClamped
        needleSet = true
        // 判据④：闪泽比未上报时不据默认零值判发脆；齐套后按 false→true 跃迁落账一次。
        val wasBrittle = brittle
        recompute()
        val brittleNow = sheenSet && sheen < BRITTLE_BELOW
        brittle = brittleNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittleNow) {
            degraded = true
            if (!wasBrittle) {
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
            }
        }
        lastMark = when {
            brittleNow -> Inkstibnite2Mark.BRITTLE
            clamped -> Inkstibnite2Mark.CLAMPED
            else -> Inkstibnite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSheen(v: Float): Stibnite2State {
        if (stage == Inkstibnite2Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设针数时闪泽比动作被拒，快照保持空态。
        if (!needleSet) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("闪泽比含非有限浮点值：$v")
            return state
        }

        val clamped = v < SHEEN_MIN || v > SHEEN_MAX
        val sheenClamped = v.coerceIn(SHEEN_MIN, SHEEN_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (sheenSet && v == sheen && needle == this.needle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstibnite2Mark.IDEMPOTENT
            return publish()
        }

        sheen = sheenClamped
        sheenSet = true
        // 判据④：只在 false→true 跃迁时落一次发脆账，重复落定事件不重复累计。
        val wasBrittle = brittle
        recompute()
        val brittleNow = sheen < BRITTLE_BELOW
        brittle = brittleNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittleNow) {
            degraded = true
            if (!wasBrittle) {
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
            }
        }
        lastMark = when {
            brittleNow -> Inkstibnite2Mark.BRITTLE
            clamped -> Inkstibnite2Mark.CLAMPED
            else -> Inkstibnite2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 闪泽 = 针数/20×0.6 + 闪泽比×0.4，钳到 [0,1]（判据③）；发脆判定在两个 setter 内按齐套守卫落账（判据④）。 */
    private fun recompute() {
        val needlePart = needle.toFloat() / NEEDLE_FULL * WEIGHT_NEEDLE
        val sheenPart = sheen * WEIGHT_SHEEN
        glint = minOf(1f, needlePart + sheenPart).coerceIn(0f, 1f)
    }

    private fun onReset(): Stibnite2State {
        needleSet = false
        needle = NEEDLE_MIN
        sheen = SHEEN_MIN
        sheenSet = false
        glint = 0f
        brittle = false
        degraded = false
        stage = Inkstibnite2Stage.Empty
        reason = null
        lastMark = Inkstibnite2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkstibnite2Stage.Failed) {
            return
        }
        stage = when {
            !needleSet -> Inkstibnite2Stage.Empty
            degraded -> Inkstibnite2Stage.Degraded
            else -> Inkstibnite2Stage.Ready
        }
    }

    private fun reject(): Stibnite2State {
        lastMark = Inkstibnite2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkstibnite2Stage.Failed
        lastMark = Inkstibnite2Mark.INVALID
    }

    private fun publish(): Stibnite2State {
        state = Stibnite2State(
            spec = Stibnite2Spec(needle = needle, sheenRatio = sheen),
            glint = glint,
            brittle = brittle,
        )
        return state
    }
}

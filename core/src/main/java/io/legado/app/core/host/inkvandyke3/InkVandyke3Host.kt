package io.legado.app.core.host.inkvandyke3

import kotlin.math.min

import io.legado.app.core.host.inkvandyke3.Inkvandyke3Event
import io.legado.app.core.host.inkvandyke3.Inkvandyke3Mark
import io.legado.app.core.host.inkvandyke3.Inkvandyke3Stage
import io.legado.app.core.host.inkvandyke3.InkVandyke3Stats
import io.legado.app.core.host.inkvandyke3.Vandyke3Spec
import io.legado.app.core.host.inkvandyke3.Vandyke3State

/**
 * 凡戴克棕状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，赭土 / 沥青比钳制与
 * 烟黑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① umber 钳到 [0, 24]，越界计 clamped。
 * - ② bitumenRatio 钳到 [0, 1]，非有限值落 Failed 计 invalid，越界计 clamped。
 * - ③ sepia = 赭土/24×0.65 + 沥青比×0.35，取 min(1) 后钳到 [0,1]。
 * - ④ bitumenRatio > 0.82 时 sooty=true，计 sooty；0.82 不判。
 * - ⑤ 同赭土 / 沥青比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 沥青比在赭土未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class InkVandyke3Host {

    private companion object {
        /** 赭土量下限（判据①）。 */
        const val UMBER_MIN = 0

        /** 赭土量上限（判据①）。 */
        const val UMBER_MAX = 24

        /** 沥青比下限（判据②）。 */
        const val BITUMEN_MIN = 0f

        /** 沥青比上限（判据②）。 */
        const val BITUMEN_MAX = 1f

        /** 烟黑阈值：沥青比严格大于此值判 sooty（判据④）。 */
        const val SOOTY_ABOVE = 0.82f

        /** 赭土折合褐调权重（判据③）。 */
        const val WEIGHT_UMBER = 0.65f

        /** 沥青折合褐调权重（判据③）。 */
        const val WEIGHT_BITUMEN = 0.35f
    }

    /** 当前褐墨快照（不可变，外部只读）；未设赭土时规格为零值。 */
    var state: Vandyke3State = Vandyke3State(
        spec = Vandyke3Spec(umber = 0, bitumenRatio = 0f),
        sepia = 0f,
        sooty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkvandyke3Stage = Inkvandyke3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkvandyke3Mark = Inkvandyke3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkVandyke3Stats = InkVandyke3Stats.Empty
        private set

    /** 当前赭土量；null 表示未设赭土（Empty）。 */
    private var umber: Int? = null

    /** 当前沥青比（判据②）。 */
    private var bitumen: Float = 0f

    /** 是否已设过赭土；未设落 Empty（判据⑥）。 */
    private var umberSet: Boolean = false

    /** 沥青比是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var bitumenSet: Boolean = false

    /** 降级置位：发生过 clamped / sooty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkvandyke3Event): Vandyke3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkvandyke3Event.SetUmber -> onSetUmber(event.n)
            is Inkvandyke3Event.SetBitumen -> onSetBitumen(event.v)
            is Inkvandyke3Event.Reset -> onReset()
        }
    }

    private fun onSetUmber(raw: Int): Vandyke3State {
        if (stage == Inkvandyke3Stage.Failed) {
            return reject()
        }
        val stored = umber
        if (umberSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkvandyke3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < UMBER_MIN || raw > UMBER_MAX
        umber = raw.coerceIn(UMBER_MIN, UMBER_MAX)
        umberSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkvandyke3Mark.CLAMPED else Inkvandyke3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBitumen(raw: Float): Vandyke3State {
        if (stage == Inkvandyke3Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("沥青比含非有限浮点值：$raw")
            return state
        }
        if (!umberSet) {
            return reject()
        }
        if (bitumenSet && raw == bitumen) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkvandyke3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        // 判据④：只在 false→true 跃迁时落一次烟黑账；旧值须在变更前取。
        val wasSooty = sootyOf()
        val clamped = raw < BITUMEN_MIN || raw > BITUMEN_MAX
        bitumen = raw.coerceIn(BITUMEN_MIN, BITUMEN_MAX)
        bitumenSet = true
        val sooty = bitumen > SOOTY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sooty) {
            degraded = true
            if (!wasSooty) {
                stats = stats.copy(sootyCount = stats.sootyCount + 1)
            }
        }
        lastMark = when {
            sooty -> Inkvandyke3Mark.SOOTY
            clamped -> Inkvandyke3Mark.CLAMPED
            else -> Inkvandyke3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Vandyke3State {
        umber = null
        bitumen = 0f
        umberSet = false
        bitumenSet = false
        degraded = false
        reason = null
        stage = Inkvandyke3Stage.Empty
        lastMark = Inkvandyke3Mark.PLAIN
        return publish()
    }

    /** 褐调：赭土/24×0.65 + 沥青比×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun sepiaOf(): Float {
        val umberPart = (umber ?: 0) / UMBER_MAX.toFloat() * WEIGHT_UMBER
        val bitumenPart = bitumen * WEIGHT_BITUMEN
        val raw = min(1f, umberPart + bitumenPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 烟黑：沥青比严格大于 0.82，且沥青比已成功设过（判据④；未设不按默认值误判）。 */
    private fun sootyOf(): Boolean = bitumenSet && bitumen > SOOTY_ABOVE

    private fun refreshStage() {
        if (stage == Inkvandyke3Stage.Failed) {
            return
        }
        stage = when {
            !umberSet -> Inkvandyke3Stage.Empty
            degraded -> Inkvandyke3Stage.Degraded
            else -> Inkvandyke3Stage.Ready
        }
    }

    private fun reject(): Vandyke3State {
        lastMark = Inkvandyke3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkvandyke3Stage.Failed
        lastMark = Inkvandyke3Mark.INVALID
    }

    private fun publish(): Vandyke3State {
        val spec = Vandyke3Spec(umber = umber ?: 0, bitumenRatio = bitumen)
        state = Vandyke3State(spec = spec, sepia = sepiaOf(), sooty = sootyOf())
        return state
    }
}

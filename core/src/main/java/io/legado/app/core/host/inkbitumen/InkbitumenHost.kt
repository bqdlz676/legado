package io.legado.app.core.host.inkbitumen

import io.legado.app.core.host.inkbitumen.BitumenSpec
import io.legado.app.core.host.inkbitumen.BitumenState
import io.legado.app.core.host.inkbitumen.InkbitumenEvent
import io.legado.app.core.host.inkbitumen.InkbitumenMark
import io.legado.app.core.host.inkbitumen.InkbitumenStage
import io.legado.app.core.host.inkbitumen.InkbitumenStats
import kotlin.math.min

/**
 * 沥青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，沥青量 / 稀释比钳制、
 * 黝黑覆盖折算与滞涩判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bitumenG 钳到 [0, 90]，越界计 clamped。
 * - ② thinnerRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ coverage = min(1, 沥青/90×0.6 + 稀释比×0.4)，钳到 [0, 1]。
 * - ④ thinnerRatio < 0.15 时 sluggish=true，计 sluggish。
 * - ⑤ 同墨同稀幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sluggish）/ Empty（未设沥青）/ Failed。
 */
class InkbitumenHost {

    private companion object {
        /** 沥青量下限（克，判据①）。 */
        const val BIT_MIN = 0f

        /** 沥青量上限（克，判据①）。 */
        const val BIT_MAX = 90f

        /** 沥青量折算基准：90g 时沥青项为 1（判据③）。 */
        const val BIT_BASE = 90f

        /** 稀释比下限（判据②）。 */
        const val THIN_MIN = 0f

        /** 稀释比上限（判据②）。 */
        const val THIN_MAX = 1f

        /** 沥青项权重（判据③）。 */
        const val BIT_WEIGHT = 0.6f

        /** 稀释比项权重（判据③）。 */
        const val THIN_WEIGHT = 0.4f

        /** 黝黑覆盖下限（判据③）。 */
        const val COV_MIN = 0f

        /** 黝黑覆盖上限（判据③）。 */
        const val COV_MAX = 1f

        /** 滞涩闸门：稀释比严格小于 0.15 才计入（判据④）。 */
        const val SLUG_GATE = 0.15f
    }

    /** 当前沥青墨快照（不可变，外部只读）。 */
    var state: BitumenState = BitumenState(
        spec = BitumenSpec(bitumenG = BIT_MIN, thinnerRatio = THIN_MIN),
        coverage = 0f,
        sluggish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbitumenStage = InkbitumenStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbitumenMark = InkbitumenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbitumenStats = InkbitumenStats.Empty
        private set

    /** 当前沥青量（已钳制）。 */
    private var bitumen: Float = BIT_MIN

    /** 当前稀释比（已钳制）。 */
    private var thinner: Float = THIN_MIN

    /** 是否已设沥青（判据⑥ Empty 口径）。 */
    private var bitumenKnown: Boolean = false

    /** 当前滞涩标记（快照回读）。 */
    private var sluggish: Boolean = false

    /** 当前黝黑覆盖（快照回读）。 */
    private var coverage: Float = 0f

    /** 上一条原始沥青量；用于判据⑤幂等比对。 */
    private var rawBitumen: Float? = null

    /** 上一条原始稀释比；用于判据⑤幂等比对。 */
    private var rawThinner: Float? = null

    /** 降级置位：发生过 clamped / sluggish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbitumenEvent): BitumenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbitumenEvent.SetBitumen -> onSetBitumen(event.g)
            is InkbitumenEvent.SetThinner -> onSetThinner(event.r)
            InkbitumenEvent.Reset -> onReset()
        }
    }

    private fun onSetBitumen(g: Float): BitumenState {
        if (stage == InkbitumenStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("沥青量非有限值：$g")
            return state
        }
        bitumenKnown = true

        // 判据⑤：连续同墨同稀幂等，早退不改状态，避免重复累加滞涩 / 钳制计数。
        val idempotent = rawBitumen != null && rawBitumen == g && rawThinner != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbitumenMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < BIT_MIN || g > BIT_MAX
        bitumen = g.coerceIn(BIT_MIN, BIT_MAX)
        rawBitumen = g

        recomputeCoverage()
        // 滞涩由稀释比闸门决定：沥青事件只回读快照标记，不重复累计滞涩计数，避免同态双计。
        sluggish = thinner < SLUG_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkbitumenMark.CLAMPED
        } else {
            lastMark = InkbitumenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetThinner(r: Float): BitumenState {
        if (stage == InkbitumenStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("稀释比非有限值：$r")
            return state
        }
        // 判据⑥：未设沥青时稀释比上报被拒，快照保持 Empty。
        if (!bitumenKnown) {
            return reject()
        }

        // 判据⑤：连续同稀同墨幂等，早退不改状态。
        val idempotent = rawBitumen != null && rawThinner != null && rawThinner == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbitumenMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < THIN_MIN || r > THIN_MAX
        thinner = r.coerceIn(THIN_MIN, THIN_MAX)
        rawThinner = r

        recomputeCoverage()
        sluggish = thinner < SLUG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbitumenMark.CLAMPED
            }
            sluggish -> {
                degraded = true
                stats = stats.copy(sluggishCount = stats.sluggishCount + 1)
                lastMark = InkbitumenMark.SLUGGISH
            }
            else -> lastMark = InkbitumenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：黝黑覆盖 = min(1, 沥青/90×0.6 + 稀释比×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCoverage() {
        val bitumenPart = bitumen / BIT_BASE * BIT_WEIGHT
        val thinnerPart = thinner * THIN_WEIGHT
        val rawCoverage = bitumenPart + thinnerPart
        coverage = min(COV_MAX, rawCoverage.coerceIn(COV_MIN, COV_MAX))
    }

    private fun onReset(): BitumenState {
        bitumen = BIT_MIN
        thinner = THIN_MIN
        bitumenKnown = false
        sluggish = false
        coverage = 0f
        rawBitumen = null
        rawThinner = null
        degraded = false
        stage = InkbitumenStage.Empty
        reason = null
        lastMark = InkbitumenMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkbitumenStage.Failed) {
            return
        }
        stage = when {
            !bitumenKnown -> InkbitumenStage.Empty
            degraded -> InkbitumenStage.Degraded
            else -> InkbitumenStage.Ready
        }
    }

    private fun reject(): BitumenState {
        lastMark = InkbitumenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkbitumenStage.Failed
        lastMark = InkbitumenMark.INVALID
    }

    private fun publish(): BitumenState {
        state = BitumenState(
            spec = BitumenSpec(bitumenG = bitumen, thinnerRatio = thinner),
            coverage = coverage,
            sluggish = sluggish,
        )
        return state
    }
}

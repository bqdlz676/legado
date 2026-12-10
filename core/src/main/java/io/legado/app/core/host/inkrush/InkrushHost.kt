package io.legado.app.core.host.inkrush

import io.legado.app.core.host.inkrush.RushSpec
import io.legado.app.core.host.inkrush.RushState
import io.legado.app.core.host.inkrush.InkrushEvent
import io.legado.app.core.host.inkrush.InkrushMark
import io.legado.app.core.host.inkrush.InkrushStage
import io.legado.app.core.host.inkrush.InkrushStats
import kotlin.math.min

/**
 * 墨蒲状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，簇数钳制、
 * 挺拙折算与倒伏判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① clumpCount 钳到 [2, 12]，越界计 clamped。
 * - ② inkMomentum 钳到 [0, 1]，越界计 clamped。
 * - ③ upright = min(1, clumpCount/12 × 0.4 + inkMomentum × 0.6)，钳到 [0,1]。
 * - ④ upright < 0.25 时 lodged=true，计 lodged。
 * - ⑤ 同簇数同墨势幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / lodged）/ Empty（未设蒲叶）/ Failed。
 */
class InkrushHost {

    private companion object {
        /** 簇数下限（判据①）。 */
        const val CLUMPS_MIN = 2

        /** 簇数上限（判据①）。 */
        const val CLUMPS_MAX = 12

        /** 墨势下限（判据②）。 */
        const val MOMENTUM_MIN = 0f

        /** 墨势上限（判据②）。 */
        const val MOMENTUM_MAX = 1f

        /** 倒伏阈值：挺拙度低于该值判倒伏（判据④）。 */
        const val LODGED = 0.25f
    }

    /** 当前蒲草快照（不可变，外部只读）。 */
    var state: RushState = RushState(
        spec = RushSpec(clumpCount = CLUMPS_MIN, inkMomentum = 0f),
        upright = 0f,
        lodged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkrushStage = InkrushStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkrushMark = InkrushMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkrushStats = InkrushStats.Empty
        private set

    /** 当前簇数（已钳制）。 */
    private var clumps: Int = CLUMPS_MIN

    /** 当前墨势（已钳制）。 */
    private var momentum: Float = 0f

    /** 是否已设蒲叶簇数（判据⑥ Empty 口径）。 */
    private var clumpsKnown: Boolean = false

    /** 墨势是否已上报；倒伏判定需两维齐套（判据④）。 */
    private var momentumSet: Boolean = false

    /** 当前倒伏标记（快照回读）。 */
    private var lodged: Boolean = false

    /** 当前挺拙度（快照回读）。 */
    private var upright: Float = 0f

    /** 上一条原始簇数；用于判据⑤幂等比对。 */
    private var rawClumps: Int? = null

    /** 上一条原始墨势；用于判据⑤幂等比对。 */
    private var rawMomentum: Float? = null

    /** 降级置位：发生过 clamped / lodged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkrushEvent): RushState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkrushEvent.SetClumps -> onSetClumps(event.n)
            is InkrushEvent.SetMomentum -> onSetMomentum(event.m)
            InkrushEvent.Reset -> onReset()
        }
    }

    private fun onSetClumps(n: Int): RushState {
        if (stage == InkrushStage.Failed) {
            return reject()
        }

        val clamped = n < CLUMPS_MIN || n > CLUMPS_MAX
        val clumpsClamped = n.coerceIn(CLUMPS_MIN, CLUMPS_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等；守卫排在钳制 / 坏标记判定之后，
        // 幂等标记不得顶掉 clamped / lodged。
        val idempotent = clumpsKnown && rawClumps != null && rawClumps == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkrushMark.IDEMPOTENT
            return publish()
        }

        clumps = clumpsClamped
        rawClumps = n
        rawMomentum = momentum
        clumpsKnown = true

        // 判据④：墨势未上报时不据默认零值提交倒伏标记；低于阈值仍先扣降级锁存，齐套后按 false→true 跃迁落账一次。
        val wasLodged = lodged
        recomputeUpright()
        val below = upright < LODGED
        val lodgedNow = momentumSet && below
        lodged = lodgedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (below) {
            degraded = true
        }
        if (lodgedNow && !wasLodged) {
            stats = stats.copy(lodgedCount = stats.lodgedCount + 1)
        }
        lastMark = when {
            clamped -> InkrushMark.CLAMPED
            lodgedNow -> InkrushMark.LODGED
            else -> InkrushMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMomentum(m: Float): RushState {
        if (stage == InkrushStage.Failed) {
            return reject()
        }
        // 判据⑥：未设蒲叶簇数时墨势上报被拒，快照保持 Empty。
        if (!clumpsKnown) {
            return reject()
        }
        if (m.isNaN() || m.isInfinite()) {
            fail("墨势非有限值：$m")
            return state
        }

        val clamped = m < MOMENTUM_MIN || m > MOMENTUM_MAX
        val momentumClamped = m.coerceIn(MOMENTUM_MIN, MOMENTUM_MAX)
        // 判据⑤：本维已设且原始入参与上一条一致才幂等；早退排在钳制 / 坏标记判定之后。
        val idempotent = momentumSet && rawMomentum != null && rawMomentum == m
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkrushMark.IDEMPOTENT
            return publish()
        }

        momentum = momentumClamped
        rawMomentum = m
        momentumSet = true

        // 判据④：只在 false→true 跃迁时落一次倒伏账，重复落定事件不重复累计。
        val wasLodged = lodged
        recomputeUpright()
        val lodgedNow = upright < LODGED
        lodged = lodgedNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (lodgedNow) {
            degraded = true
            if (!wasLodged) {
                stats = stats.copy(lodgedCount = stats.lodgedCount + 1)
            }
        }
        lastMark = when {
            clamped -> InkrushMark.CLAMPED
            lodgedNow -> InkrushMark.LODGED
            else -> InkrushMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RushState {
        clumps = CLUMPS_MIN
        momentum = 0f
        clumpsKnown = false
        momentumSet = false
        lodged = false
        upright = 0f
        rawClumps = null
        rawMomentum = null
        degraded = false
        stage = InkrushStage.Empty
        reason = null
        lastMark = InkrushMark.PLAIN
        return publish()
    }

    /** 判据③：挺拙度 = min(1, 簇数/12 × 0.4 + 墨势 × 0.6)，再钳到 [0,1]。 */
    private fun recomputeUpright() {
        val clumpPart = clumps.toFloat() / CLUMPS_MAX.toFloat() * 0.4f
        val momentumPart = momentum * 0.6f
        upright = min(1f, clumpPart + momentumPart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == InkrushStage.Failed) {
            return
        }
        stage = when {
            !clumpsKnown -> InkrushStage.Empty
            degraded -> InkrushStage.Degraded
            else -> InkrushStage.Ready
        }
    }

    private fun reject(): RushState {
        lastMark = InkrushMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkrushStage.Failed
        lastMark = InkrushMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): RushState {
        state = RushState(
            spec = RushSpec(clumpCount = clumps, inkMomentum = momentum),
            upright = upright,
            lodged = lodged,
        )
        return state
    }
}

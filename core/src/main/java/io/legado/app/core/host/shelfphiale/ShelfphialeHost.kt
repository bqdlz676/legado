package io.legado.app.core.host.shelfphiale

import io.legado.app.core.host.shelfphiale.PhialeSpec
import io.legado.app.core.host.shelfphiale.PhialeState
import io.legado.app.core.host.shelfphiale.ShelfphialeEvent
import io.legado.app.core.host.shelfphiale.ShelfphialeMark
import io.legado.app.core.host.shelfphiale.ShelfphialeStage
import io.legado.app.core.host.shelfphiale.ShelfphialeStats

/**
 * 浅盘托状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，盘径 / 盘深钳制、承托稳度折算与易滑判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① dishDiaMm 钳到 [60, 400]，越界计 clamped。
 * - ② dishDepthMm 钳到 [5, 120]，越界计 clamped。
 * - ③ grip = min(1, 盘深/盘径×3)，钳到 [0,1]。
 * - ④ 盘深/盘径 < 0.08 时 slipping = true，计 slipping。
 * - ⑤ 同一 (盘径, 盘深) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / slipping）/ Empty（未设盘径）/ Failed。
 */
class ShelfphialeHost {

    private companion object {
        /** 盘径下限 mm（判据①）。 */
        const val DIA_MIN = 60

        /** 盘径上限 mm（判据①）。 */
        const val DIA_MAX = 400

        /** 盘深下限 mm（判据②）。 */
        const val DEPTH_MIN = 5

        /** 盘深上限 mm（判据②）。 */
        const val DEPTH_MAX = 120

        /** 稳度倍率：盘深/盘径×该倍率折合 grip（判据③）。 */
        const val GRIP_MULT = 3f

        /** 稳度归一上限（判据③）。 */
        const val GRIP_MAX = 1f

        /** 易滑闸门：盘深/盘径严格小于该值判 slipping（判据④）。 */
        const val SLIP_BELOW = 0.08f
    }

    /** 当前浅盘快照（不可变，外部只读）。 */
    var state: PhialeState = PhialeState(
        spec = PhialeSpec(dishDiaMm = 0, dishDepthMm = 0),
        grip = 0f,
        slipping = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfphialeStage = ShelfphialeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfphialeMark = ShelfphialeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfphialeStats = ShelfphialeStats.Empty
        private set

    /** 盘径是否已设置；未设置落 Empty（判据⑥）。 */
    private var diaSet: Boolean = false

    /** 当前归一后的盘径（mm）。 */
    private var dia: Int = 0

    /** 当前归一后的盘深（mm）。 */
    private var depth: Int = 0

    /** 盘深是否已设置；未设置前不触发易滑判定（边界守卫）。 */
    private var depthSet: Boolean = false

    /** 当前承托稳度。 */
    private var grip: Float = 0f

    /** 当前是否易滑。 */
    private var slipping: Boolean = false

    /** 降级置位：发生过 clamped / slipping 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 易滑边沿记忆：仅 false→true 新进入易滑累计 slippingCount，延续态后续事件只回读不重复累计。 */
    private var wasSlipping: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfphialeEvent): PhialeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfphialeEvent.SetDia -> onSetDia(event.mm)
            is ShelfphialeEvent.SetDepth -> onSetDepth(event.mm)
            ShelfphialeEvent.Reset -> onReset()
        }
    }

    private fun onSetDia(mm: Int): PhialeState {
        if (stage == ShelfphialeStage.Failed) {
            return reject()
        }
        val clamped = mm < DIA_MIN || mm > DIA_MAX
        val diaClamped = mm.coerceIn(DIA_MIN, DIA_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (diaSet && dia == diaClamped && depth == this.depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfphialeMark.IDEMPOTENT
            return publish()
        }
        dia = diaClamped
        diaSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (slipping) degraded = true
        if (slipping && !wasSlipping) {
            stats = stats.copy(slippingCount = stats.slippingCount + 1)
        }
        wasSlipping = slipping
        lastMark = when {
            clamped -> ShelfphialeMark.CLAMPED
            slipping -> ShelfphialeMark.SLIPPING
            else -> ShelfphialeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): PhialeState {
        if (stage == ShelfphialeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设盘径时盘深动作被拒，快照保持空态。
        if (!diaSet) {
            return reject()
        }
        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        val depthClamped = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && depth == depthClamped && dia == this.dia) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfphialeMark.IDEMPOTENT
            return publish()
        }
        depth = depthClamped
        depthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (slipping) degraded = true
        if (slipping && !wasSlipping) {
            stats = stats.copy(slippingCount = stats.slippingCount + 1)
        }
        wasSlipping = slipping
        lastMark = when {
            clamped -> ShelfphialeMark.CLAMPED
            slipping -> ShelfphialeMark.SLIPPING
            else -> ShelfphialeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 稳度 = min(1, 盘深/盘径×3)，钳到 [0,1]；易滑 = 盘深/盘径 < 0.08（判据③④）。 */
    private fun recompute() {
        val ratio = if (diaSet) {
            depth.toFloat() / dia.toFloat()
        } else {
            0f
        }
        grip = minOf(GRIP_MAX, ratio * GRIP_MULT).coerceIn(0f, GRIP_MAX)
        slipping = diaSet && depthSet && ratio < SLIP_BELOW
    }

    private fun onReset(): PhialeState {
        diaSet = false
        dia = 0
        depth = 0
        depthSet = false
        grip = 0f
        slipping = false
        wasSlipping = false
        degraded = false
        stage = ShelfphialeStage.Empty
        reason = null
        lastMark = ShelfphialeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfphialeStage.Failed) {
            return
        }
        stage = when {
            !diaSet -> ShelfphialeStage.Empty
            degraded -> ShelfphialeStage.Degraded
            else -> ShelfphialeStage.Ready
        }
    }

    private fun reject(): PhialeState {
        lastMark = ShelfphialeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PhialeState {
        state = PhialeState(
            spec = PhialeSpec(dishDiaMm = dia, dishDepthMm = depth),
            grip = grip,
            slipping = slipping,
        )
        return state
    }
}

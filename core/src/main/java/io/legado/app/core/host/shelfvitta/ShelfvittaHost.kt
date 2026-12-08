package io.legado.app.core.host.shelfvitta

import io.legado.app.core.host.shelfvitta.ShelfvittaMark
import io.legado.app.core.host.shelfvitta.ShelfvittaStage
import io.legado.app.core.host.shelfvitta.ShelfvittaStats
import io.legado.app.core.host.shelfvitta.VittaEvent
import io.legado.app.core.host.shelfvitta.VittaSpec
import io.legado.app.core.host.shelfvitta.VittaState

/**
 * 束带状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽 / 系结数钳制与
 * 散边判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandMm 钳到 [20, 200]，越界计 clamped。
 * - ② ties 钳到 [1, 8]，越界计 clamped。
 * - ③ binding = 带宽/200×0.45 + 系结数/8×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ bandMm < 40 时 fraying=true，计 fraying（40 不判）。
 * - ⑤ 同 band / ties 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / fraying）/ Empty（未设带宽）/ Failed；ties 先于 band 判 rejected。
 */
class ShelfvittaHost {

    private companion object {
        /** 带宽下限（判据①）。 */
        const val BAND_MIN = 20

        /** 带宽上限（判据①）。 */
        const val BAND_MAX = 200

        /** 系结数下限（判据②）。 */
        const val TIES_MIN = 1

        /** 系结数上限（判据②）。 */
        const val TIES_MAX = 8

        /** 散边阈值：带宽严格小于此值判 fraying（判据④）。 */
        const val FRAYING_BELOW = 40

        /** 带宽折合牢固度权重（判据③）。 */
        const val WEIGHT_BAND = 0.45f

        /** 系结数折合牢固度权重（判据③）。 */
        const val WEIGHT_TIES = 0.55f
    }

    /** 当前束带快照（不可变，外部只读）；未设带宽时规格为零值。 */
    var state: VittaState = VittaState(
        spec = VittaSpec(bandMm = 0, ties = 0),
        binding = 0f,
        fraying = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfvittaStage = ShelfvittaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfvittaMark = ShelfvittaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfvittaStats = ShelfvittaStats.Empty
        private set

    /** 当前带宽；null 表示未设带宽（Empty）。 */
    private var band: Int? = null

    /** 当前系结数（判据②）。 */
    private var ties: Int = TIES_MIN

    /** 是否已设过带宽；未设落 Empty（判据⑥）。 */
    private var bandSet: Boolean = false

    /** 系结数是否已设过；用于区分首次下发与同值幂等。 */
    private var tiesSet: Boolean = false

    /** 降级置位：发生过 clamped / fraying 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: VittaEvent): VittaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is VittaEvent.SetBand -> onSetBand(event.mm)
            is VittaEvent.SetTies -> onSetTies(event.n)
            is VittaEvent.Reset -> onReset()
        }
    }

    private fun onSetBand(raw: Int): VittaState {
        if (stage == ShelfvittaStage.Failed) {
            return reject()
        }
        val stored = band
        if (bandSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvittaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BAND_MIN || raw > BAND_MAX
        band = raw.coerceIn(BAND_MIN, BAND_MAX)
        bandSet = true
        val fraying = (band ?: 0) < FRAYING_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (fraying) {
            degraded = true
            stats = stats.copy(frayingCount = stats.frayingCount + 1)
        }
        lastMark = when {
            fraying -> ShelfvittaMark.FRAYING
            clamped -> ShelfvittaMark.CLAMPED
            else -> ShelfvittaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTies(raw: Int): VittaState {
        if (stage == ShelfvittaStage.Failed) {
            return reject()
        }
        if (!bandSet) {
            return reject()
        }
        if (tiesSet && raw == ties) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfvittaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TIES_MIN || raw > TIES_MAX
        ties = raw.coerceIn(TIES_MIN, TIES_MAX)
        tiesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfvittaMark.CLAMPED else ShelfvittaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VittaState {
        band = null
        ties = TIES_MIN
        bandSet = false
        tiesSet = false
        degraded = false
        reason = null
        stage = ShelfvittaStage.Empty
        lastMark = ShelfvittaMark.PLAIN
        return publish()
    }

    /** 牢固度：带宽/200×0.45 + 系结数/8×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun bindingOf(): Float {
        val bandPart = (band ?: 0).toFloat() / BAND_MAX * WEIGHT_BAND
        val tiesPart = ties.toFloat() / TIES_MAX * WEIGHT_TIES
        val raw = minOf(1f, bandPart + tiesPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 散边：带宽严格小于 40（判据④）。 */
    private fun frayingOf(): Boolean = (band ?: 0) < FRAYING_BELOW

    private fun refreshStage() {
        if (stage == ShelfvittaStage.Failed) {
            return
        }
        stage = when {
            !bandSet -> ShelfvittaStage.Empty
            degraded -> ShelfvittaStage.Degraded
            else -> ShelfvittaStage.Ready
        }
    }

    private fun reject(): VittaState {
        lastMark = ShelfvittaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfvittaStage.Failed
        lastMark = ShelfvittaMark.INVALID
    }

    private fun publish(): VittaState {
        val spec = VittaSpec(bandMm = band ?: 0, ties = ties)
        state = VittaState(spec = spec, binding = bindingOf(), fraying = frayingOf())
        return state
    }
}

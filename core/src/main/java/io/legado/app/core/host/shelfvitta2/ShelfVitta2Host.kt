package io.legado.app.core.host.shelfvitta2

import io.legado.app.core.host.shelfvitta2.Shelfvitta2Event
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Mark
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Stage
import io.legado.app.core.host.shelfvitta2.ShelfVitta2Stats
import io.legado.app.core.host.shelfvitta2.Vitta2Spec
import io.legado.app.core.host.shelfvitta2.Vitta2State

/**
 * 束带饰（vitta）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，束数 / 带宽钳制与
 * 散边判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bands 钳到 [1, 7]，越界计 clamped。
 * - ② ribbonMm 钳到 [10, 70]，越界计 clamped；未设束数时 SetRibbon 拒入。
 * - ③ fillet = 束数/7×0.45 + 带宽/70×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ ribbonMm < 20mm 时 frayed=true，计 frayed（20 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / frayed）/ Empty（未设束数）/ Failed；未设束数时带宽动作被拒。
 */
class ShelfVitta2Host {

    private companion object {
        /** 束数下限（判据①）。 */
        const val BANDS_MIN = 1

        /** 束数上限（判据①）。 */
        const val BANDS_MAX = 7

        /** 带宽下限 mm（判据②）。 */
        const val RIBBON_MIN = 10

        /** 带宽上限 mm（判据②）。 */
        const val RIBBON_MAX = 70

        /** 散边阈值：带宽严格小于此值判 frayed（判据④）。 */
        const val FRAYED_BELOW = 20

        /** 束数折合匝感权重（判据③）。 */
        const val WEIGHT_BANDS = 0.45f

        /** 带宽折合匝感权重（判据③）。 */
        const val WEIGHT_RIBBON = 0.55f

        /** 束数归一分母（判据③）。 */
        const val BANDS_NORM = 7f

        /** 带宽归一分母 mm（判据③）。 */
        const val RIBBON_NORM = 70f

        /** 匝感归一上限（判据③）。 */
        const val FILLET_MAX = 1f
    }

    /** 当前束带饰快照（不可变，外部只读）；未设束数时规格为零值。 */
    var state: Vitta2State = Vitta2State(
        spec = Vitta2Spec(bands = 0, ribbonMm = 0),
        fillet = 0f,
        frayed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfVitta2Stage = ShelfVitta2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfVitta2Mark = ShelfVitta2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfVitta2Stats = ShelfVitta2Stats.Empty
        private set

    /** 当前归一后的束数。 */
    private var bands: Int = 0

    /** 束数是否已设置；未设置落 Empty（判据⑥）。 */
    private var bandsSet: Boolean = false

    /** 当前归一后的带宽 mm。 */
    private var ribbon: Int = 0

    /** 带宽是否已设置；未设置前不触发匝感折算与散边判定（边界守卫）。 */
    private var ribbonSet: Boolean = false

    /** 当前匝感折算值。 */
    private var fillet: Float = 0f

    /** 当前是否散边。 */
    private var frayed: Boolean = false

    /** 降级置位：发生过 clamped / frayed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfvitta2Event): Vitta2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfvitta2Event.SetBands -> onSetBands(event.n)
            is Shelfvitta2Event.SetRibbon -> onSetRibbon(event.mm)
            Shelfvitta2Event.Reset -> onReset()
        }
    }

    private fun onSetBands(n: Int): Vitta2State {
        if (stage == ShelfVitta2Stage.Failed) {
            return reject()
        }
        val clamped = n < BANDS_MIN || n > BANDS_MAX
        val bandsClamped = n.coerceIn(BANDS_MIN, BANDS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (bandsSet && bands == bandsClamped && ribbon == this.ribbon) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfVitta2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        bands = bandsClamped
        bandsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (frayed) {
            degraded = true
            stats = stats.copy(frayedCount = stats.frayedCount + 1)
        }
        lastMark = when {
            frayed -> ShelfVitta2Mark.FRAYED
            clamped -> ShelfVitta2Mark.CLAMPED
            else -> ShelfVitta2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRibbon(mm: Int): Vitta2State {
        if (stage == ShelfVitta2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设束数时带宽动作被拒，快照保持空态。
        if (!bandsSet) {
            return reject()
        }
        val clamped = mm < RIBBON_MIN || mm > RIBBON_MAX
        val ribbonClamped = mm.coerceIn(RIBBON_MIN, RIBBON_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (ribbonSet && ribbon == ribbonClamped && bands == this.bands) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfVitta2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        ribbon = ribbonClamped
        ribbonSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (frayed) {
            degraded = true
            stats = stats.copy(frayedCount = stats.frayedCount + 1)
        }
        lastMark = when {
            frayed -> ShelfVitta2Mark.FRAYED
            clamped -> ShelfVitta2Mark.CLAMPED
            else -> ShelfVitta2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 匝感 = min(1, 束数/7×0.45 + 带宽/70×0.55)；散边 = 带宽 < 20mm（判据③④）。 */
    private fun recompute() {
        if (!bandsSet) {
            fillet = 0f
            frayed = false
            return
        }
        // W586 教训：第二字段未设前不回读散边判定，避免拿默认值误判。
        if (!ribbonSet) {
            fillet = 0f
            frayed = false
            return
        }
        val bandsPart = bands.toFloat() / BANDS_NORM * WEIGHT_BANDS
        val ribbonPart = ribbon.toFloat() / RIBBON_NORM * WEIGHT_RIBBON
        val raw = bandsPart + ribbonPart
        fillet = minOf(FILLET_MAX, raw).coerceIn(0f, FILLET_MAX)
        frayed = ribbon < FRAYED_BELOW
    }

    private fun onReset(): Vitta2State {
        bands = 0
        bandsSet = false
        ribbon = 0
        ribbonSet = false
        fillet = 0f
        frayed = false
        degraded = false
        stage = ShelfVitta2Stage.Empty
        reason = null
        lastMark = ShelfVitta2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfVitta2Stage.Failed) {
            return
        }
        stage = when {
            !bandsSet -> ShelfVitta2Stage.Empty
            degraded -> ShelfVitta2Stage.Degraded
            else -> ShelfVitta2Stage.Ready
        }
    }

    private fun reject(): Vitta2State {
        lastMark = ShelfVitta2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfVitta2Stage.Failed
        lastMark = ShelfVitta2Mark.INVALID
    }

    private fun publish(): Vitta2State {
        state = Vitta2State(
            spec = Vitta2Spec(bands = bands, ribbonMm = ribbon),
            fillet = fillet,
            frayed = frayed,
        )
        return state
    }
}

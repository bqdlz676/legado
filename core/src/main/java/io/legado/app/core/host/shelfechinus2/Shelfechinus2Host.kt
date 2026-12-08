package io.legado.app.core.host.shelfechinus2

import io.legado.app.core.host.shelfechinus2.Echinus2Spec
import io.legado.app.core.host.shelfechinus2.Echinus2State
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Event
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Mark
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Stage
import io.legado.app.core.host.shelfechinus2.Shelfechinus2Stats

/**
 * 柱头垫状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，瓣数 / 外张量钳制与
 * 膨鼓判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lobes 钳到 [4, 20]，越界计 clamped。
 * - ② flareMm 钳到 [5, 90]，越界计 clamped。
 * - ③ cushion = min(1, 瓣数/20×0.45 + 外张量/90×0.55)，再钳到 [0,1]。
 * - ④ flareMm > 70 时 bulbous=true，计 bulbous（70 不判）。
 * - ⑤ 同瓣同张量重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / bulbous）/ Empty（未设瓣数）/ Failed。
 */
class Shelfechinus2Host {

    private companion object {
        /** 瓣数下限（判据①）。 */
        const val LOBE_MIN = 4

        /** 瓣数上限（判据①）。 */
        const val LOBE_MAX = 20

        /** 瓣数归一基准：20 瓣时瓣数项为 1（判据③）。 */
        const val LOBE_BASE = 20f

        /** 瓣数项权重（判据③）。 */
        const val LOBE_WEIGHT = 0.45f

        /** 外张量下限（判据②）。 */
        const val FLARE_MIN = 5

        /** 外张量上限（判据②）。 */
        const val FLARE_MAX = 90

        /** 外张量归一基准：90 毫米时外张量项为 1（判据③）。 */
        const val FLARE_BASE = 90f

        /** 外张量项权重（判据③）。 */
        const val FLARE_WEIGHT = 0.55f

        /** 膨鼓闸门：外张量严格大于此值判 bulbous（判据④）。 */
        const val BULBOUS_ABOVE = 70

        /** 垫鼓度下限（判据③）。 */
        const val CUSHION_MIN = 0f

        /** 垫鼓度上限（判据③）。 */
        const val CUSHION_MAX = 1f
    }

    /** 当前柱头垫快照（不可变，外部只读）；未设瓣数时规格为零值。 */
    var state: Echinus2State = Echinus2State(
        spec = Echinus2Spec(lobes = LOBE_MIN, flareMm = FLARE_MIN),
        cushion = 0f,
        bulbous = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfechinus2Stage = Shelfechinus2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfechinus2Mark = Shelfechinus2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfechinus2Stats = Shelfechinus2Stats.Empty
        private set

    /** 当前瓣数（已钳制）。 */
    private var lobes: Int = LOBE_MIN

    /** 当前外张量（已钳制）。 */
    private var flare: Int = FLARE_MIN

    /** 是否已设瓣数（判据⑥ Empty 口径）。 */
    private var lobesKnown: Boolean = false

    /** 是否已设外张量；未设前不触发膨鼓回读，避免空数据误报。 */
    private var flareKnown: Boolean = false

    /** 当前膨鼓标记（快照回读）。 */
    private var bulbous: Boolean = false

    /** 当前垫鼓度（快照回读）。 */
    private var cushion: Float = 0f

    /** 上一条原始瓣数；用于判据⑤幂等比对。 */
    private var rawLobes: Int? = null

    /** 上一条原始外张量；用于判据⑤幂等比对。 */
    private var rawFlare: Int? = null

    /** 降级置位：发生过 clamped / bulbous 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfechinus2Event): Echinus2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfechinus2Event.SetLobes -> onSetLobes(event.n)
            is Shelfechinus2Event.SetFlare -> onSetFlare(event.mm)
            Shelfechinus2Event.Reset -> onReset()
        }
    }

    private fun onSetLobes(n: Int): Echinus2State {
        if (stage == Shelfechinus2Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且瓣数未变才幂等，早退不改状态，避免重复累加钳制 / 膨鼓计数。
        val idempotent = rawLobes != null && rawLobes == n && flareKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfechinus2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LOBE_MIN || n > LOBE_MAX
        lobes = n.coerceIn(LOBE_MIN, LOBE_MAX)
        rawLobes = n
        lobesKnown = true

        recomputeCushion()
        // 判据④：次维未上报时不据默认零值判鼓胀；齐套后按 false→true 跃迁落账一次。
        val wasBulbous = bulbous
        val bulbousNow = flareKnown && flare > BULBOUS_ABOVE
        bulbous = bulbousNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfechinus2Mark.CLAMPED
            }
            bulbousNow -> {
                degraded = true
                if (!wasBulbous) {
                    stats = stats.copy(bulbousCount = stats.bulbousCount + 1)
                }
                lastMark = Shelfechinus2Mark.BULBOUS
            }
            else -> lastMark = Shelfechinus2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFlare(n: Int): Echinus2State {
        if (stage == Shelfechinus2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设瓣数时外张量上报被拒，快照保持 Empty（外张量先于瓣数判 rejected）。
        if (!lobesKnown) {
            return reject()
        }

        val idempotent = rawLobes != null && rawFlare != null && rawFlare == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfechinus2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < FLARE_MIN || n > FLARE_MAX
        flare = n.coerceIn(FLARE_MIN, FLARE_MAX)
        rawFlare = n
        flareKnown = true

        recomputeCushion()
        val wasBulbous = bulbous
        val bulbousNow = flare > BULBOUS_ABOVE
        bulbous = bulbousNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfechinus2Mark.CLAMPED
            }
            bulbousNow -> {
                degraded = true
                if (!wasBulbous) {
                    stats = stats.copy(bulbousCount = stats.bulbousCount + 1)
                }
                lastMark = Shelfechinus2Mark.BULBOUS
            }
            else -> lastMark = Shelfechinus2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：垫鼓度 = min(1, 瓣数/20×0.45 + 外张量/90×0.55)，再钳到 [0, 1]。 */
    private fun recomputeCushion() {
        val lobePart = lobes.toFloat() / LOBE_BASE * LOBE_WEIGHT
        val flarePart = flare.toFloat() / FLARE_BASE * FLARE_WEIGHT
        val rawCushion = lobePart + flarePart
        cushion = minOf(CUSHION_MAX, rawCushion.coerceIn(CUSHION_MIN, CUSHION_MAX))
    }

    private fun onReset(): Echinus2State {
        lobes = LOBE_MIN
        flare = FLARE_MIN
        lobesKnown = false
        flareKnown = false
        bulbous = false
        cushion = 0f
        rawLobes = null
        rawFlare = null
        degraded = false
        stage = Shelfechinus2Stage.Empty
        reason = null
        lastMark = Shelfechinus2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfechinus2Stage.Failed) {
            return
        }
        stage = when {
            !lobesKnown -> Shelfechinus2Stage.Empty
            degraded -> Shelfechinus2Stage.Degraded
            else -> Shelfechinus2Stage.Ready
        }
    }

    private fun reject(): Echinus2State {
        lastMark = Shelfechinus2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Shelfechinus2Stage.Failed
        lastMark = Shelfechinus2Mark.INVALID
    }

    private fun publish(): Echinus2State {
        state = Echinus2State(
            spec = Echinus2Spec(lobes = lobes, flareMm = flare),
            cushion = cushion,
            bulbous = bulbous,
        )
        return state
    }
}

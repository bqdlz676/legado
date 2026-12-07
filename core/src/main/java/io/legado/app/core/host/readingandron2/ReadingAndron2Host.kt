package io.legado.app.core.host.readingandron2

import io.legado.app.core.host.readingandron2.Andron2Spec
import io.legado.app.core.host.readingandron2.Andron2State
import io.legado.app.core.host.readingandron2.Readingandron2Event
import io.legado.app.core.host.readingandron2.Readingandron2Mark
import io.legado.app.core.host.readingandron2.Readingandron2Stage
import io.legado.app.core.host.readingandron2.ReadingAndron2Stats

/**
 * 男室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，床数 / 过道宽钳制与
 * 局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beds 钳到 [1, 6]，越界计 clamped。
 * - ② passageMm 钳到 [700, 2400]，越界计 clamped；未设床数时 SetPassage 拒入。
 * - ③ privacy = 床数/6×0.45 + 过道宽/2400×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ passageMm < 950 时 cramped=true，计 cramped（950 不判）。
 * - ⑤ 同床数 / 同过道宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设床数）/ Failed。
 */
class ReadingAndron2Host {

    private companion object {
        /** 床数下限（判据①）。 */
        const val BED_MIN = 1

        /** 床数上限（判据①）。 */
        const val BED_MAX = 6

        /** 过道宽下限毫米（判据②）。 */
        const val PASSAGE_MIN = 700

        /** 过道宽上限毫米（判据②）。 */
        const val PASSAGE_MAX = 2400

        /** 局促阈值：过道宽严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 950

        /** 床数折合私密感权重（判据③）。 */
        const val WEIGHT_BED = 0.45f

        /** 过道宽折合私密感权重（判据③）。 */
        const val WEIGHT_PASSAGE = 0.55f
    }

    /** 当前男室快照（不可变，外部只读）；未设床数时规格为零值。 */
    var state: Andron2State = Andron2State(
        spec = Andron2Spec(beds = 0, passageMm = 0),
        privacy = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingandron2Stage = Readingandron2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingandron2Mark = Readingandron2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingAndron2Stats = ReadingAndron2Stats.Empty
        private set

    /** 当前床数；null 表示未设床数（Empty）。 */
    private var beds: Int? = null

    /** 当前过道宽毫米（判据②）。 */
    private var passageMm: Int = 0

    /** 是否已设过床数；未设落 Empty（判据⑥）。 */
    private var bedsSet: Boolean = false

    /** 过道宽是否已设过；局促守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var passageSet: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingandron2Event): Andron2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingandron2Event.SetBeds -> onSetBeds(event.n)
            is Readingandron2Event.SetPassage -> onSetPassage(event.mm)
            is Readingandron2Event.Reset -> onReset()
        }
    }

    private fun onSetBeds(raw: Int): Andron2State {
        if (stage == Readingandron2Stage.Failed) {
            return reject()
        }
        val stored = beds
        if (bedsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingandron2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BED_MIN || raw > BED_MAX
        beds = raw.coerceIn(BED_MIN, BED_MAX)
        bedsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingandron2Mark.CLAMPED else Readingandron2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPassage(raw: Int): Andron2State {
        if (stage == Readingandron2Stage.Failed) {
            return reject()
        }
        // 判据②：过道宽须后于床数设置；未设床数先下发过道宽，拒入不改状态。
        if (!bedsSet) {
            return reject()
        }
        if (passageSet && raw == passageMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingandron2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PASSAGE_MIN || raw > PASSAGE_MAX
        passageMm = raw.coerceIn(PASSAGE_MIN, PASSAGE_MAX)
        passageSet = true
        val cramped = passageMm < CRAMPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> Readingandron2Mark.CRAMPED
            clamped -> Readingandron2Mark.CLAMPED
            else -> Readingandron2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Andron2State {
        beds = null
        passageMm = 0
        bedsSet = false
        passageSet = false
        degraded = false
        reason = null
        stage = Readingandron2Stage.Empty
        lastMark = Readingandron2Mark.PLAIN
        return publish()
    }

    /** 私密感：床数/6×0.45 + 过道宽/2400×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun privacyOf(): Float {
        val bedPart = (beds ?: 0).toFloat() / 6f * WEIGHT_BED
        val passagePart = passageMm.toFloat() / 2400f * WEIGHT_PASSAGE
        val raw = minOf(1f, bedPart + passagePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 局促：过道宽严格小于 950，且过道宽确已设置（判据④）。 */
    private fun crampedOf(): Boolean = passageSet && passageMm < CRAMPED_BELOW

    private fun refreshStage() {
        if (stage == Readingandron2Stage.Failed) {
            return
        }
        stage = when {
            !bedsSet -> Readingandron2Stage.Empty
            degraded -> Readingandron2Stage.Degraded
            else -> Readingandron2Stage.Ready
        }
    }

    private fun reject(): Andron2State {
        lastMark = Readingandron2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingandron2Stage.Failed
        lastMark = Readingandron2Mark.INVALID
    }

    private fun publish(): Andron2State {
        val spec = Andron2Spec(beds = beds ?: 0, passageMm = passageMm)
        state = Andron2State(spec = spec, privacy = privacyOf(), cramped = crampedOf())
        return state
    }
}

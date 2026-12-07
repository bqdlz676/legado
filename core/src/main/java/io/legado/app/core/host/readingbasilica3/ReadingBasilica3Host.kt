package io.legado.app.core.host.readingbasilica3

import io.legado.app.core.host.readingbasilica3.Basilica3Spec
import io.legado.app.core.host.readingbasilica3.Basilica3State
import io.legado.app.core.host.readingbasilica3.Readingbasilica3Event
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Mark
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Stage
import io.legado.app.core.host.readingbasilica3.ReadingBasilica3Stats

/**
 * 巴西利卡（basilica）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，后殿数 / 中殿宽钳制、
 * 行进感折算与低矮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① apses 钳到 [0, 3]，越界计 clamped。
 * - ② naveMm 钳到 [8000, 26000]，越界计 clamped；未设后殿数时 SetNave 拒入。
 * - ③ processional = 后殿/3×0.3 + 中殿宽/26000×0.7，取 min(1) 后钳到 [0,1]。
 * - ④ naveMm < 11000mm 时 low=true，计 low（11000 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / low）/ Empty（未设后殿数）/ Failed；未设后殿数时中殿宽动作被拒。
 */
class ReadingBasilica3Host {

    private companion object {
        /** 后殿数下限（判据①）。 */
        const val APSES_MIN = 0

        /** 后殿数上限（判据①）。 */
        const val APSES_MAX = 3

        /** 中殿宽下限 mm（判据②）。 */
        const val NAVE_MIN = 8000

        /** 中殿宽上限 mm（判据②）。 */
        const val NAVE_MAX = 26000

        /** 低矮闸门：中殿宽严格小于此值判 low（判据④）。 */
        const val LOW_BELOW = 11000

        /** 后殿数折合行进感权重（判据③）。 */
        const val WEIGHT_APSES = 0.3f

        /** 中殿宽折合行进感权重（判据③）。 */
        const val WEIGHT_NAVE = 0.7f

        /** 后殿数归一分母（判据③）。 */
        const val APSES_NORM = 3f

        /** 中殿宽归一分母 mm（判据③）。 */
        const val NAVE_NORM = 26000f

        /** 行进感归一上限（判据③）。 */
        const val PROCESSIONAL_MAX = 1f
    }

    /** 当前殿宇快照（不可变，外部只读）；未设后殿数时规格为零值。 */
    var state: Basilica3State = Basilica3State(
        spec = Basilica3Spec(apses = 0, naveMm = 0),
        processional = 0f,
        low = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingBasilica3Stage = ReadingBasilica3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingBasilica3Mark = ReadingBasilica3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingBasilica3Stats = ReadingBasilica3Stats.Empty
        private set

    /** 当前归一后的后殿数。 */
    private var apses: Int = 0

    /** 后殿数是否已设置；未设置落 Empty（判据⑥）。 */
    private var apsesSet: Boolean = false

    /** 当前归一后的中殿宽 mm。 */
    private var nave: Int = 0

    /** 中殿宽是否已设置；未设置前不触发行进感折算与低矮判定（边界守卫）。 */
    private var naveSet: Boolean = false

    /** 当前行进感折算值。 */
    private var processional: Float = 0f

    /** 当前是否低矮。 */
    private var low: Boolean = false

    /** 降级置位：发生过 clamped / low 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingbasilica3Event): Basilica3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingbasilica3Event.SetApses -> onSetApses(event.n)
            is Readingbasilica3Event.SetNave -> onSetNave(event.mm)
            Readingbasilica3Event.Reset -> onReset()
        }
    }

    private fun onSetApses(n: Int): Basilica3State {
        if (stage == ReadingBasilica3Stage.Failed) {
            return reject()
        }
        val clamped = n < APSES_MIN || n > APSES_MAX
        val apsesClamped = n.coerceIn(APSES_MIN, APSES_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (apsesSet && apses == apsesClamped && nave == this.nave) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingBasilica3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        apses = apsesClamped
        apsesSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (low) {
            degraded = true
            stats = stats.copy(lowCount = stats.lowCount + 1)
        }
        lastMark = when {
            low -> ReadingBasilica3Mark.LOW
            clamped -> ReadingBasilica3Mark.CLAMPED
            else -> ReadingBasilica3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetNave(mm: Int): Basilica3State {
        if (stage == ReadingBasilica3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设后殿数时中殿宽动作被拒，快照保持空态。
        if (!apsesSet) {
            return reject()
        }
        val clamped = mm < NAVE_MIN || mm > NAVE_MAX
        val naveClamped = mm.coerceIn(NAVE_MIN, NAVE_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (naveSet && nave == naveClamped && apses == this.apses) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingBasilica3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        nave = naveClamped
        naveSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (low) {
            degraded = true
            stats = stats.copy(lowCount = stats.lowCount + 1)
        }
        lastMark = when {
            low -> ReadingBasilica3Mark.LOW
            clamped -> ReadingBasilica3Mark.CLAMPED
            else -> ReadingBasilica3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 行进感 = min(1, 后殿/3×0.3 + 中殿宽/26000×0.7)；低矮 = 中殿宽 < 11000mm（判据③④）。 */
    private fun recompute() {
        if (!apsesSet) {
            processional = 0f
            low = false
            return
        }
        // W586 教训：第二字段未设前不回读低矮判定，避免拿默认值误判。
        if (!naveSet) {
            processional = 0f
            low = false
            return
        }
        val apsesPart = apses.toFloat() / APSES_NORM * WEIGHT_APSES
        val navePart = nave.toFloat() / NAVE_NORM * WEIGHT_NAVE
        val raw = apsesPart + navePart
        processional = minOf(PROCESSIONAL_MAX, raw).coerceIn(0f, PROCESSIONAL_MAX)
        low = nave < LOW_BELOW
    }

    private fun onReset(): Basilica3State {
        apses = 0
        apsesSet = false
        nave = 0
        naveSet = false
        processional = 0f
        low = false
        degraded = false
        stage = ReadingBasilica3Stage.Empty
        reason = null
        lastMark = ReadingBasilica3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingBasilica3Stage.Failed) {
            return
        }
        stage = when {
            !apsesSet -> ReadingBasilica3Stage.Empty
            degraded -> ReadingBasilica3Stage.Degraded
            else -> ReadingBasilica3Stage.Ready
        }
    }

    private fun reject(): Basilica3State {
        lastMark = ReadingBasilica3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingBasilica3Stage.Failed
        lastMark = ReadingBasilica3Mark.INVALID
    }

    private fun publish(): Basilica3State {
        state = Basilica3State(
            spec = Basilica3Spec(apses = apses, naveMm = nave),
            processional = processional,
            low = low,
        )
        return state
    }
}

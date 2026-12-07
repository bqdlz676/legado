package io.legado.app.core.host.readingbasilica2

import io.legado.app.core.host.readingbasilica2.Basilica2Spec
import io.legado.app.core.host.readingbasilica2.Basilica2State
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Event
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Mark
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Stage
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Stats

/**
 * 巴西利卡状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，殿身数 / 跨度钳制、
 * 恢宏感折算与低矮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① naves 钳到 [1, 5]，越界计 clamped。
 * - ② spanMm 钳到 [6000, 24000]，越界计 clamped。
 * - ③ grandeur = 殿身/5×0.35 + 跨度/24000×0.65，取 min(1) 后钳到 [0,1]。
 * - ④ spanMm < 9000 时 squat=true，计 squat（9000 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / squat）/ Empty（未设殿身）/ Failed；未设殿身时跨度动作被拒。
 */
class ReadingBasilica2Host {

    private companion object {
        /** 殿身数下限（判据①）。 */
        const val NAVES_MIN = 1

        /** 殿身数上限（判据①）。 */
        const val NAVES_MAX = 5

        /** 跨度下限 mm（判据②）。 */
        const val SPAN_MIN = 6000

        /** 跨度上限 mm（判据②）。 */
        const val SPAN_MAX = 24000

        /** 低矮闸门：跨度严格小于此值判 squat（判据④）。 */
        const val SQUAT_BELOW = 9000

        /** 殿身数折合恢宏感权重（判据③）。 */
        const val WEIGHT_NAVES = 0.35f

        /** 跨度折合恢宏感权重（判据③）。 */
        const val WEIGHT_SPAN = 0.65f

        /** 殿身数归一分母（判据③）。 */
        const val NAVES_NORM = 5f

        /** 跨度归一分母 mm（判据③）。 */
        const val SPAN_NORM = 24000f

        /** 恢宏感归一上限（判据③）。 */
        const val GRANDEUR_MAX = 1f
    }

    /** 当前殿宇快照（不可变，外部只读）；未设殿身时规格为零值。 */
    var state: Basilica2State = Basilica2State(
        spec = Basilica2Spec(naves = 0, spanMm = 0),
        grandeur = 0f,
        squat = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingbasilica2Stage = Readingbasilica2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingbasilica2Mark = Readingbasilica2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingbasilica2Stats = Readingbasilica2Stats.Empty
        private set

    /** 当前归一后的殿身数。 */
    private var naves: Int = 0

    /** 殿身数是否已设置；未设置落 Empty（判据⑥）。 */
    private var navesSet: Boolean = false

    /** 当前归一后的跨度 mm。 */
    private var span: Int = 0

    /** 跨度是否已设置；未设置前不触发恢宏感折算与低矮判定（边界守卫）。 */
    private var spanSet: Boolean = false

    /** 当前恢宏感折算值。 */
    private var grandeur: Float = 0f

    /** 当前是否低矮。 */
    private var squat: Boolean = false

    /** 降级置位：发生过 clamped / squat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingbasilica2Event): Basilica2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingbasilica2Event.SetNaves -> onSetNaves(event.n)
            is Readingbasilica2Event.SetSpan -> onSetSpan(event.mm)
            Readingbasilica2Event.Reset -> onReset()
        }
    }

    private fun onSetNaves(n: Int): Basilica2State {
        if (stage == Readingbasilica2Stage.Failed) {
            return reject()
        }
        val clamped = n < NAVES_MIN || n > NAVES_MAX
        val navesClamped = n.coerceIn(NAVES_MIN, NAVES_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (navesSet && naves == navesClamped && span == this.span) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingbasilica2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        naves = navesClamped
        navesSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squat) {
            degraded = true
            stats = stats.copy(squatCount = stats.squatCount + 1)
        }
        lastMark = when {
            squat -> Readingbasilica2Mark.SQUAT
            clamped -> Readingbasilica2Mark.CLAMPED
            else -> Readingbasilica2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(mm: Int): Basilica2State {
        if (stage == Readingbasilica2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设殿身时跨度动作被拒，快照保持空态。
        if (!navesSet) {
            return reject()
        }
        val clamped = mm < SPAN_MIN || mm > SPAN_MAX
        val spanClamped = mm.coerceIn(SPAN_MIN, SPAN_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (spanSet && span == spanClamped && naves == this.naves) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingbasilica2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        span = spanClamped
        spanSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squat) {
            degraded = true
            stats = stats.copy(squatCount = stats.squatCount + 1)
        }
        lastMark = when {
            squat -> Readingbasilica2Mark.SQUAT
            clamped -> Readingbasilica2Mark.CLAMPED
            else -> Readingbasilica2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 恢宏感 = min(1, 殿身/5×0.35 + 跨度/24000×0.65)；低矮 = 跨度 < 9000（判据③④）。 */
    private fun recompute() {
        if (!navesSet) {
            grandeur = 0f
            squat = false
            return
        }
        // W586 教训：第二字段未设前不回读低矮判定，避免拿默认值误判。
        if (!spanSet) {
            grandeur = 0f
            squat = false
            return
        }
        val navesPart = naves.toFloat() / NAVES_NORM * WEIGHT_NAVES
        val spanPart = span.toFloat() / SPAN_NORM * WEIGHT_SPAN
        val raw = navesPart + spanPart
        grandeur = minOf(GRANDEUR_MAX, raw).coerceIn(0f, GRANDEUR_MAX)
        squat = span < SQUAT_BELOW
    }

    private fun onReset(): Basilica2State {
        naves = 0
        navesSet = false
        span = 0
        spanSet = false
        grandeur = 0f
        squat = false
        degraded = false
        stage = Readingbasilica2Stage.Empty
        reason = null
        lastMark = Readingbasilica2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingbasilica2Stage.Failed) {
            return
        }
        stage = when {
            !navesSet -> Readingbasilica2Stage.Empty
            degraded -> Readingbasilica2Stage.Degraded
            else -> Readingbasilica2Stage.Ready
        }
    }

    private fun reject(): Basilica2State {
        lastMark = Readingbasilica2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Basilica2State {
        state = Basilica2State(
            spec = Basilica2Spec(naves = naves, spanMm = span),
            grandeur = grandeur,
            squat = squat,
        )
        return state
    }
}

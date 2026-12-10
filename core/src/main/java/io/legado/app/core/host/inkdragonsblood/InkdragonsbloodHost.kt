package io.legado.app.core.host.inkdragonsblood

import kotlin.math.min

/**
 * 龙血竭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 细度钳制与
 * 结粒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① resinPurity 钳到 [0, 1]，计 clamped。
 * - ② grinding 钳到 [0, 1]，计 clamped。
 * - ③ crimson = min(1f, resinPurity × 0.8f + grinding × 0.2f)，钳到 [0, 1]。
 * - ④ grinding < 0.2f 时 grainy=true，计 grainy。
 * - ⑤ 同纯度 + 同细度重复下发计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / grainy）/ Empty（未设树脂）/ Failed。
 */
class InkdragonsbloodHost {

    private companion object {
        /** 树脂纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 树脂纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 研乳细度下限（判据②）。 */
        const val GRIND_MIN = 0f

        /** 研乳细度上限（判据②）。 */
        const val GRIND_MAX = 1f

        /** 殷红稠度下限（判据③）。 */
        const val CRIMSON_MIN = 0f

        /** 殷红稠度上限（判据③）。 */
        const val CRIMSON_MAX = 1f

        /** 纯度权重（判据③）。 */
        const val WEIGHT_PURITY = 0.8f

        /** 细度权重（判据③）。 */
        const val WEIGHT_GRIND = 0.2f

        /** 结粒阈值：细度严格小于此值判结粒（判据④）。 */
        const val GRAINY_BELOW = 0.2f
    }

    /** 当前血竭快照（不可变，外部只读）；未设树脂时规格为零值。 */
    var state: DragonsbloodState = DragonsbloodState(
        spec = DragonsbloodSpec(resinPurity = 0f, grinding = 0f),
        crimson = CRIMSON_MIN,
        grainy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkdragonsbloodStage = InkdragonsbloodStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkdragonsbloodMark = InkdragonsbloodMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkdragonsbloodStats = InkdragonsbloodStats.Empty
        private set

    /** 当前树脂纯度；null 表示未设树脂（Empty）。 */
    private var resin: Float? = null

    /** 当前研乳细度（判据②）。 */
    private var grind: Float = 0f

    /** 是否已设过树脂；未设落 Empty（判据⑥）。 */
    private var resinSet: Boolean = false

    /** 上一次发布的有效纯度；用于幂等比对（判据⑤）。 */
    private var prevResin: Float? = null

    /** 上一次发布的有效细度；用于幂等比对（判据⑤）。 */
    private var prevGrind: Float = 0f

    /** 降级置位：发生过 clamped / grainy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkdragonsbloodEvent): DragonsbloodState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkdragonsbloodEvent.SetResin -> onSetResin(event.v)
            is InkdragonsbloodEvent.SetGrind -> onSetGrind(event.v)
            is InkdragonsbloodEvent.Reset -> onReset()
        }
    }

    private fun onSetResin(raw: Float): DragonsbloodState {
        if (stage == InkdragonsbloodStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("树脂纯度含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < PURITY_MIN || raw > PURITY_MAX
        val newResin = raw.coerceIn(PURITY_MIN, PURITY_MAX)
        val idempotent = prevResin != null && prevResin == newResin && prevGrind == grind
        resin = newResin
        resinSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevResin = newResin
        prevGrind = grind
        lastMark = if (clamped) InkdragonsbloodMark.CLAMPED else InkdragonsbloodMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGrind(raw: Float): DragonsbloodState {
        if (stage == InkdragonsbloodStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("研乳细度含非有限浮点值：$raw")
            return state
        }
        val clamped = raw < GRIND_MIN || raw > GRIND_MAX
        val newGrind = raw.coerceIn(GRIND_MIN, GRIND_MAX)
        val grainy = newGrind < GRAINY_BELOW
        val idempotent = prevResin != null && prevResin == resin && prevGrind == newGrind
        grind = newGrind
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (grainy) {
            degraded = true
            stats = stats.copy(grainyCount = stats.grainyCount + 1)
        }
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
        }
        prevResin = resin
        prevGrind = newGrind
        lastMark = when {
            grainy -> InkdragonsbloodMark.GRAINY
            clamped -> InkdragonsbloodMark.CLAMPED
            else -> InkdragonsbloodMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DragonsbloodState {
        resin = null
        grind = 0f
        resinSet = false
        prevResin = null
        prevGrind = 0f
        degraded = false
        reason = null
        stage = InkdragonsbloodStage.Empty
        lastMark = InkdragonsbloodMark.PLAIN
        return publish()
    }

    /** 殷红稠度：纯度高、细度足则色沉，钳到 [0, 1]（判据③）。 */
    private fun crimsonOf(): Float {
        val raw = (resin ?: 0f) * WEIGHT_PURITY + grind * WEIGHT_GRIND
        return min(CRIMSON_MAX, raw).coerceIn(CRIMSON_MIN, CRIMSON_MAX)
    }

    /** 结粒：研乳细度严格小于 0.2f（判据④）。 */
    private fun grainyOf(): Boolean = grind < GRAINY_BELOW

    private fun refreshStage() {
        if (stage == InkdragonsbloodStage.Failed) {
            return
        }
        stage = when {
            !resinSet -> InkdragonsbloodStage.Empty
            degraded -> InkdragonsbloodStage.Degraded
            else -> InkdragonsbloodStage.Ready
        }
    }

    private fun reject(): DragonsbloodState {
        lastMark = InkdragonsbloodMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkdragonsbloodStage.Failed
        lastMark = InkdragonsbloodMark.INVALID
    }

    private fun publish(): DragonsbloodState {
        val spec = DragonsbloodSpec(resinPurity = resin ?: 0f, grinding = grind)
        state = if (resin == null) {
            DragonsbloodState(spec = spec, crimson = CRIMSON_MIN, grainy = false)
        } else {
            DragonsbloodState(spec = spec, crimson = crimsonOf(), grainy = grainyOf())
        }
        return state
    }
}

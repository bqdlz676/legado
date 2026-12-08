package io.legado.app.core.host.readingporticus

/**
 * 柱廊状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，跨度 / 柱距钳制、间数折算与漏雨判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型，
 * 不做 IO / 日志 / 随机。
 *
 * 迁移要点（对应派单判据）：
 * - ① spanMm 钳到 [1500, 9000]，越界计 clamped。
 * - ② bayMm 钳到 [600, 4000]，越界计 clamped。
 * - ③ bays = span / bay（整数除法，至少 1）；shelter = min(1, 间数×0.18)，钳到 [0,1]。
 * - ④ bays < 3 时 leaking = true，计 leaking。
 * - ⑤ 同一 (spanMm, bayMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / leaking）/ Empty（未设跨度）/ Failed。
 */
class ReadingporticusHost {

    private companion object {
        /** 跨度下限 mm（判据①）。 */
        const val SPAN_MIN = 1500

        /** 跨度上限 mm（判据①）。 */
        const val SPAN_MAX = 9000

        /** 柱距下限 mm（判据②）。 */
        const val BAY_MIN = 600

        /** 柱距上限 mm（判据②）。 */
        const val BAY_MAX = 4000

        /** 每间遮蔽贡献（判据③）。 */
        const val BAY_SHELTER = 0.18f

        /** 遮蔽度归一上限（判据③）。 */
        const val SHELTER_MAX = 1f

        /** 漏雨闸门：间数严格小于此值即漏雨（判据④）。 */
        const val LEAKING_GATE = 3
    }

    /** 当前柱廊快照（不可变，外部只读）。 */
    var state: PorticusState = PorticusState(
        spec = PorticusSpec(spanMm = 0, bayMm = 0),
        shelter = 0f,
        leaking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingporticusStage = ReadingporticusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingporticusMark = ReadingporticusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingporticusStats = ReadingporticusStats.Empty
        private set

    /** 跨度是否已设置；未设置落 Empty（判据⑥）。 */
    private var spanSet: Boolean = false

    /** 当前归一后的跨度（mm）。 */
    private var span: Int = 0

    /** 当前归一后的柱距（mm）。 */
    private var bay: Int = 0

    /** 柱距是否已设置；未设置前不触发间数折算（边界守卫）。 */
    private var baySet: Boolean = false

    /** 当前间数（整数除法，至少 1）。 */
    private var bays: Int = 0

    /** 当前遮蔽度。 */
    private var shelter: Float = 0f

    /** 当前是否漏雨。 */
    private var leaking: Boolean = false

    /** 降级置位：发生过 clamped / leaking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingporticusEvent): PorticusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingporticusEvent.SetSpan -> onSetSpan(event.mm)
            is ReadingporticusEvent.SetBay -> onSetBay(event.mm)
            ReadingporticusEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(mm: Int): PorticusState {
        if (stage == ReadingporticusStage.Failed) {
            return reject()
        }
        val clamped = mm < SPAN_MIN || mm > SPAN_MAX
        val spanClamped = mm.coerceIn(SPAN_MIN, SPAN_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (spanSet && span == spanClamped && bay == this.bay) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingporticusMark.IDEMPOTENT
            return publish()
        }
        span = spanClamped
        spanSet = true
        val wasLeaking = leaking
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaking && !wasLeaking) {
            degraded = true
            stats = stats.copy(leakingCount = stats.leakingCount + 1)
        } else if (leaking) {
            degraded = true
        }
        lastMark = when {
            clamped -> ReadingporticusMark.CLAMPED
            leaking -> ReadingporticusMark.LEAKING
            else -> ReadingporticusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBay(mm: Int): PorticusState {
        if (stage == ReadingporticusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设跨度时柱距动作被拒，快照保持空态。
        if (!spanSet) {
            return reject()
        }
        val clamped = mm < BAY_MIN || mm > BAY_MAX
        val bayClamped = mm.coerceIn(BAY_MIN, BAY_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (baySet && bay == bayClamped && span == this.span) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingporticusMark.IDEMPOTENT
            return publish()
        }
        bay = bayClamped
        baySet = true
        val wasLeaking = leaking
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaking && !wasLeaking) {
            degraded = true
            stats = stats.copy(leakingCount = stats.leakingCount + 1)
        } else if (leaking) {
            degraded = true
        }
        lastMark = when {
            clamped -> ReadingporticusMark.CLAMPED
            leaking -> ReadingporticusMark.LEAKING
            else -> ReadingporticusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 间数 = 跨度/柱距整数除法且至少 1；遮蔽度 = min(1, 间数×0.18)；漏雨 = 间数 < 3（判据③④）。 */
    private fun recompute() {
        if (!baySet) {
            bays = 0
            shelter = 0f
            leaking = false
            return
        }
        bays = (span / bay).coerceAtLeast(1)
        val raw = bays.toFloat() * BAY_SHELTER
        shelter = raw.coerceIn(0f, SHELTER_MAX)
        leaking = bays < LEAKING_GATE
    }

    private fun onReset(): PorticusState {
        spanSet = false
        span = 0
        bay = 0
        baySet = false
        bays = 0
        shelter = 0f
        leaking = false
        degraded = false
        stage = ReadingporticusStage.Empty
        reason = null
        lastMark = ReadingporticusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingporticusStage.Failed) {
            return
        }
        stage = when {
            !spanSet -> ReadingporticusStage.Empty
            degraded -> ReadingporticusStage.Degraded
            else -> ReadingporticusStage.Ready
        }
    }

    private fun reject(): PorticusState {
        lastMark = ReadingporticusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PorticusState {
        state = PorticusState(
            spec = PorticusSpec(spanMm = span, bayMm = bay),
            shelter = shelter,
            leaking = leaking,
        )
        return state
    }
}

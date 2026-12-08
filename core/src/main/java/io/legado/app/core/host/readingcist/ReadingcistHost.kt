package io.legado.app.core.host.readingcist

import kotlin.math.min

/**
 * 石箱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，箱格与层数
 * 钳制、可达度折算与深埋判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① boxSlots 钳到 [1, 120]，越界计 clamped。
 * - ② sealLayers 钳到 [0, 8]，越界计 clamped。
 * - ③ access = min(1, 箱格/120×0.7 + (8-层数)/8×0.3)，钳到 [0, 1]。
 * - ④ 封存层数 >= 6 时 buried=true，计 buried。
 * - ⑤ 同箱格同层数重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / buried）/ Empty（未设箱格）/ Failed。
 *
 * 预留收口说明：本包两字段恒为 Int，不存在 NaN / 无穷大入口；[fail] / INVALID / Failed
 * 是对齐三包四态契约的预留分支，当前公共事件不可达。后续若接入浮点事件，须先补有限值校验再激活。
 */
class ReadingcistHost {

    private companion object {
        /** 箱格下限（判据①）。 */
        const val SLOT_MIN = 1

        /** 箱格上限（判据①）。 */
        const val SLOT_MAX = 120

        /** 层数下限（判据②）。 */
        const val SEAL_MIN = 0

        /** 层数上限（判据②）。 */
        const val SEAL_MAX = 8

        /** 箱格折算分母：满可达度对应箱格 120（判据③）。 */
        const val SLOT_BASE = 120f

        /** 封存层跨度：满跨度 8 层（判据③）。 */
        const val SEAL_SPAN = 8f

        /** 箱格权重（判据③）。 */
        const val SLOT_WEIGHT = 0.7f

        /** 层数权重（判据③）。 */
        const val SEAL_WEIGHT = 0.3f

        /** 可达度归一上限（判据③）。 */
        const val ACCESS_MAX = 1f

        /** 深埋闸门：封存层数大于等于该值判深埋（判据④，含等号）。 */
        const val BURY_GATE = 6
    }

    /** 当前石箱快照（不可变，外部只读）。 */
    var state: CistState = CistState(
        spec = CistSpec(boxSlots = SLOT_MIN, sealLayers = SEAL_MIN),
        access = 0f,
        buried = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcistStage = ReadingcistStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcistMark = ReadingcistMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcistStats = ReadingcistStats.Empty
        private set

    /** 当前箱格（已钳制）。 */
    private var slots: Int = SLOT_MIN

    /** 当前层数（已钳制）。 */
    private var seals: Int = SEAL_MIN

    /** 是否已设箱格（判据⑥ Empty 口径）。 */
    private var slotsKnown: Boolean = false

    /** 当前深埋标记（快照回读）。 */
    private var buried: Boolean = false

    /** 当前取阅可达度（快照回读）。 */
    private var access: Float = 0f

    /** 上一条原始箱格；用于判据⑤幂等比对。 */
    private var rawSlots: Int? = null

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawSeals: Int? = null

    /** 降级置位：发生过 clamped / buried 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcistEvent): CistState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcistEvent.SetSlots -> onSetSlots(event.n)
            is ReadingcistEvent.SetSeals -> onSetSeals(event.l)
            ReadingcistEvent.Reset -> onReset()
        }
    }

    private fun onSetSlots(n: Int): CistState {
        if (stage == ReadingcistStage.Failed) {
            return reject()
        }

        val clamped = n < SLOT_MIN || n > SLOT_MAX
        slots = n.coerceIn(SLOT_MIN, SLOT_MAX)
        val idempotent = rawSlots != null && rawSeals != null && rawSlots == n && rawSeals == seals
        rawSlots = n
        slotsKnown = true

        recomputeAccess()
        buried = isBuried()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcistMark.CLAMPED
            }
            buried -> {
                // 深埋归属层数维度：箱格事件只回读标记，不重复累计 buriedCount。
                degraded = true
                lastMark = ReadingcistMark.BURIED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingcistMark.IDEMPOTENT
            }
            else -> lastMark = ReadingcistMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSeals(l: Int): CistState {
        if (stage == ReadingcistStage.Failed) {
            return reject()
        }
        // 判据⑥：未设箱格时层数上报被拒，快照保持 Empty。
        if (!slotsKnown) {
            return reject()
        }

        val clamped = l < SEAL_MIN || l > SEAL_MAX
        seals = l.coerceIn(SEAL_MIN, SEAL_MAX)
        val idempotent = rawSlots != null && rawSeals != null && rawSeals == l && rawSlots == slots
        rawSeals = l

        recomputeAccess()
        buried = isBuried()
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcistMark.IDEMPOTENT
        } else {
            // 钳制归钳制、坏标记归坏标记，两条判定独立分别累计；主标记只记一个（钳制优先）。
            if (clamped) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
            }
            if (buried) {
                degraded = true
                stats = stats.copy(buriedCount = stats.buriedCount + 1)
            }
            lastMark = when {
                clamped -> ReadingcistMark.CLAMPED
                buried -> ReadingcistMark.BURIED
                else -> ReadingcistMark.PLAIN
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CistState {
        slots = SLOT_MIN
        seals = SEAL_MIN
        slotsKnown = false
        buried = false
        access = 0f
        rawSlots = null
        rawSeals = null
        degraded = false
        stage = ReadingcistStage.Empty
        reason = null
        lastMark = ReadingcistMark.PLAIN
        return publish()
    }

    /** 判据③：可达度 = min(1, 箱格/120×0.7 + (8-层数)/8×0.3)，再钳到 [0, 1]。 */
    private fun recomputeAccess() {
        val slotRatio = slots.toFloat() / SLOT_BASE
        val sealRatio = (SEAL_SPAN - seals.toFloat()) / SEAL_SPAN
        val raw = slotRatio * SLOT_WEIGHT + sealRatio * SEAL_WEIGHT
        access = min(ACCESS_MAX, raw.coerceIn(0f, ACCESS_MAX))
    }

    /** 判据④：封存层数 >= 6 判深埋；取值已钳制，不会越界。 */
    private fun isBuried(): Boolean {
        return seals >= BURY_GATE
    }

    private fun refreshStage() {
        if (stage == ReadingcistStage.Failed) {
            return
        }
        stage = when {
            !slotsKnown -> ReadingcistStage.Empty
            degraded -> ReadingcistStage.Degraded
            else -> ReadingcistStage.Ready
        }
    }

    private fun reject(): CistState {
        lastMark = ReadingcistMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcistStage.Failed
        lastMark = ReadingcistMark.INVALID
        // INVALID 收口不计入 rejectedCount；本包当前公共事件不可达，预留对齐三包契约。
    }

    private fun publish(): CistState {
        state = CistState(
            spec = CistSpec(boxSlots = slots, sealLayers = seals),
            access = access,
            buried = buried,
        )
        return state
    }
}

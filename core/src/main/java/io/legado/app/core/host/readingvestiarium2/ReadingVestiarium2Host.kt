package io.legado.app.core.host.readingvestiarium2

import io.legado.app.core.host.readingvestiarium2.Readingvestiarium2Event
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Mark
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Stage
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Stats
import io.legado.app.core.host.readingvestiarium2.Vestiarium2Spec
import io.legado.app.core.host.readingvestiarium2.Vestiarium2State

/**
 * 衣帽间（vestiarium）状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挂钩 / 长凳钳制与
 * 拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pegs 钳到 [4, 24]，越界计 clamped。
 * - ② benchMm 钳到 [400, 2200]，越界计 clamped；未设挂钩数时 SetBench 拒入。
 * - ③ wardrobe = 挂钩/24×0.45 + 长凳宽/2200×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ benchMm < 700mm 时 cluttered=true，计 cluttered（700 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cluttered）/ Empty（未设挂钩数）/ Failed；未设挂钩数时长凳动作被拒。
 */
class ReadingVestiarium2Host {

    private companion object {
        /** 挂钩数下限（判据①）。 */
        const val PEGS_MIN = 4

        /** 挂钩数上限（判据①）。 */
        const val PEGS_MAX = 24

        /** 长凳宽下限 mm（判据②）。 */
        const val BENCH_MIN = 400

        /** 长凳宽上限 mm（判据②）。 */
        const val BENCH_MAX = 2200

        /** 拥挤阈值：长凳宽严格小于此值判 cluttered（判据④）。 */
        const val CLUTTER_BELOW = 700

        /** 挂钩折合收纳感权重（判据③）。 */
        const val WEIGHT_PEGS = 0.45f

        /** 长凳宽折合收纳感权重（判据③）。 */
        const val WEIGHT_BENCH = 0.55f

        /** 挂钩归一分母（判据③）。 */
        const val PEGS_NORM = 24f

        /** 长凳宽归一分母 mm（判据③）。 */
        const val BENCH_NORM = 2200f

        /** 收纳感归一上限（判据③）。 */
        const val WARDROBE_MAX = 1f
    }

    /** 当前衣帽间快照（不可变，外部只读）；未设挂钩数时规格为零值。 */
    var state: Vestiarium2State = Vestiarium2State(
        spec = Vestiarium2Spec(pegs = 0, benchMm = 0),
        wardrobe = 0f,
        cluttered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingVestiarium2Stage = ReadingVestiarium2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingVestiarium2Mark = ReadingVestiarium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingVestiarium2Stats = ReadingVestiarium2Stats.Empty
        private set

    /** 当前归一后的挂钩数。 */
    private var pegs: Int = 0

    /** 挂钩数是否已设置；未设置落 Empty（判据⑥）。 */
    private var pegsSet: Boolean = false

    /** 当前归一后的长凳宽 mm。 */
    private var bench: Int = 0

    /** 长凳宽是否已设置；未设置前不触发收纳感折算与拥挤判定（边界守卫）。 */
    private var benchSet: Boolean = false

    /** 当前收纳感折算值。 */
    private var wardrobe: Float = 0f

    /** 当前是否拥挤。 */
    private var cluttered: Boolean = false

    /** 降级置位：发生过 clamped / cluttered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingvestiarium2Event): Vestiarium2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingvestiarium2Event.SetPegs -> onSetPegs(event.n)
            is Readingvestiarium2Event.SetBench -> onSetBench(event.mm)
            Readingvestiarium2Event.Reset -> onReset()
        }
    }

    private fun onSetPegs(n: Int): Vestiarium2State {
        if (stage == ReadingVestiarium2Stage.Failed) {
            return reject()
        }
        val clamped = n < PEGS_MIN || n > PEGS_MAX
        val pegsClamped = n.coerceIn(PEGS_MIN, PEGS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (pegsSet && pegs == pegsClamped && bench == this.bench) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingVestiarium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        pegs = pegsClamped
        pegsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cluttered) {
            degraded = true
            stats = stats.copy(clutteredCount = stats.clutteredCount + 1)
        }
        lastMark = when {
            cluttered -> ReadingVestiarium2Mark.CLUTTERED
            clamped -> ReadingVestiarium2Mark.CLAMPED
            else -> ReadingVestiarium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBench(mm: Int): Vestiarium2State {
        if (stage == ReadingVestiarium2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设挂钩数时长凳动作被拒，快照保持空态。
        if (!pegsSet) {
            return reject()
        }
        val clamped = mm < BENCH_MIN || mm > BENCH_MAX
        val benchClamped = mm.coerceIn(BENCH_MIN, BENCH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (benchSet && bench == benchClamped && pegs == this.pegs) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingVestiarium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        bench = benchClamped
        benchSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cluttered) {
            degraded = true
            stats = stats.copy(clutteredCount = stats.clutteredCount + 1)
        }
        lastMark = when {
            cluttered -> ReadingVestiarium2Mark.CLUTTERED
            clamped -> ReadingVestiarium2Mark.CLAMPED
            else -> ReadingVestiarium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 收纳感 = min(1, 挂钩/24×0.45 + 长凳宽/2200×0.55)；拥挤 = 长凳宽 < 700mm（判据③④）。 */
    private fun recompute() {
        if (!pegsSet) {
            wardrobe = 0f
            cluttered = false
            return
        }
        // W586 教训：第二字段未设前不回读拥挤判定，避免拿默认值误判。
        if (!benchSet) {
            wardrobe = 0f
            cluttered = false
            return
        }
        val pegsPart = pegs.toFloat() / PEGS_NORM * WEIGHT_PEGS
        val benchPart = bench.toFloat() / BENCH_NORM * WEIGHT_BENCH
        val raw = pegsPart + benchPart
        wardrobe = minOf(WARDROBE_MAX, raw).coerceIn(0f, WARDROBE_MAX)
        cluttered = bench < CLUTTER_BELOW
    }

    private fun onReset(): Vestiarium2State {
        pegs = 0
        pegsSet = false
        bench = 0
        benchSet = false
        wardrobe = 0f
        cluttered = false
        degraded = false
        stage = ReadingVestiarium2Stage.Empty
        reason = null
        lastMark = ReadingVestiarium2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingVestiarium2Stage.Failed) {
            return
        }
        stage = when {
            !pegsSet -> ReadingVestiarium2Stage.Empty
            degraded -> ReadingVestiarium2Stage.Degraded
            else -> ReadingVestiarium2Stage.Ready
        }
    }

    private fun reject(): Vestiarium2State {
        lastMark = ReadingVestiarium2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /**
     * Failed 收口（预留）：本包两字段恒为 Int，不存在 NaN / 无穷大入口，当前公共事件不可达；
     * 后续若接入浮点事件，须先补有限值校验再激活本分支。
     */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingVestiarium2Stage.Failed
        lastMark = ReadingVestiarium2Mark.INVALID
    }

    private fun publish(): Vestiarium2State {
        state = Vestiarium2State(
            spec = Vestiarium2Spec(pegs = pegs, benchMm = bench),
            wardrobe = wardrobe,
            cluttered = cluttered,
        )
        return state
    }
}

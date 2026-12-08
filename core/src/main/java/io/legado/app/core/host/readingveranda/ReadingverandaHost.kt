package io.legado.app.core.host.readingveranda

import io.legado.app.core.host.readingveranda.ReadingverandaEvent
import io.legado.app.core.host.readingveranda.ReadingverandaMark
import io.legado.app.core.host.readingveranda.ReadingverandaStage
import io.legado.app.core.host.readingveranda.ReadingverandaStats
import io.legado.app.core.host.readingveranda.VerandaSpec
import io.legado.app.core.host.readingveranda.VerandaState
import kotlin.math.min

/**
 * 阅读游廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挡风度折算与
 * 避风判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① verandaDepthDp 钳到 [400,1600] dp，越界计 clamped。
 * - ② railHeightDp 钳到 [80,400] dp，越界计 clamped。
 * - ③ breezeBlock = min(1, 栏杆高 / 廊深 × 1.2)，钳到 [0,1]。
 * - ④ breezeBlock > 0.6 时 sheltered = true，计 sheltered。
 * - ⑤ 同一 (verandaDepthDp, railHeightDp) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / sheltered）/ Empty（未设廊深）/ Failed。
 */
class ReadingverandaHost {

    private companion object {
        /** 廊深下限（dp，判据①）。 */
        const val DEPTH_MIN = 400f

        /** 廊深上限（dp，判据①）。 */
        const val DEPTH_MAX = 1600f

        /** 栏杆高下限（dp，判据②）。 */
        const val RAIL_MIN = 80f

        /** 栏杆高上限（dp，判据②）。 */
        const val RAIL_MAX = 400f

        /** 挡风度放大系数（判据③）。 */
        const val BLOCK_FACTOR = 1.2f

        /** 挡风度下限（判据③）。 */
        const val BLOCK_MIN = 0f

        /** 挡风度上限（判据③）。 */
        const val BLOCK_MAX = 1f

        /** 避风触发挡风度阈值（判据④）。 */
        const val SHELTER_THRESHOLD = 0.6f
    }

    /** 当前阅读游廊快照（不可变，外部只读）。 */
    var state: VerandaState = VerandaState(
        spec = VerandaSpec(verandaDepthDp = 0f, railHeightDp = 0f),
        breezeBlock = 0f,
        sheltered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingverandaStage = ReadingverandaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingverandaMark = ReadingverandaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingverandaStats = ReadingverandaStats.Empty
        private set

    /** 廊深是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 当前归一后的廊深（dp）。 */
    private var verandaDepthDp: Float = 0f

    /** 当前归一后的栏杆高（dp）。 */
    private var railHeightDp: Float = 0f

    /** 当前挡风度。 */
    private var breezeBlock: Float = 0f

    /** 当前是否足以避风。 */
    private var sheltered: Boolean = false

    /** 降级置位：发生过 clamped / sheltered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingverandaEvent): VerandaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingverandaEvent.SetDepth -> onSetDepth(event.d)
            is ReadingverandaEvent.SetRail -> onSetRail(event.h)
            ReadingverandaEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): VerandaState {
        if (stage == ReadingverandaStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("廊深含非有限浮点：$d")
            return state
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        val depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (depthSet && depth == verandaDepthDp && railHeightDp == this.railHeightDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingverandaMark.IDEMPOTENT
            return publish()
        }

        verandaDepthDp = depth
        depthSet = true
        recompute()
        sheltered = settleShelter()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ReadingverandaMark.CLAMPED
            sheltered -> ReadingverandaMark.SHELTERED
            else -> ReadingverandaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRail(h: Float): VerandaState {
        if (stage == ReadingverandaStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("栏杆高含非有限浮点：$h")
            return state
        }

        val clamped = h < RAIL_MIN || h > RAIL_MAX
        val rail = h.coerceIn(RAIL_MIN, RAIL_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && rail == railHeightDp && verandaDepthDp == this.verandaDepthDp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingverandaMark.IDEMPOTENT
            return publish()
        }

        railHeightDp = rail
        recompute()
        sheltered = settleShelter()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ReadingverandaMark.CLAMPED
            sheltered -> ReadingverandaMark.SHELTERED
            else -> ReadingverandaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 挡风度 = 栏杆高 / 廊深 × 1.2（钳到 [0,1]）；避风 = 挡风度 > 0.6（判据③④）。廊深钳后 ≥400，分母不为 0。 */
    private fun recompute() {
        val raw = railHeightDp / verandaDepthDp * BLOCK_FACTOR
        breezeBlock = min(BLOCK_MAX, raw.coerceIn(BLOCK_MIN, BLOCK_MAX))
        sheltered = breezeBlock > SHELTER_THRESHOLD
    }

    /** 避风为栏杆/廊深合取状态，边沿触发：仅 false→true 跃迁计一次，两入口共用；同一条记录多次合法提交最多 +1。 */
    private fun settleShelter(): Boolean {
        val next = breezeBlock > SHELTER_THRESHOLD
        if (next && !state.sheltered) {
            degraded = true
            stats = stats.copy(shelteredCount = stats.shelteredCount + 1)
        }
        return next
    }

    private fun onReset(): VerandaState {
        depthSet = false
        verandaDepthDp = 0f
        railHeightDp = 0f
        breezeBlock = 0f
        sheltered = false
        degraded = false
        stage = ReadingverandaStage.Empty
        reason = null
        lastMark = ReadingverandaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingverandaStage.Failed) {
            return
        }
        stage = when {
            !depthSet -> ReadingverandaStage.Empty
            degraded -> ReadingverandaStage.Degraded
            else -> ReadingverandaStage.Ready
        }
    }

    private fun reject(): VerandaState {
        lastMark = ReadingverandaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingverandaStage.Failed
        lastMark = ReadingverandaMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): VerandaState {
        state = VerandaState(
            spec = VerandaSpec(verandaDepthDp = verandaDepthDp, railHeightDp = railHeightDp),
            breezeBlock = breezeBlock,
            sheltered = sheltered,
        )
        return state
    }
}

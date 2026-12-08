package io.legado.app.core.host.inkrock

import io.legado.app.core.host.inkrock.InkrockEvent
import io.legado.app.core.host.inkrock.InkrockMark
import io.legado.app.core.host.inkrock.InkrockStage
import io.legado.app.core.host.inkrock.InkrockStats
import io.legado.app.core.host.inkrock.RockSpec
import io.legado.app.core.host.inkrock.RockState
import kotlin.math.min

/**
 * 墨石状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，骨力度与糊团
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① edgeCount 钳到 [3, 15]，越界计 clamped。
 * - ② inkAccumulation 钳到 [0, 1]，越界计 clamped。
 * - ③ bone = min(1, 棱数/15 × 0.6 + (1 − 墨积) × 0.4)，钳到 [0, 1]。
 * - ④ bone < 0.3 时 blob=true，计 blob。
 * - ⑤ 同 edges+accumulation 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / blob）/ Empty（未设石棱）/ Failed。
 */
class InkrockHost {

    private companion object {
        /** 石棱数下限（判据①）。 */
        const val EDGE_MIN = 3

        /** 石棱数上限（判据①）。 */
        const val EDGE_MAX = 15

        /** 墨积下限（判据②）。 */
        const val INK_MIN = 0f

        /** 墨积上限（判据②）。 */
        const val INK_MAX = 1f

        /** 骨力归一上限（判据③）。 */
        const val BONE_MAX = 1f

        /** 糊团骨力阈值（判据④，严格小于）。 */
        const val BLOB_THRESHOLD = 0.3f
    }

    /** 当前墨石快照（不可变，外部只读）。 */
    var state: RockState = RockState(
        spec = RockSpec(edgeCount = EDGE_MIN, inkAccumulation = INK_MIN),
        bone = 0f,
        blob = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkrockStage = InkrockStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkrockMark = InkrockMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkrockStats = InkrockStats.Empty
        private set

    /** 石棱数是否已设置；未设置落 Empty（判据⑥）。 */
    private var edgesSet: Boolean = false

    /** 当前石棱数（钳制后）。 */
    private var edges: Int = EDGE_MIN

    /** 当前墨积（钳制后）。 */
    private var ink: Float = INK_MIN

    /** 上一条原始石棱数；用于判据⑤幂等比对。 */
    private var lastRawEdges: Int? = null

    /** 上一条原始墨积；用于判据⑤幂等比对。 */
    private var lastRawInk: Float? = null

    /** 当前是否成块（快照回读）。 */
    private var blob: Boolean = false

    /** 上一帧成块状态：用于 false→true 边沿触发，避免同一记录被两个 setter 重复计次。 */
    private var wasBlob: Boolean = false

    /** 降级置位：发生过 clamped / blob 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkrockEvent): RockState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkrockEvent.SetEdges -> onSetEdges(event.n)
            is InkrockEvent.SetAccumulation -> onSetAccumulation(event.a)
            InkrockEvent.Reset -> onReset()
        }
    }

    private fun onSetEdges(n: Int): RockState {
        if (stage == InkrockStage.Failed) {
            return reject()
        }

        val clamped = n < EDGE_MIN || n > EDGE_MAX
        edges = n.coerceIn(EDGE_MIN, EDGE_MAX)
        edgesSet = true
        val idempotent = lastRawEdges != null && lastRawInk != null &&
            lastRawEdges == n && lastRawInk == ink
        lastRawEdges = n
        lastRawInk = ink
        evaluateBlob()

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkrockMark.CLAMPED
            }
            blob -> {
                lastMark = InkrockMark.BLOB
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkrockMark.IDEMPOTENT
            }
            else -> lastMark = InkrockMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAccumulation(a: Float): RockState {
        if (stage == InkrockStage.Failed) {
            return reject()
        }
        // 判据⑥：未设石棱时墨积动作被拒，快照保持空态。
        if (!edgesSet) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("墨积非有限值：$a")
            return state
        }

        val clamped = a < INK_MIN || a > INK_MAX
        ink = a.coerceIn(INK_MIN, INK_MAX)
        val idempotent = lastRawEdges != null && lastRawInk != null &&
            lastRawEdges == edges && lastRawInk == a
        lastRawEdges = edges
        lastRawInk = a
        evaluateBlob()

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkrockMark.CLAMPED
            }
            blob -> {
                lastMark = InkrockMark.BLOB
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkrockMark.IDEMPOTENT
            }
            else -> lastMark = InkrockMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RockState {
        edges = EDGE_MIN
        ink = INK_MIN
        edgesSet = false
        lastRawEdges = null
        lastRawInk = null
        blob = false
        wasBlob = false
        degraded = false
        stage = InkrockStage.Empty
        reason = null
        lastMark = InkrockMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkrockStage.Failed) {
            return
        }
        stage = when {
            !edgesSet -> InkrockStage.Empty
            degraded -> InkrockStage.Degraded
            else -> InkrockStage.Ready
        }
    }

    private fun reject(): RockState {
        lastMark = InkrockMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkrockStage.Failed
        lastMark = InkrockMark.INVALID
    }

    private fun publish(): RockState {
        val bone = computeBone()
        state = RockState(
            spec = RockSpec(edgeCount = edges, inkAccumulation = ink),
            bone = bone,
            blob = blob,
        )
        return state
    }

    /** 骨力 = min(1, 棱数/15×0.6 + (1 − 墨积)×0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeBone(): Float {
        val edgeTerm = edges.toFloat() / EDGE_MAX.toFloat() * 0.6f
        val inkTerm = (1f - ink) * 0.4f
        return min(BONE_MAX, (edgeTerm + inkTerm).coerceIn(0f, BONE_MAX))
    }

    /** 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。 */
    private fun evaluateBlob() {
        val nextBlob = computeBone() < BLOB_THRESHOLD
        if (nextBlob && !wasBlob) {
            degraded = true
            stats = stats.copy(blobCount = stats.blobCount + 1)
        }
        wasBlob = nextBlob
        blob = nextBlob
    }
}

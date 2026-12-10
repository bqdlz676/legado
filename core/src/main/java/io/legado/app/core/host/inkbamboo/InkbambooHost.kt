package io.legado.app.core.host.inkbamboo

import io.legado.app.core.host.inkbamboo.BambooSpec
import io.legado.app.core.host.inkbamboo.BambooState
import io.legado.app.core.host.inkbamboo.InkbambooEvent
import io.legado.app.core.host.inkbamboo.InkbambooMark
import io.legado.app.core.host.inkbamboo.InkbambooStage
import io.legado.app.core.host.inkbamboo.InkbambooStats

/**
 * 画中墨竹状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，竹节 / 墨色钳制
 * 与过满判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① nodeCount 钳到 [0, 120]，越界计 clamped。
 * - ② inkTone 钳到 [0, 1]，越界计 clamped。
 * - ③ balance = min(1, 竹节数/80 × 0.7 + 墨色 × 0.3)，钳到 [0, 1]。
 * - ④ balance > 0.85 时 tooFull=true，计 tooFull。
 * - ⑤ 同 node+tone 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / tooFull）/ Empty（未设竹节）/ Failed。
 */
class InkbambooHost {

    private companion object {
        /** 竹节数下限（判据①）。 */
        const val NODE_MIN = 0

        /** 竹节数上限（判据①）。 */
        const val NODE_MAX = 120

        /** 墨色下限（判据②）。 */
        const val TONE_MIN = 0f

        /** 墨色上限（判据②）。 */
        const val TONE_MAX = 1f

        /** 过满平衡度阈值（判据④）：严格大于才过满。 */
        const val FULL_BALANCE = 0.85f
    }

    /** 当前墨竹快照（不可变，外部只读）。 */
    var state: BambooState = BambooState(
        spec = BambooSpec(nodeCount = NODE_MIN, inkTone = TONE_MIN),
        balance = 0f,
        tooFull = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbambooStage = InkbambooStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbambooMark = InkbambooMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbambooStats = InkbambooStats.Empty
        private set

    /** 竹节是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasNode: Boolean = false

    /** 当前竹节数（钳制后）。 */
    private var node: Int = NODE_MIN

    /** 当前墨色（钳制后）。 */
    private var tone: Float = TONE_MIN

    /** 上一条原始竹节数；用于判据⑤幂等比对。 */
    private var lastRawNode: Int? = null

    /** 上一条原始墨色；用于判据⑤幂等比对。 */
    private var lastRawTone: Float? = null

    /** 降级置位：发生过 clamped / tooFull 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧过满标记；tooFullCount 只在 false→true 跃迁时落账一次。 */
    private var tooFull: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbambooEvent): BambooState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbambooEvent.DataReady -> onDataReady(event.n)
            is InkbambooEvent.SetTone -> onSetTone(event.v)
            InkbambooEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(n: Int): BambooState {
        if (stage == InkbambooStage.Failed) {
            return reject()
        }

        val clamped = n < NODE_MIN || n > NODE_MAX
        node = n.coerceIn(NODE_MIN, NODE_MAX)
        hasNode = true
        val idempotent = lastRawNode != null && lastRawTone != null &&
            lastRawNode == n && lastRawTone == tone
        lastRawNode = n
        lastRawTone = tone

        val nowFull = computeBalance() > FULL_BALANCE
        if (nowFull && !tooFull) {
            stats = stats.copy(tooFullCount = stats.tooFullCount + 1)
        }
        tooFull = nowFull

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbambooMark.CLAMPED
            }
            nowFull -> {
                degraded = true
                lastMark = InkbambooMark.TOOFULL
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkbambooMark.IDEMPOTENT
            }
            else -> lastMark = InkbambooMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTone(v: Float): BambooState {
        if (stage == InkbambooStage.Failed) {
            return reject()
        }
        // 判据⑥：未设竹节时墨色动作被拒，快照保持空态。
        if (!hasNode) {
            return reject()
        }
        if (!v.isFinite()) {
            return fail("墨色非有限值：$v")
        }

        val clamped = v < TONE_MIN || v > TONE_MAX
        tone = v.coerceIn(TONE_MIN, TONE_MAX)
        val idempotent = lastRawNode != null && lastRawTone != null &&
            lastRawNode == node && lastRawTone == v
        lastRawNode = node
        lastRawTone = v

        val nowFull = computeBalance() > FULL_BALANCE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbambooMark.CLAMPED
            }
            nowFull -> {
                degraded = true
                if (!tooFull) {
                    stats = stats.copy(tooFullCount = stats.tooFullCount + 1)
                }
                lastMark = InkbambooMark.TOOFULL
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkbambooMark.IDEMPOTENT
            }
            else -> lastMark = InkbambooMark.PLAIN
        }
        tooFull = nowFull
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): BambooState {
        node = NODE_MIN
        tone = TONE_MIN
        hasNode = false
        lastRawNode = null
        lastRawTone = null
        degraded = false
        tooFull = false
        stage = InkbambooStage.Empty
        reason = null
        lastMark = InkbambooMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkbambooStage.Failed) {
            return
        }
        stage = when {
            !hasNode -> InkbambooStage.Empty
            degraded -> InkbambooStage.Degraded
            else -> InkbambooStage.Ready
        }
    }

    private fun reject(): BambooState {
        lastMark = InkbambooMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): BambooState {
        stage = InkbambooStage.Failed
        reason = message
        lastMark = InkbambooMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): BambooState {
        val balance = computeBalance()
        state = BambooState(
            spec = BambooSpec(nodeCount = node, inkTone = tone),
            balance = balance,
            tooFull = balance > FULL_BALANCE,
        )
        return state
    }

    /** 平衡度 = 竹节数/80 × 0.7 + 墨色 × 0.3，钳到 [0, 1]（判据③）。 */
    private fun computeBalance(): Float {
        val raw = node / 80f * 0.7f + tone * 0.3f
        return raw.coerceIn(0f, 1f)
    }
}

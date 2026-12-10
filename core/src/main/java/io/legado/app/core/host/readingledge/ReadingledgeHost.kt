package io.legado.app.core.host.readingledge

import io.legado.app.core.host.readingledge.LedgeSpec
import io.legado.app.core.host.readingledge.LedgeState
import io.legado.app.core.host.readingledge.ReadingledgeEvent
import io.legado.app.core.host.readingledge.ReadingledgeMark
import io.legado.app.core.host.readingledge.ReadingledgeStage
import io.legado.app.core.host.readingledge.ReadingledgeStats
import kotlin.math.min

/**
 * 阅读窗台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，滑落风险与挡条
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [80, 400]，越界计 clamped。
 * - ② bookHeightMm 钳到 [100, 350]，越界计 clamped。
 * - ③ slipRisk = min(1, (height/depth)/4)，钳到 [0, 1]。
 * - ④ slipRisk > 0.75 时 needsRail=true，计 needsRail。
 * - ⑤ 同 depth+height 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needsRail）/ Empty（未设台深）/ Failed。
 */
class ReadingledgeHost {

    private companion object {
        /** 台深下限（判据①）。 */
        const val DEPTH_MIN = 80f

        /** 台深上限（判据①）。 */
        const val DEPTH_MAX = 400f

        /** 书高下限（判据②）。 */
        const val HEIGHT_MIN = 100f

        /** 书高上限（判据②）。 */
        const val HEIGHT_MAX = 350f

        /** 风险折算除数（判据③）。 */
        const val RISK_DIV = 4f

        /** 风险归一上限（判据③）。 */
        const val RISK_MAX = 1f

        /** 挡条风险阈值（判据④）。 */
        const val RAIL_THRESHOLD = 0.75f
    }

    /** 当前搁书位快照（不可变，外部只读）。 */
    var state: LedgeState = LedgeState(
        spec = LedgeSpec(depthMm = DEPTH_MIN, bookHeightMm = HEIGHT_MIN),
        slipRisk = 0f,
        needsRail = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingledgeStage = ReadingledgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingledgeMark = ReadingledgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingledgeStats = ReadingledgeStats.Empty
        private set

    /** 台深是否已设置；未设置落 Empty（判据⑥）。 */
    private var depthSet: Boolean = false

    /** 书高是否已设置；未齐套前不按次维默认值折算风险（判据①齐套守卫）。 */
    private var heightSet: Boolean = false

    /** 当前台深（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前书高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 上一条原始台深；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始书高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 降级置位：发生过 clamped / needsRail 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 挡条是否已处于挂上态；仅 false→true 跃迁计一次 needsRail。 */
    private var railOn: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingledgeEvent): LedgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingledgeEvent.SetDepth -> onSetDepth(event.mm)
            is ReadingledgeEvent.SetHeight -> onSetHeight(event.mm)
            ReadingledgeEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(mm: Float): LedgeState {
        if (stage == ReadingledgeStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("台深非有限值：$mm")
            return state
        }

        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        depth = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        depthSet = true
        val idempotent = lastRawDepth != null && lastRawHeight != null &&
            lastRawDepth == mm && lastRawHeight == height
        lastRawDepth = mm
        lastRawHeight = height

        val risk = computeRisk()
        val railNow = risk > RAIL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingledgeMark.CLAMPED
            }
            railNow -> {
                degraded = true
                if (!railOn) {
                    stats = stats.copy(needsRailCount = stats.needsRailCount + 1)
                }
                railOn = true
                lastMark = ReadingledgeMark.NEEDS_RAIL
            }
            railOn -> {
                railOn = false
                lastMark = ReadingledgeMark.PLAIN
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingledgeMark.IDEMPOTENT
            }
            else -> lastMark = ReadingledgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(mm: Float): LedgeState {
        if (stage == ReadingledgeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设台深时书高动作被拒，快照保持空态。
        if (!depthSet) {
            return reject()
        }

        val clamped = mm < HEIGHT_MIN || mm > HEIGHT_MAX
        height = mm.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightSet = true
        val idempotent = lastRawDepth != null && lastRawHeight != null &&
            lastRawDepth == depth && lastRawHeight == mm
        lastRawDepth = depth
        lastRawHeight = mm

        val risk = computeRisk()
        val railNow = risk > RAIL_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingledgeMark.CLAMPED
            }
            railNow -> {
                degraded = true
                if (!railOn) {
                    stats = stats.copy(needsRailCount = stats.needsRailCount + 1)
                }
                railOn = true
                lastMark = ReadingledgeMark.NEEDS_RAIL
            }
            railOn -> {
                railOn = false
                lastMark = ReadingledgeMark.PLAIN
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingledgeMark.IDEMPOTENT
            }
            else -> lastMark = ReadingledgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LedgeState {
        depth = DEPTH_MIN
        height = HEIGHT_MIN
        depthSet = false
        heightSet = false
        lastRawDepth = null
        lastRawHeight = null
        degraded = false
        railOn = false
        stage = ReadingledgeStage.Empty
        reason = null
        lastMark = ReadingledgeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingledgeStage.Failed) {
            return
        }
        stage = when {
            !depthSet -> ReadingledgeStage.Empty
            degraded -> ReadingledgeStage.Degraded
            else -> ReadingledgeStage.Ready
        }
    }

    private fun reject(): LedgeState {
        lastMark = ReadingledgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingledgeStage.Failed
        lastMark = ReadingledgeMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): LedgeState {
        // 书高未设时取下限参与折算；风险始终按当前台深 / 书高派生。
        val risk = computeRisk()
        state = LedgeState(
            spec = LedgeSpec(depthMm = depth, bookHeightMm = height),
            slipRisk = risk,
            needsRail = risk > RAIL_THRESHOLD,
        )
        return state
    }

    /** 风险 = min(1, (书高/台深)/4)，钳到 [0, 1]（判据③）。台深钳后 ≥ 80，不除零。 */
    private fun computeRisk(): Float {
        val ratio = height / depth
        val raw = ratio / RISK_DIV
        return min(RISK_MAX, raw.coerceIn(0f, RISK_MAX))
    }
}

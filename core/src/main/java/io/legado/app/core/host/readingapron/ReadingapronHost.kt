package io.legado.app.core.host.readingapron

import io.legado.app.core.host.readingapron.ApronSpec
import io.legado.app.core.host.readingapron.ApronState
import io.legado.app.core.host.readingapron.ReadingapronEvent
import io.legado.app.core.host.readingapron.ReadingapronMark
import io.legado.app.core.host.readingapron.ReadingapronStage
import io.legado.app.core.host.readingapron.ReadingapronStats
import kotlin.math.min

/**
 * 阅读围裙台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，台深 / 台沿高钳制与
 * 屈背判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① counterDepthMm 钳到 [300, 900]，越界计 clamped。
 * - ② apronHeightMm 钳到 [0, 200]，越界计 clamped。
 * - ③ support = min(1, depth/900 × 0.6 + height/200 × 0.4)，钳到 [0, 1]。
 * - ④ support < 0.3 时 stooping=true，计 stooping。
 * - ⑤ 同台深同台沿高重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / stooping）/ Empty（未设台深）/ Failed。
 */
class ReadingapronHost {

    private companion object {
        /** 台面深下限（判据①）。 */
        const val DEPTH_MIN = 300f

        /** 台面深上限（判据①）。 */
        const val DEPTH_MAX = 900f

        /** 台沿高下限（判据②）。 */
        const val HEIGHT_MIN = 0f

        /** 台沿高上限（判据②）。 */
        const val HEIGHT_MAX = 200f

        /** 支撑归一上限（判据③）。 */
        const val SUPPORT_MAX = 1f

        /** 台深归一除数（判据③）。 */
        const val DEPTH_DIVISOR = 900f

        /** 台沿高归一除数（判据③）。 */
        const val HEIGHT_DIVISOR = 200f

        /** 台深权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 台沿高权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.4f

        /** 屈背阈值：支撑严格低于此值即屈背（判据④）。 */
        const val STOOP_THRESHOLD = 0.3f
    }

    /** 当前围裙台快照（不可变，外部只读）。 */
    var state: ApronState = ApronState(
        spec = ApronSpec(counterDepthMm = DEPTH_MIN, apronHeightMm = HEIGHT_MIN),
        support = 0f,
        stooping = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingapronStage = ReadingapronStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingapronMark = ReadingapronMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingapronStats = ReadingapronStats.Empty
        private set

    /** 台面深是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasDepth: Boolean = false

    /** 台沿高是否已设置；未设置前不以默认 0 触发屈背（判据④守卫）。 */
    private var heightKnown: Boolean = false

    /** 当前台面深（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前台沿高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 上一条原始台面深；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 上一条原始台沿高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 降级置位：发生过 clamped / stooping 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingapronEvent): ApronState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingapronEvent.SetDepth -> onSetDepth(event.d)
            is ReadingapronEvent.SetApron -> onSetApron(event.h)
            ReadingapronEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): ApronState {
        if (stage == ReadingapronStage.Failed) {
            return reject()
        }
        if (!d.isFinite()) {
            return fail("台面深非有限值：$d")
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        hasDepth = true
        val idempotent = lastRawDepth != null && lastRawHeight != null &&
            lastRawDepth == d && lastRawHeight == height
        lastRawDepth = d
        lastRawHeight = height

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingapronMark.CLAMPED
            }
            isStooping() -> {
                degraded = true
                stats = stats.copy(stoopingCount = stats.stoopingCount + 1)
                lastMark = ReadingapronMark.STOOPING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingapronMark.IDEMPOTENT
            }
            else -> lastMark = ReadingapronMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetApron(h: Float): ApronState {
        if (stage == ReadingapronStage.Failed) {
            return reject()
        }
        // 判据⑥：未设台深时台沿高动作被拒，快照保持空态。
        if (!hasDepth) {
            return reject()
        }
        if (!h.isFinite()) {
            return fail("台沿高非有限值：$h")
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightKnown = true
        val idempotent = lastRawDepth != null && lastRawHeight != null &&
            lastRawDepth == depth && lastRawHeight == h
        lastRawDepth = depth
        lastRawHeight = h

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingapronMark.CLAMPED
            }
            isStooping() -> {
                degraded = true
                stats = stats.copy(stoopingCount = stats.stoopingCount + 1)
                lastMark = ReadingapronMark.STOOPING
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingapronMark.IDEMPOTENT
            }
            else -> lastMark = ReadingapronMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): ApronState {
        depth = DEPTH_MIN
        height = HEIGHT_MIN
        hasDepth = false
        heightKnown = false
        lastRawDepth = null
        lastRawHeight = null
        degraded = false
        stage = ReadingapronStage.Empty
        reason = null
        lastMark = ReadingapronMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingapronStage.Failed) {
            return
        }
        stage = when {
            !hasDepth -> ReadingapronStage.Empty
            degraded -> ReadingapronStage.Degraded
            else -> ReadingapronStage.Ready
        }
    }

    private fun reject(): ApronState {
        lastMark = ReadingapronMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): ApronState {
        stage = ReadingapronStage.Failed
        reason = message
        lastMark = ReadingapronMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ApronState {
        val support = if (hasDepth) computeSupport() else 0f
        state = ApronState(
            spec = ApronSpec(counterDepthMm = depth, apronHeightMm = height),
            support = support,
            stooping = hasDepth && isStooping(),
        )
        return state
    }

    /** 伏案支撑 = min(1, depth/900 × 0.6 + height/200 × 0.4)，钳到 [0, 1]（判据③）。 */
    private fun computeSupport(): Float {
        val raw = depth / DEPTH_DIVISOR * DEPTH_WEIGHT + height / HEIGHT_DIVISOR * HEIGHT_WEIGHT
        return min(SUPPORT_MAX, raw.coerceIn(0f, SUPPORT_MAX))
    }

    /** 支撑严格低于 0.3 即屈背；台沿高未设置前不出屈背标记（判据④守卫）。 */
    private fun isStooping(): Boolean = heightKnown && computeSupport() < STOOP_THRESHOLD
}

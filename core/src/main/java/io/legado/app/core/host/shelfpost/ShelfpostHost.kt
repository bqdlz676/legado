package io.legado.app.core.host.shelfpost

import io.legado.app.core.host.shelfpost.PostSpec
import io.legado.app.core.host.shelfpost.PostState
import io.legado.app.core.host.shelfpost.ShelfpostEvent
import io.legado.app.core.host.shelfpost.ShelfpostMark
import io.legado.app.core.host.shelfpost.ShelfpostStage
import io.legado.app.core.host.shelfpost.ShelfpostStats

/**
 * 书架侧柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱径 / 进深钳制与
 * 斜撑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① postDiameterMm 钳到 [20, 120]，越界计 clamped。
 * - ② sideDepthMm 钳到 [150, 600]，越界计 clamped。
 * - ③ stability = min(1, 柱径/120 × 0.5 + (1 − 进深/600) × 0.5)，钳到 [0, 1]。
 * - ④ stability < 0.35 时 needsBrace=true，计 needsBrace。
 * - ⑤ 同 diameter+depth 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / needsBrace）/ Empty（未设柱径）/ Failed。
 */
class ShelfpostHost {

    private companion object {
        /** 柱径下限（判据①）。 */
        const val DIAM_MIN = 20f

        /** 柱径上限（判据①）。 */
        const val DIAM_MAX = 120f

        /** 进深下限（判据②）。 */
        const val DEPTH_MIN = 150f

        /** 进深上限（判据②）。 */
        const val DEPTH_MAX = 600f

        /** 需斜撑稳定度阈值（判据④）：严格小于才需斜撑。 */
        const val BRACE_STABILITY = 0.35f
    }

    /** 当前侧柱快照（不可变，外部只读）。 */
    var state: PostState = PostState(
        spec = PostSpec(postDiameterMm = DIAM_MIN, sideDepthMm = DEPTH_MIN),
        stability = 0f,
        needsBrace = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfpostStage = ShelfpostStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfpostMark = ShelfpostMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpostStats = ShelfpostStats.Empty
        private set

    /** 柱径是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasDiameter: Boolean = false

    /** 当前柱径（钳制后）。 */
    private var diameter: Float = DIAM_MIN

    /** 当前进深（钳制后）。 */
    private var depth: Float = DEPTH_MIN

    /** 上一条原始柱径；用于判据⑤幂等比对。 */
    private var lastRawDiameter: Float? = null

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var lastRawDepth: Float? = null

    /** 降级置位：发生过 clamped / needsBrace 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一帧加撑状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasNeedsBrace: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfpostEvent): PostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfpostEvent.SetDiameter -> onSetDiameter(event.d)
            is ShelfpostEvent.SetDepth -> onSetDepth(event.s)
            ShelfpostEvent.Reset -> onReset()
        }
    }

    private fun onSetDiameter(d: Float): PostState {
        if (stage == ShelfpostStage.Failed) {
            return reject()
        }
        if (!d.isFinite()) {
            return fail("柱径非有限值：$d")
        }

        val clamped = d < DIAM_MIN || d > DIAM_MAX
        diameter = d.coerceIn(DIAM_MIN, DIAM_MAX)
        hasDiameter = true
        val idempotent = lastRawDiameter != null && lastRawDepth != null &&
            lastRawDiameter == d && lastRawDepth == depth
        lastRawDiameter = d
        lastRawDepth = depth

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpostMark.CLAMPED
            }
            evaluateBrace() -> lastMark = ShelfpostMark.NEEDS_BRACE
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfpostMark.IDEMPOTENT
            }
            else -> lastMark = ShelfpostMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDepth(s: Float): PostState {
        if (stage == ShelfpostStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱径时进深动作被拒，快照保持空态。
        if (!hasDiameter) {
            return reject()
        }
        if (!s.isFinite()) {
            return fail("进深非有限值：$s")
        }

        val clamped = s < DEPTH_MIN || s > DEPTH_MAX
        depth = s.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val idempotent = lastRawDiameter != null && lastRawDepth != null &&
            lastRawDiameter == diameter && lastRawDepth == s
        lastRawDiameter = diameter
        lastRawDepth = s

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfpostMark.CLAMPED
            }
            evaluateBrace() -> lastMark = ShelfpostMark.NEEDS_BRACE
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfpostMark.IDEMPOTENT
            }
            else -> lastMark = ShelfpostMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): PostState {
        diameter = DIAM_MIN
        depth = DEPTH_MIN
        hasDiameter = false
        lastRawDiameter = null
        lastRawDepth = null
        wasNeedsBrace = false
        degraded = false
        stage = ShelfpostStage.Empty
        reason = null
        lastMark = ShelfpostMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfpostStage.Failed) {
            return
        }
        stage = when {
            !hasDiameter -> ShelfpostStage.Empty
            degraded -> ShelfpostStage.Degraded
            else -> ShelfpostStage.Ready
        }
    }

    private fun reject(): PostState {
        lastMark = ShelfpostMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): PostState {
        stage = ShelfpostStage.Failed
        reason = message
        lastMark = ShelfpostMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PostState {
        val stability = if (hasDiameter) computeStability() else 0f
        state = PostState(
            spec = PostSpec(postDiameterMm = diameter, sideDepthMm = depth),
            stability = stability,
            needsBrace = hasDiameter && stability < BRACE_STABILITY,
        )
        return state
    }

    /** 稳定度 = 柱径/120 × 0.5 + (1 − 进深/600) × 0.5，封顶 1 后钳到 [0, 1]（判据③）。 */
    private fun computeStability(): Float {
        val raw = (diameter / DIAM_MAX) * 0.5f + (1f - depth / DEPTH_MAX) * 0.5f
        return raw.coerceIn(0f, 1f)
    }

    /** 合取从属标记：false→true 边沿才累计加撑计数，两个 setter 共用本段判定，同记录不双计。 */
    private fun evaluateBrace(): Boolean {
        val nextBrace = computeStability() < BRACE_STABILITY
        if (nextBrace && !wasNeedsBrace) {
            degraded = true
            stats = stats.copy(needsBraceCount = stats.needsBraceCount + 1)
        }
        wasNeedsBrace = nextBrace
        return nextBrace
    }
}

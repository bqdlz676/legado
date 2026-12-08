package io.legado.app.core.host.inkpalegreen

import kotlin.math.min

import io.legado.app.core.host.inkpalegreen.InkpalegreenEvent
import io.legado.app.core.host.inkpalegreen.InkpalegreenMark
import io.legado.app.core.host.inkpalegreen.InkpalegreenStage
import io.legado.app.core.host.inkpalegreen.InkpalegreenStats
import io.legado.app.core.host.inkpalegreen.PalegreenSpec
import io.legado.app.core.host.inkpalegreen.PalegreenState

/**
 * 淡绿配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，成色 / 白调钳制与
 * 发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① verdigrisBase 钳到 [0, 1]，越界计 clamped。
 * - ② whiteMix 钳到 [0, 1]，越界计 clamped。
 * - ③ freshness = 铜绿底×0.6 + (1 − 白调)×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ whiteMix > 0.85f 时 ashened=true，计 ashened。
 * - ⑤ 同 base / white 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / ashened）/ Empty（未设铜绿）/ Failed。
 */
class InkpalegreenHost {

    private companion object {
        /** 成色下限（判据①）。 */
        const val BASE_MIN = 0f

        /** 成色上限（判据①）。 */
        const val BASE_MAX = 1f

        /** 白调下限（判据②）。 */
        const val WHITE_MIN = 0f

        /** 白调上限（判据②）。 */
        const val WHITE_MAX = 1f

        /** 发灰阈值：白调严格大于此值判 ashened（判据④）。 */
        const val ASHENED_ABOVE = 0.85f

        /** 成色折合清淡度权重（判据③）。 */
        const val WEIGHT_BASE = 0.6f

        /** 白调折合清淡度权重（判据③）。 */
        const val WEIGHT_WHITE = 0.4f
    }

    /** 当前配色快照（不可变，外部只读）；未设铜绿时规格为零值。 */
    var state: PalegreenState = PalegreenState(
        spec = PalegreenSpec(verdigrisBase = 0f, whiteMix = 0f),
        freshness = 0f,
        ashened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpalegreenStage = InkpalegreenStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpalegreenMark = InkpalegreenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpalegreenStats = InkpalegreenStats.Empty
        private set

    /** 当前铜绿底成色；null 表示未设铜绿（Empty）。 */
    private var base: Float? = null

    /** 当前白调比例（判据②）。 */
    private var white: Float = 0f

    /** 是否已设过铜绿；未设落 Empty（判据⑥）。 */
    private var baseSet: Boolean = false

    /** 白调是否已设过；用于区分首次下发与同值幂等。 */
    private var whiteSet: Boolean = false

    /** 降级置位：发生过 clamped / ashened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpalegreenEvent): PalegreenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpalegreenEvent.SetBase -> onSetBase(event.v)
            is InkpalegreenEvent.SetWhite -> onSetWhite(event.v)
            is InkpalegreenEvent.Reset -> onReset()
        }
    }

    private fun onSetBase(raw: Float): PalegreenState {
        if (stage == InkpalegreenStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("铜绿底含非有限浮点值：$raw")
            return state
        }
        val stored = base
        if (baseSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalegreenMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BASE_MIN || raw > BASE_MAX
        base = raw.coerceIn(BASE_MIN, BASE_MAX)
        baseSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkpalegreenMark.CLAMPED else InkpalegreenMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWhite(raw: Float): PalegreenState {
        if (stage == InkpalegreenStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("白调比例含非有限浮点值：$raw")
            return state
        }
        if (whiteSet && raw == white) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalegreenMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < WHITE_MIN || raw > WHITE_MAX
        white = raw.coerceIn(WHITE_MIN, WHITE_MAX)
        whiteSet = true
        val ashened = white > ASHENED_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (ashened) {
            degraded = true
            stats = stats.copy(ashenedCount = stats.ashenedCount + 1)
        }
        lastMark = when {
            ashened -> InkpalegreenMark.ASHENED
            clamped -> InkpalegreenMark.CLAMPED
            else -> InkpalegreenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalegreenState {
        base = null
        white = 0f
        baseSet = false
        whiteSet = false
        degraded = false
        reason = null
        stage = InkpalegreenStage.Empty
        lastMark = InkpalegreenMark.PLAIN
        return publish()
    }

    /** 清淡度：铜绿底×0.6 + (1 − 白调)×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun freshnessOf(): Float {
        val basePart = (base ?: 0f) * WEIGHT_BASE
        val whitePart = (1f - white) * WEIGHT_WHITE
        val raw = min(1f, basePart + whitePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发灰：白调严格大于 0.85（判据④）。 */
    private fun ashenedOf(): Boolean = white > ASHENED_ABOVE

    private fun refreshStage() {
        if (stage == InkpalegreenStage.Failed) {
            return
        }
        stage = when {
            !baseSet -> InkpalegreenStage.Empty
            degraded -> InkpalegreenStage.Degraded
            else -> InkpalegreenStage.Ready
        }
    }

    private fun reject(): PalegreenState {
        lastMark = InkpalegreenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkpalegreenStage.Failed
        lastMark = InkpalegreenMark.INVALID
    }

    private fun publish(): PalegreenState {
        val spec = PalegreenSpec(verdigrisBase = base ?: 0f, whiteMix = white)
        state = PalegreenState(spec = spec, freshness = freshnessOf(), ashened = ashenedOf())
        return state
    }
}

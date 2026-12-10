package io.legado.app.core.host.inkburntsienna

import kotlin.math.min

import io.legado.app.core.host.inkburntsienna.BurntsiennaSpec
import io.legado.app.core.host.inkburntsienna.BurntsiennaState
import io.legado.app.core.host.inkburntsienna.InkburntsiennaEvent
import io.legado.app.core.host.inkburntsienna.InkburntsiennaMark
import io.legado.app.core.host.inkburntsienna.InkburntsiennaStage
import io.legado.app.core.host.inkburntsienna.InkburntsiennaStats

/**
 * 焦赭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，焙烧度 / 油量钳制与
 * 发黑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① roastLevel 钳到 [0, 1]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ warmth = 焙烧度×0.6 + (1 − 含油量)×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ roastLevel > 0.85f 时 blackened=true，计 blackened。
 * - ⑤ 同 roast / oil 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / blackened）/ Empty（未设焙烧）/ Failed。
 */
class InkburntsiennaHost {

    private companion object {
        /** 焙烧度下限（判据①）。 */
        const val ROAST_MIN = 0f

        /** 焙烧度上限（判据①）。 */
        const val ROAST_MAX = 1f

        /** 含油量下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 含油量上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 发黑阈值：焙烧度严格大于此值判 blackened（判据④）。 */
        const val BLACKENED_ABOVE = 0.85f

        /** 焙烧度折合沉稳度权重（判据③）。 */
        const val WEIGHT_ROAST = 0.6f

        /** 含油量折合沉稳度权重（判据③）。 */
        const val WEIGHT_OIL = 0.4f
    }

    /** 当前焦赭快照（不可变，外部只读）；未设焙烧度时规格为零值。 */
    var state: BurntsiennaState = BurntsiennaState(
        spec = BurntsiennaSpec(roastLevel = 0f, oilRatio = 0f),
        warmth = 0f,
        blackened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkburntsiennaStage = InkburntsiennaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkburntsiennaMark = InkburntsiennaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkburntsiennaStats = InkburntsiennaStats.Empty
        private set

    /** 当前焙烧度；null 表示未设焙烧（Empty）。 */
    private var roast: Float? = null

    /** 当前含油量（判据②）。 */
    private var oil: Float = 0f

    /** 是否已设过焙烧度；未设落 Empty（判据⑥）。 */
    private var roastSet: Boolean = false

    /** 油量是否已设过；用于区分首次下发与同值幂等。 */
    private var oilSet: Boolean = false

    /** 降级置位：发生过 clamped / blackened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkburntsiennaEvent): BurntsiennaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkburntsiennaEvent.SetRoast -> onSetRoast(event.v)
            is InkburntsiennaEvent.SetOil -> onSetOil(event.v)
            is InkburntsiennaEvent.Reset -> onReset()
        }
    }

    private fun onSetRoast(raw: Float): BurntsiennaState {
        if (stage == InkburntsiennaStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("焙烧度含非有限浮点值：$raw")
            return state
        }
        val stored = roast
        if (roastSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkburntsiennaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROAST_MIN || raw > ROAST_MAX
        roast = raw.coerceIn(ROAST_MIN, ROAST_MAX)
        roastSet = true
        val blackened = blackenedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blackened) {
            degraded = true
            stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
        }
        lastMark = when {
            blackened -> InkburntsiennaMark.BLACKENED
            clamped -> InkburntsiennaMark.CLAMPED
            else -> InkburntsiennaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(raw: Float): BurntsiennaState {
        if (stage == InkburntsiennaStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("含油量含非有限浮点值：$raw")
            return state
        }
        if (oilSet && raw == oil) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkburntsiennaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < OIL_MIN || raw > OIL_MAX
        oil = raw.coerceIn(OIL_MIN, OIL_MAX)
        oilSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkburntsiennaMark.CLAMPED else InkburntsiennaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BurntsiennaState {
        roast = null
        oil = 0f
        roastSet = false
        oilSet = false
        degraded = false
        reason = null
        stage = InkburntsiennaStage.Empty
        lastMark = InkburntsiennaMark.PLAIN
        return publish()
    }

    /** 沉稳度：焙烧度×0.6 + (1 − 含油量)×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun warmthOf(): Float {
        val roastPart = (roast ?: 0f) * WEIGHT_ROAST
        val oilPart = (1f - oil) * WEIGHT_OIL
        val raw = min(1f, roastPart + oilPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发黑：焙烧度严格大于 0.85f（判据④）。未下发焙烧度视为不发黑。 */
    private fun blackenedOf(): Boolean {
        val current = roast ?: return false
        return current > BLACKENED_ABOVE
    }

    private fun refreshStage() {
        if (stage == InkburntsiennaStage.Failed) {
            return
        }
        stage = when {
            !roastSet -> InkburntsiennaStage.Empty
            degraded -> InkburntsiennaStage.Degraded
            else -> InkburntsiennaStage.Ready
        }
    }

    private fun reject(): BurntsiennaState {
        lastMark = InkburntsiennaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkburntsiennaStage.Failed
        lastMark = InkburntsiennaMark.INVALID
    }

    private fun publish(): BurntsiennaState {
        val spec = BurntsiennaSpec(roastLevel = roast ?: 0f, oilRatio = oil)
        state = BurntsiennaState(spec = spec, warmth = warmthOf(), blackened = blackenedOf())
        return state
    }
}

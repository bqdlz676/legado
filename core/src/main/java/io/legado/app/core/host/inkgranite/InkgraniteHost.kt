package io.legado.app.core.host.inkgranite

import io.legado.app.core.host.inkgranite.GraniteSpec
import io.legado.app.core.host.inkgranite.GraniteState
import io.legado.app.core.host.inkgranite.InkgraniteEvent
import io.legado.app.core.host.inkgranite.InkgraniteMark
import io.legado.app.core.host.inkgranite.InkgraniteStage
import io.legado.app.core.host.inkgranite.InkgraniteStats
import kotlin.math.min

/**
 * 墨岩状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚重与壅塞
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stratumCount 钳到 [1, 12]，越界计 clamped。
 * - ② inkTextureDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ weight = min(1, 纹数/12 × 0.5 + 密度 × 0.5)，钳到 [0, 1]。
 * - ④ inkTextureDensity > 0.9 时 clogged=true，计 clogged。
 * - ⑤ 同 strata+density 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / clogged）/ Empty（未设岩层）/ Failed。
 */
class InkgraniteHost {

    private companion object {
        /** 纹数下限（判据①）。 */
        const val STRATUM_MIN = 1

        /** 纹数上限（判据①）。 */
        const val STRATUM_MAX = 12

        /** 密度下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 密度上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 厚重归一上限（判据③）。 */
        const val WEIGHT_MAX = 1f

        /** 壅塞密度阈值（判据④，严格大于）。 */
        const val CLOG_GATE = 0.9f
    }

    /** 当前墨岩快照（不可变，外部只读）。 */
    var state: GraniteState = GraniteState(
        spec = GraniteSpec(stratumCount = STRATUM_MIN, inkTextureDensity = DENSITY_MIN),
        weight = 0f,
        clogged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkgraniteStage = InkgraniteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkgraniteMark = InkgraniteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkgraniteStats = InkgraniteStats.Empty
        private set

    /** 纹数是否已设置；未设置落 Empty（判据⑥）。 */
    private var strataSet: Boolean = false

    /** 当前纹数（钳制后）。 */
    private var strata: Int = STRATUM_MIN

    /** 当前密度（钳制后）。 */
    private var density: Float = DENSITY_MIN

    /** 上一条原始纹数；用于判据⑤幂等比对。 */
    private var lastRawStrata: Int? = null

    /** 上一条原始密度；用于判据⑤幂等比对。 */
    private var lastRawDensity: Float? = null

    /** 降级置位：发生过 clamped / clogged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkgraniteEvent): GraniteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkgraniteEvent.SetStrata -> onSetStrata(event.n)
            is InkgraniteEvent.SetDensity -> onSetDensity(event.d)
            InkgraniteEvent.Reset -> onReset()
        }
    }

    private fun onSetStrata(n: Int): GraniteState {
        if (stage == InkgraniteStage.Failed) {
            return reject()
        }

        val clamped = n < STRATUM_MIN || n > STRATUM_MAX
        strata = n.coerceIn(STRATUM_MIN, STRATUM_MAX)
        strataSet = true
        val idempotent = lastRawStrata != null && lastRawDensity != null &&
            lastRawStrata == n && lastRawDensity == density
        lastRawStrata = n
        lastRawDensity = density

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgraniteMark.CLAMPED
            }
            density > CLOG_GATE -> {
                degraded = true
                stats = stats.copy(cloggedCount = stats.cloggedCount + 1)
                lastMark = InkgraniteMark.CLOGGED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkgraniteMark.IDEMPOTENT
            }
            else -> lastMark = InkgraniteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(d: Float): GraniteState {
        if (stage == InkgraniteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设岩层时密度动作被拒，快照保持空态。
        if (!strataSet) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨皴密度非有限值：$d")
            return state
        }

        val clamped = d < DENSITY_MIN || d > DENSITY_MAX
        density = d.coerceIn(DENSITY_MIN, DENSITY_MAX)
        val idempotent = lastRawStrata != null && lastRawDensity != null &&
            lastRawStrata == strata && lastRawDensity == d
        lastRawStrata = strata
        lastRawDensity = d

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkgraniteMark.CLAMPED
            }
            density > CLOG_GATE -> {
                degraded = true
                stats = stats.copy(cloggedCount = stats.cloggedCount + 1)
                lastMark = InkgraniteMark.CLOGGED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkgraniteMark.IDEMPOTENT
            }
            else -> lastMark = InkgraniteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GraniteState {
        strata = STRATUM_MIN
        density = DENSITY_MIN
        strataSet = false
        lastRawStrata = null
        lastRawDensity = null
        degraded = false
        stage = InkgraniteStage.Empty
        reason = null
        lastMark = InkgraniteMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkgraniteStage.Failed) {
            return
        }
        stage = when {
            !strataSet -> InkgraniteStage.Empty
            degraded -> InkgraniteStage.Degraded
            else -> InkgraniteStage.Ready
        }
    }

    private fun reject(): GraniteState {
        lastMark = InkgraniteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkgraniteStage.Failed
        lastMark = InkgraniteMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): GraniteState {
        val weight = computeWeight()
        state = GraniteState(
            spec = GraniteSpec(stratumCount = strata, inkTextureDensity = density),
            weight = weight,
            clogged = density > CLOG_GATE,
        )
        return state
    }

    /** 厚重 = min(1, 纹数/12×0.5 + 密度×0.5)，钳到 [0, 1]（判据③）。 */
    private fun computeWeight(): Float {
        val stratumTerm = strata.toFloat() / STRATUM_MAX.toFloat() * 0.5f
        val densityTerm = density * 0.5f
        return min(WEIGHT_MAX, (stratumTerm + densityTerm).coerceIn(0f, WEIGHT_MAX))
    }
}

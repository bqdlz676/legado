package io.legado.app.core.host.readingcrypt

import io.legado.app.core.host.readingcrypt.CryptSpec
import io.legado.app.core.host.readingcrypt.CryptState
import io.legado.app.core.host.readingcrypt.ReadingcryptEvent
import io.legado.app.core.host.readingcrypt.ReadingcryptMark
import io.legado.app.core.host.readingcrypt.ReadingcryptStage
import io.legado.app.core.host.readingcrypt.ReadingcryptStats
import kotlin.math.min

/**
 * 地窖书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窖深 / 密度钳制、
 * 阴凉度折算与回潮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cellarDepthM 钳到 [1, 12]，越界计 clamped。
 * - ② bookDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ coolness = min(1, 窖深/12×0.5 + 密度×0.5)，钳到 [0, 1]。
 * - ④ cellarDepthM > 8 且 bookDensity > 0.8 时 damp=true，计 damp。
 * - ⑤ 同深同密度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / damp）/ Empty（未设窖深）/ Failed。
 */
class ReadingcryptHost {

    private companion object {
        /** 窖深下限（米，判据①）。 */
        const val DEPTH_MIN = 1f

        /** 窖深上限（米，判据①）。 */
        const val DEPTH_MAX = 12f

        /** 密度下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 密度上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 窖深折算基准：12m 时窖深项为 1（判据③）。 */
        const val DEPTH_BASE = 12f

        /** 窖深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 密度项权重（判据③）。 */
        const val DENSITY_WEIGHT = 0.5f

        /** 阴凉度下限（判据③）。 */
        const val COOL_MIN = 0f

        /** 阴凉度上限（判据③）。 */
        const val COOL_MAX = 1f

        /** 回潮深度闸门：窖深严格大于 8m（判据④）。 */
        const val DAMP_DEPTH_GATE = 8f

        /** 回潮密度闸门：密度严格大于 0.8（判据④）。 */
        const val DAMP_DENSITY_GATE = 0.8f
    }

    /** 当前地窖书库快照（不可变，外部只读）。 */
    var state: CryptState = CryptState(
        spec = CryptSpec(cellarDepthM = DEPTH_MIN, bookDensity = DENSITY_MIN),
        coolness = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcryptStage = ReadingcryptStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcryptMark = ReadingcryptMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcryptStats = ReadingcryptStats.Empty
        private set

    /** 当前窖深（已钳制）。 */
    private var depthM: Float = DEPTH_MIN

    /** 当前藏书密度（已钳制）。 */
    private var density: Float = DENSITY_MIN

    /** 是否已设窖深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设密度；未设前不触发回潮标记，避免空数据误报。 */
    private var densityKnown: Boolean = false

    /** 当前回潮标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前阴凉度（快照回读）。 */
    private var coolness: Float = 0f

    /** 上一条原始窖深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始密度；用于判据⑤幂等比对。 */
    private var rawDensity: Float? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcryptEvent): CryptState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcryptEvent.SetDepth -> onSetDepth(event.d)
            is ReadingcryptEvent.SetDensity -> onSetDensity(event.v)
            ReadingcryptEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): CryptState {
        if (stage == ReadingcryptStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("窖深非有限值：$d")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深同密度幂等，早退不改状态，避免重复累加回潮 / 钳制计数。
        val idempotent = rawDepth != null && rawDepth == d && rawDensity != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depthM = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeCoolness()
        // 回潮由密度闸门共同判定：窖深事件只回读快照标记，不重复累计回潮计数，避免同态双计。
        damp = densityKnown && depthM > DAMP_DEPTH_GATE && density > DAMP_DENSITY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcryptMark.CLAMPED
        } else {
            lastMark = ReadingcryptMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(v: Float): CryptState {
        if (stage == ReadingcryptStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("窖密度非有限值：$v")
            return state
        }
        // 判据⑥：未设窖深时密度上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }
        densityKnown = true

        // 判据⑤：连续同比同深幂等，早退不改状态。
        val idempotent = rawDepth != null && rawDensity != null && rawDensity == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcryptMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DENSITY_MIN || v > DENSITY_MAX
        density = v.coerceIn(DENSITY_MIN, DENSITY_MAX)
        rawDensity = v

        recomputeCoolness()
        damp = depthM > DAMP_DEPTH_GATE && density > DAMP_DENSITY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcryptMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingcryptMark.DAMP
            }
            else -> lastMark = ReadingcryptMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：阴凉度 = min(1, 窖深/12×0.5 + 密度×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCoolness() {
        val depthPart = depthM / DEPTH_BASE * DEPTH_WEIGHT
        val densityPart = density * DENSITY_WEIGHT
        val rawCool = depthPart + densityPart
        coolness = min(COOL_MAX, rawCool.coerceIn(COOL_MIN, COOL_MAX))
    }

    private fun onReset(): CryptState {
        depthM = DEPTH_MIN
        density = DENSITY_MIN
        depthKnown = false
        densityKnown = false
        damp = false
        coolness = 0f
        rawDepth = null
        rawDensity = null
        degraded = false
        stage = ReadingcryptStage.Empty
        reason = null
        lastMark = ReadingcryptMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcryptStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ReadingcryptStage.Empty
            degraded -> ReadingcryptStage.Degraded
            else -> ReadingcryptStage.Ready
        }
    }

    private fun reject(): CryptState {
        lastMark = ReadingcryptMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcryptStage.Failed
        lastMark = ReadingcryptMark.INVALID
    }

    private fun publish(): CryptState {
        state = CryptState(
            spec = CryptSpec(cellarDepthM = depthM, bookDensity = density),
            coolness = coolness,
            damp = damp,
        )
        return state
    }
}

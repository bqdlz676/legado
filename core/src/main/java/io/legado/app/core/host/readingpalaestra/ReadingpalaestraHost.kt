package io.legado.app.core.host.readingpalaestra

import io.legado.app.core.host.readingpalaestra.ReadingpalaestraEvent
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraMark
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraStage
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraStats
import io.legado.app.core.host.readingpalaestra.PalaestraSpec
import io.legado.app.core.host.readingpalaestra.PalaestraState
import kotlin.math.min

/**
 * 阅读练身院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈长 / 层数钳制、
 * 张力折算与曝晒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① trackLengthM 钳到 [60, 400]，越界计 clamped。
 * - ② terraceTiers 钳到 [1, 10]，越界计 clamped。
 * - ③ tension = min(1, 圈长/400×0.5 + 层数/10×0.5)，钳到 [0, 1]。
 * - ④ terraceTiers > 6 时 sunbaked=true，计 sunbaked。
 * - ⑤ 同圈长同层数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sunbaked）/ Empty（未设跑道）/ Failed。
 *
 * 预留说明：两字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingpalaestraHost {

    private companion object {
        /** 圈长下限（判据①）。 */
        const val TRACK_MIN = 60

        /** 圈长上限（判据①）。 */
        const val TRACK_MAX = 400

        /** 层数下限（判据②）。 */
        const val TIER_MIN = 1

        /** 层数上限（判据②）。 */
        const val TIER_MAX = 10

        /** 圈长折算分母：满张力对应圈长 400m（判据③）。 */
        const val TRACK_DIV = 400f

        /** 层数折算分母：满张力对应 10 层（判据③）。 */
        const val TIER_DIV = 10f

        /** 张力归一上限（判据③）。 */
        const val TENSION_MAX = 1f

        /** 曝晒阈值：层数严格大于该值判曝晒（判据④）。 */
        const val SUN_GATE = 6
    }

    /** 当前练身院快照（不可变，外部只读）。 */
    var state: PalaestraState = PalaestraState(
        spec = PalaestraSpec(trackLengthM = 0, terraceTiers = 0),
        tension = 0f,
        sunbaked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpalaestraStage = ReadingpalaestraStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpalaestraMark = ReadingpalaestraMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpalaestraStats = ReadingpalaestraStats.Empty
        private set

    /** 当前圈长（已钳制）。 */
    private var trackLengthM: Int = 0

    /** 当前层数（已钳制）。 */
    private var terraceTiers: Int = 0

    /** 是否已设跑道（判据⑥ Empty 口径）。 */
    private var trackKnown: Boolean = false

    /** 当前曝晒标记（快照回读）。 */
    private var sunbaked: Boolean = false

    /** 当前张力（快照回读）。 */
    private var tension: Float = 0f

    /** 上一条原始圈长；用于判据⑤幂等比对。 */
    private var rawTrack: Int? = null

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawTier: Int? = null

    /** 降级置位：发生过 clamped / sunbaked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpalaestraEvent): PalaestraState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpalaestraEvent.SetTrack -> onSetTrack(event.meters)
            is ReadingpalaestraEvent.SetTerraces -> onSetTerraces(event.tiers)
            ReadingpalaestraEvent.Reset -> onReset()
        }
    }

    private fun onSetTrack(meters: Int): PalaestraState {
        if (stage == ReadingpalaestraStage.Failed) {
            return reject()
        }
        trackKnown = true

        // 判据⑤：连同跑道同层数幂等，早退不改状态，避免重复累加曝晒 / 钳制计数。
        val idempotent = rawTrack != null && rawTrack == meters && rawTier != null && rawTier == terraceTiers
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpalaestraMark.IDEMPOTENT
            return publish()
        }

        val clamped = meters < TRACK_MIN || meters > TRACK_MAX
        trackLengthM = meters.coerceIn(TRACK_MIN, TRACK_MAX)
        rawTrack = meters
        rawTier = terraceTiers

        recomputeTension()
        sunbaked = terraceTiers > SUN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpalaestraMark.CLAMPED
            }
            sunbaked -> {
                degraded = true
                stats = stats.copy(sunbakedCount = stats.sunbakedCount + 1)
                lastMark = ReadingpalaestraMark.SUNBAKED
            }
            else -> lastMark = ReadingpalaestraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTerraces(tiers: Int): PalaestraState {
        if (stage == ReadingpalaestraStage.Failed) {
            return reject()
        }
        // 判据⑥：未设跑道时层数上报被拒，快照保持 Empty。
        if (!trackKnown) {
            return reject()
        }

        // 判据⑤：连同层数同跑道幂等，早退不改状态。
        val idempotent = rawTrack != null && rawTier != null && rawTier == tiers
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpalaestraMark.IDEMPOTENT
            return publish()
        }

        val clamped = tiers < TIER_MIN || tiers > TIER_MAX
        terraceTiers = tiers.coerceIn(TIER_MIN, TIER_MAX)
        rawTier = tiers

        recomputeTension()
        sunbaked = terraceTiers > SUN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpalaestraMark.CLAMPED
            }
            sunbaked -> {
                degraded = true
                stats = stats.copy(sunbakedCount = stats.sunbakedCount + 1)
                lastMark = ReadingpalaestraMark.SUNBAKED
            }
            else -> lastMark = ReadingpalaestraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalaestraState {
        trackLengthM = 0
        terraceTiers = 0
        trackKnown = false
        sunbaked = false
        tension = 0f
        rawTrack = null
        rawTier = null
        degraded = false
        stage = ReadingpalaestraStage.Empty
        reason = null
        lastMark = ReadingpalaestraMark.PLAIN
        return publish()
    }

    /** 判据③：张力 = min(1, 圈长/400×0.5 + 层数/10×0.5)，再钳到 [0, 1]。 */
    private fun recomputeTension() {
        val trackRatio = trackLengthM.toFloat() / TRACK_DIV
        val tierRatio = terraceTiers.toFloat() / TIER_DIV
        val rawTension = trackRatio * 0.5f + tierRatio * 0.5f
        tension = min(TENSION_MAX, rawTension.coerceIn(0f, TENSION_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingpalaestraStage.Failed) {
            return
        }
        stage = when {
            !trackKnown -> ReadingpalaestraStage.Empty
            degraded -> ReadingpalaestraStage.Degraded
            else -> ReadingpalaestraStage.Ready
        }
    }

    private fun reject(): PalaestraState {
        lastMark = ReadingpalaestraMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 预留收口：本包字段恒为 Int，公共事件不可达；仅契约对齐保留。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingpalaestraStage.Failed
        lastMark = ReadingpalaestraMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): PalaestraState {
        state = PalaestraState(
            spec = PalaestraSpec(trackLengthM = trackLengthM, terraceTiers = terraceTiers),
            tension = tension,
            sunbaked = sunbaked,
        )
        return state
    }
}

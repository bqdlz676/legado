package io.legado.app.core.host.readingpulpitum

import io.legado.app.core.host.readingpulpitum.PulpitumSpec
import io.legado.app.core.host.readingpulpitum.PulpitumState
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumEvent
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumMark
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumStage
import io.legado.app.core.host.readingpulpitum.ReadingpulpitumStats

/**
 * 读经台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，坡度 / 托数钳制与
 * 滑页判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① slopeDeg 钳到 [0, 45]，越界计 clamped。
 * - ② bracketCount 钳到 [1, 10]，越界计 clamped。
 * - ③ comfort = (45 − 坡度)/45×0.55 + 托数/10×0.45，取 min(1) 后钳到 [0,1]。
 * - ④ slopeDeg > 35 时 slipping=true，计 slipping。
 * - ⑤ 同 slope / brackets 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / slipping）/ Empty（未设坡度）/ Failed。
 */
class ReadingpulpitumHost {

    private companion object {
        /** 坡度下限（判据①）。 */
        const val SLOPE_MIN = 0

        /** 坡度上限（判据①）。 */
        const val SLOPE_MAX = 45

        /** 托数下限（判据②）。 */
        const val BRACKETS_MIN = 1

        /** 托数上限（判据②）。 */
        const val BRACKETS_MAX = 10

        /** 滑页阈值：坡度严格大于此值判 slipping（判据④）。 */
        const val SLIPPING_ABOVE = 35

        /** 坡度折合舒适度权重（判据③）。 */
        const val WEIGHT_SLOPE = 0.55f

        /** 托数折合舒适度权重（判据③）。 */
        const val WEIGHT_BRACKETS = 0.45f
    }

    /** 当前读经台快照（不可变，外部只读）；未设坡度时规格为零值。 */
    var state: PulpitumState = PulpitumState(
        spec = PulpitumSpec(slopeDeg = 0, bracketCount = 0),
        comfort = 0f,
        slipping = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpulpitumStage = ReadingpulpitumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpulpitumMark = ReadingpulpitumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpulpitumStats = ReadingpulpitumStats.Empty
        private set

    /** 当前坡度（度）；null 表示未设坡度（Empty）。 */
    private var slope: Int? = null

    /** 当前斗拱托数（判据②）。 */
    private var brackets: Int = 0

    /** 是否已设过坡度；未设落 Empty（判据⑥）。 */
    private var slopeSet: Boolean = false

    /** 托数是否已设过；用于区分首次下发与同值幂等。 */
    private var bracketsSet: Boolean = false

    /** 降级置位：发生过 clamped / slipping 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpulpitumEvent): PulpitumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpulpitumEvent.SetSlope -> onSetSlope(event.n)
            is ReadingpulpitumEvent.SetBrackets -> onSetBrackets(event.k)
            is ReadingpulpitumEvent.Reset -> onReset()
        }
    }

    private fun onSetSlope(raw: Int): PulpitumState {
        if (stage == ReadingpulpitumStage.Failed) {
            return reject()
        }
        val stored = slope
        if (slopeSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpulpitumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SLOPE_MIN || raw > SLOPE_MAX
        slope = raw.coerceIn(SLOPE_MIN, SLOPE_MAX)
        slopeSet = true
        val slipping = slippingOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (slipping) {
            degraded = true
            stats = stats.copy(slippingCount = stats.slippingCount + 1)
        }
        lastMark = when {
            slipping -> ReadingpulpitumMark.SLIPPING
            clamped -> ReadingpulpitumMark.CLAMPED
            else -> ReadingpulpitumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBrackets(raw: Int): PulpitumState {
        if (stage == ReadingpulpitumStage.Failed) {
            return reject()
        }
        if (bracketsSet && raw == brackets) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpulpitumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BRACKETS_MIN || raw > BRACKETS_MAX
        brackets = raw.coerceIn(BRACKETS_MIN, BRACKETS_MAX)
        bracketsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingpulpitumMark.CLAMPED else ReadingpulpitumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PulpitumState {
        slope = null
        brackets = 0
        slopeSet = false
        bracketsSet = false
        degraded = false
        reason = null
        stage = ReadingpulpitumStage.Empty
        lastMark = ReadingpulpitumMark.PLAIN
        return publish()
    }

    /** 舒适度：(45 − 坡度)/45×0.55 + 托数/10×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun comfortOf(): Float {
        val slopePart = (SLOPE_MAX.toFloat() - (slope ?: 0).toFloat()) / SLOPE_MAX.toFloat() * WEIGHT_SLOPE
        val bracketPart = brackets.toFloat() / BRACKETS_MAX.toFloat() * WEIGHT_BRACKETS
        val raw = minOf(1f, slopePart + bracketPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 滑页：坡度严格大于 35（判据④）。 */
    private fun slippingOf(): Boolean {
        val stored = slope ?: return false
        return stored > SLIPPING_ABOVE
    }

    private fun refreshStage() {
        if (stage == ReadingpulpitumStage.Failed) {
            return
        }
        stage = when {
            !slopeSet -> ReadingpulpitumStage.Empty
            degraded -> ReadingpulpitumStage.Degraded
            else -> ReadingpulpitumStage.Ready
        }
    }

    private fun reject(): PulpitumState {
        lastMark = ReadingpulpitumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingpulpitumStage.Failed
        lastMark = ReadingpulpitumMark.INVALID
    }

    private fun publish(): PulpitumState {
        val spec = PulpitumSpec(slopeDeg = slope ?: 0, bracketCount = brackets)
        state = PulpitumState(spec = spec, comfort = comfortOf(), slipping = slippingOf())
        return state
    }
}

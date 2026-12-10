package io.legado.app.core.host.readingsolarium

import io.legado.app.core.host.readingsolarium.ReadingsolariumEvent
import io.legado.app.core.host.readingsolarium.ReadingsolariumMark
import io.legado.app.core.host.readingsolarium.ReadingsolariumStage
import io.legado.app.core.host.readingsolarium.ReadingsolariumStats
import io.legado.app.core.host.readingsolarium.SolariumSpec
import io.legado.app.core.host.readingsolarium.SolariumState

/**
 * 晒台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，晒台宽 / 遮篷数钳制与
 * 刺眼判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① terraceMm 钳到 [1200, 6000]，越界计 clamped。
 * - ② awnings 钳到 [0, 8]，越界计 clamped。
 * - ③ glare = 晒台宽/6000×0.6 + (8 − 遮篷数)/8×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ glare > 0.8f 时 harsh=true，计 harsh；刺眼判定需两维齐套，且只在 false→true
 *   跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同 terrace / awnings 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / harsh）/ Empty（未设晒台宽）/ Failed；awnings 先于 terrace 判 rejected。
 */
class ReadingsolariumHost {

    private companion object {
        /** 晒台宽下限（判据①）。 */
        const val TERRACE_MIN = 1200

        /** 晒台宽上限（判据①）。 */
        const val TERRACE_MAX = 6000

        /** 遮篷数下限（判据②）。 */
        const val AWNINGS_MIN = 0

        /** 遮篷数上限（判据②）。 */
        const val AWNINGS_MAX = 8

        /** 晒台宽折合基准：6000mm 时晒台项为 1（判据③）。 */
        const val TERRACE_BASE = 6000f

        /** 遮篷数折合基准：8 顶时遮篷项为 1（判据③）。 */
        const val AWNINGS_BASE = 8f

        /** 刺眼阈值：光感强度严格大于此值判 harsh（判据④）。 */
        const val HARSH_ABOVE = 0.8f

        /** 晒台宽折合光感权重（判据③）。 */
        const val WEIGHT_TERRACE = 0.6f

        /** 遮篷数折合光感权重（判据③）。 */
        const val WEIGHT_AWNINGS = 0.4f
    }

    /** 当前晒台快照（不可变，外部只读）；未设晒台宽时规格为零值。 */
    var state: SolariumState = SolariumState(
        spec = SolariumSpec(terraceMm = 0, awnings = 0),
        glare = 0f,
        harsh = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingsolariumStage = ReadingsolariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingsolariumMark = ReadingsolariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingsolariumStats = ReadingsolariumStats.Empty
        private set

    /** 当前晒台宽；null 表示未设晒台宽（Empty）。 */
    private var terrace: Int? = null

    /** 当前遮篷数（判据②）。 */
    private var awnings: Int = AWNINGS_MIN

    /** 是否已设过晒台宽；未设落 Empty（判据⑥）。 */
    private var terraceSet: Boolean = false

    /** 遮篷数是否已设过；用于区分首次下发与同值幂等。 */
    private var awningsSet: Boolean = false

    /** 当前刺眼标记（快照回读）。 */
    private var harsh: Boolean = false

    /** 降级置位：发生过 clamped / harsh 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingsolariumEvent): SolariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingsolariumEvent.SetTerrace -> onSetTerrace(event.mm)
            is ReadingsolariumEvent.SetAwnings -> onSetAwnings(event.n)
            is ReadingsolariumEvent.Reset -> onReset()
        }
    }

    private fun onSetTerrace(raw: Int): SolariumState {
        if (stage == ReadingsolariumStage.Failed) {
            return reject()
        }
        val stored = terrace
        if (terraceSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingsolariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TERRACE_MIN || raw > TERRACE_MAX
        terrace = raw.coerceIn(TERRACE_MIN, TERRACE_MAX)
        terraceSet = true
        // 判据④：次维（遮篷数）未上报时不据默认零值判刺眼；齐套后按 false→true 跃迁落账一次。
        val wasHarsh = harsh
        val harshNow = awningsSet && glareOf() > HARSH_ABOVE
        harsh = harshNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (harshNow) {
            degraded = true
            if (!wasHarsh) {
                stats = stats.copy(harshCount = stats.harshCount + 1)
            }
        }
        lastMark = when {
            harshNow -> ReadingsolariumMark.HARSH
            clamped -> ReadingsolariumMark.CLAMPED
            else -> ReadingsolariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAwnings(raw: Int): SolariumState {
        if (stage == ReadingsolariumStage.Failed) {
            return reject()
        }
        if (!terraceSet) {
            return reject()
        }
        if (awningsSet && raw == awnings) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingsolariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < AWNINGS_MIN || raw > AWNINGS_MAX
        awnings = raw.coerceIn(AWNINGS_MIN, AWNINGS_MAX)
        awningsSet = true
        val wasHarsh = harsh
        val harshNow = glareOf() > HARSH_ABOVE
        harsh = harshNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (harshNow) {
            degraded = true
            if (!wasHarsh) {
                stats = stats.copy(harshCount = stats.harshCount + 1)
            }
        }
        lastMark = when {
            harshNow -> ReadingsolariumMark.HARSH
            clamped -> ReadingsolariumMark.CLAMPED
            else -> ReadingsolariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SolariumState {
        terrace = null
        awnings = AWNINGS_MIN
        terraceSet = false
        awningsSet = false
        harsh = false
        degraded = false
        reason = null
        stage = ReadingsolariumStage.Empty
        lastMark = ReadingsolariumMark.PLAIN
        return publish()
    }

    /** 光感强度：晒台宽/6000×0.6 + (8 − 遮篷数)/8×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun glareOf(): Float {
        val terracePart = (terrace ?: 0).toFloat() / TERRACE_BASE * WEIGHT_TERRACE
        val awningsPart = (AWNINGS_BASE - awnings).toFloat() / AWNINGS_BASE * WEIGHT_AWNINGS
        val raw = minOf(1f, terracePart + awningsPart)
        return raw.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ReadingsolariumStage.Failed) {
            return
        }
        stage = when {
            !terraceSet -> ReadingsolariumStage.Empty
            degraded -> ReadingsolariumStage.Degraded
            else -> ReadingsolariumStage.Ready
        }
    }

    private fun reject(): SolariumState {
        lastMark = ReadingsolariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingsolariumStage.Failed
        lastMark = ReadingsolariumMark.INVALID
    }

    private fun publish(): SolariumState {
        val spec = SolariumSpec(terraceMm = terrace ?: 0, awnings = awnings)
        state = SolariumState(spec = spec, glare = glareOf(), harsh = terraceSet && harsh)
        return state
    }
}

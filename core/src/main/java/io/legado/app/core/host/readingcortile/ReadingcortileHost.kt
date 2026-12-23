package io.legado.app.core.host.readingcortile

import io.legado.app.core.host.readingcortile.CortileSpec
import io.legado.app.core.host.readingcortile.CortileState
import io.legado.app.core.host.readingcortile.ReadingcortileEvent
import io.legado.app.core.host.readingcortile.ReadingcortileMark
import io.legado.app.core.host.readingcortile.ReadingcortileStage
import io.legado.app.core.host.readingcortile.ReadingcortileStats
import kotlin.math.min

/**
 * 阅读内院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，露天比 / 回廊深钳制、
 * 适宜度折算与阴湿判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① openSkyRatio 钳到 [0, 1]，越界计 clamped。
 * - ② arcadeDepthDp 钳到 [200, 1200]，越界计 clamped。
 * - ③ suitability = min(1, openSkyRatio×0.6 + (1 − arcadeDepthDp/1200)×0.4)，钳到 [0, 1]。
 * - ④ openSkyRatio < 0.15 时 damp=true，计 damp。
 * - ⑤ 同比同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / damp）/ Empty（未设露天比）/ Failed。
 */
class ReadingcortileHost {

    private companion object {
        /** 露天比下限（判据①）。 */
        const val SKY_MIN = 0f

        /** 露天比上限（判据①）。 */
        const val SKY_MAX = 1f

        /** 回廊深下限（dp，判据②）。 */
        const val ARCADE_MIN = 200f

        /** 回廊深上限（dp，判据②）。 */
        const val ARCADE_MAX = 1200f

        /** 回廊深满档基准：1200dp 时回廊比为 1（判据③）。 */
        const val ARCADE_BASE = 1200f

        /** 露天比项权重（判据③）。 */
        const val SKY_WEIGHT = 0.6f

        /** 回廊深项权重（判据③）。 */
        const val ARCADE_WEIGHT = 0.4f

        /** 适宜度下限（判据③）。 */
        const val SUIT_MIN = 0f

        /** 适宜度上限（判据③）。 */
        const val SUIT_MAX = 1f

        /** 阴湿闸门：露天比严格小于 0.15 才阴湿（判据④）。 */
        const val DAMP_GATE = 0.15f
    }

    /** 当前内院快照（不可变，外部只读）。 */
    var state: CortileState = CortileState(
        spec = CortileSpec(openSkyRatio = 0f, arcadeDepthDp = ARCADE_MIN),
        suitability = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcortileStage = ReadingcortileStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcortileMark = ReadingcortileMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcortileStats = ReadingcortileStats.Empty
        private set

    /** 当前露天比（已钳制）。 */
    private var openSkyRatio: Float = 0f

    /** 当前回廊深（已钳制）。 */
    private var arcadeDepthDp: Float = ARCADE_MIN

    /** 是否已设露天比（判据⑥ Empty 口径）。 */
    private var skyKnown: Boolean = false

    /** 是否已设回廊深；未设前默认 200dp 不触发阴湿标记，避免空数据误报。 */
    private var arcadeKnown: Boolean = false

    /** 当前阴湿标记（快照回读）。 */
    private var damp: Boolean = false

    /** 当前适宜度（快照回读）。 */
    private var suitability: Float = 0f

    /** 上一条原始露天比；用于判据⑤幂等比对。 */
    private var rawSky: Float? = null

    /** 上一条原始回廊深；用于判据⑤幂等比对。 */
    private var rawArcade: Float? = null

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcortileEvent): CortileState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcortileEvent.SetSky -> onSetSky(event.r)
            is ReadingcortileEvent.SetArcade -> onSetArcade(event.d)
            ReadingcortileEvent.Reset -> onReset()
        }
    }

    private fun onSetSky(r: Float): CortileState {
        if (stage == ReadingcortileStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("露天比非有限值：$r")
            return state
        }
        skyKnown = true

        // 判据⑤：连续同比同深幂等，早退不改状态，避免重复累加阴湿 / 钳制计数。
        val idempotent = rawSky != null && rawSky == r && rawArcade != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcortileMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < SKY_MIN || r > SKY_MAX
        openSkyRatio = r.coerceIn(SKY_MIN, SKY_MAX)
        rawSky = r

        recomputeSuitability()
        damp = openSkyRatio < DAMP_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcortileMark.CLAMPED
            }
            damp -> {
                degraded = true
                stats = stats.copy(dampCount = stats.dampCount + 1)
                lastMark = ReadingcortileMark.DAMP
            }
            else -> lastMark = ReadingcortileMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetArcade(d: Float): CortileState {
        if (stage == ReadingcortileStage.Failed) {
            return reject()
        }
        // 判据⑥：未设露天比时回廊深上报被拒，快照保持 Empty。
        if (!skyKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("回廊深非有限值：$d")
            return state
        }
        arcadeKnown = true

        // 判据⑤：连续同深同比幂等，早退不改状态。
        val idempotent = rawSky != null && rawArcade != null && rawArcade == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcortileMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < ARCADE_MIN || d > ARCADE_MAX
        arcadeDepthDp = d.coerceIn(ARCADE_MIN, ARCADE_MAX)
        rawArcade = d

        recomputeSuitability()
        // 阴湿由露天比维度判定：回廊事件只回读快照标记，不重复累计阴湿计数，避免同态双计。
        damp = openSkyRatio < DAMP_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingcortileMark.CLAMPED
        } else {
            lastMark = ReadingcortileMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：适宜度 = min(1, 露天比×0.6 + (1 − 回廊深/1200)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSuitability() {
        val skyPart = openSkyRatio * SKY_WEIGHT
        val arcadePart = (ARCADE_BASE - arcadeDepthDp) / ARCADE_BASE * ARCADE_WEIGHT
        val rawSuit = skyPart + arcadePart
        suitability = min(SUIT_MAX, rawSuit.coerceIn(SUIT_MIN, SUIT_MAX))
    }

    private fun onReset(): CortileState {
        openSkyRatio = 0f
        arcadeDepthDp = ARCADE_MIN
        skyKnown = false
        arcadeKnown = false
        damp = false
        suitability = 0f
        rawSky = null
        rawArcade = null
        degraded = false
        stage = ReadingcortileStage.Empty
        reason = null
        lastMark = ReadingcortileMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcortileStage.Failed) {
            return
        }
        stage = when {
            !skyKnown -> ReadingcortileStage.Empty
            degraded -> ReadingcortileStage.Degraded
            else -> ReadingcortileStage.Ready
        }
    }

    private fun reject(): CortileState {
        lastMark = ReadingcortileMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingcortileStage.Failed
        lastMark = ReadingcortileMark.INVALID
    }

    private fun publish(): CortileState {
        state = CortileState(
            spec = CortileSpec(openSkyRatio = openSkyRatio, arcadeDepthDp = arcadeDepthDp),
            suitability = suitability,
            damp = damp,
        )
        return state
    }
}

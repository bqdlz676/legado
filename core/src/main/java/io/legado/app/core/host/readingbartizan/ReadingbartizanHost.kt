package io.legado.app.core.host.readingbartizan

import io.legado.app.core.host.readingbartizan.BartizanSpec
import io.legado.app.core.host.readingbartizan.BartizanState
import io.legado.app.core.host.readingbartizan.ReadingbartizanEvent
import io.legado.app.core.host.readingbartizan.ReadingbartizanMark
import io.legado.app.core.host.readingbartizan.ReadingbartizanStage
import io.legado.app.core.host.readingbartizan.ReadingbartizanStats
import kotlin.math.min

/**
 * 阅读角楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，悬挑 / 望孔钳制、
 * 瞭望视野折算与孤悬判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① corbelProjectionDp 钳到 [100, 700]，越界计 clamped。
 * - ② embrasureCount 钳到 [0, 8]，越界计 clamped。
 * - ③ lookout = min(1, projection/700 × 0.5 + embrasures/8 × 0.5)，钳到 [0, 1]。
 * - ④ projection > 600 且 embrasures < 2 时 precarious=true，计 precarious。
 * - ⑤ 同悬挑同望孔幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / precarious）/ Empty（未设悬挑）/ Failed。
 */
class ReadingbartizanHost {

    private companion object {
        /** 悬挑下限（判据①）。 */
        const val PROJ_MIN = 100f

        /** 悬挑上限（判据①）。 */
        const val PROJ_MAX = 700f

        /** 望孔数下限（判据②）。 */
        const val EMB_MIN = 0

        /** 望孔数上限（判据②）。 */
        const val EMB_MAX = 8

        /** 悬挑折算基准：700dp 时悬挑比为 1（判据③）。 */
        const val PROJ_DIV = 700f

        /** 望孔折算基准：8 孔时望孔比为 1（判据③）。 */
        const val EMB_DIV = 8f

        /** 悬挑折算权重（判据③）。 */
        const val PROJ_WEIGHT = 0.5f

        /** 望孔折算权重（判据③）。 */
        const val EMB_WEIGHT = 0.5f

        /** 瞭望下限（判据③）。 */
        const val LOOKOUT_MIN = 0f

        /** 瞭望上限（判据③）。 */
        const val LOOKOUT_MAX = 1f

        /** 孤悬悬挑阈值：悬挑严格大于该值且望孔不足才判孤悬（判据④）。 */
        const val PRECARIOUS_PROJ = 600f

        /** 孤悬望孔阈值：望孔严格小于该值才判孤悬（判据④）。 */
        const val PRECARIOUS_EMB = 2
    }

    /** 当前角楼快照（不可变，外部只读）。 */
    var state: BartizanState = BartizanState(
        spec = BartizanSpec(corbelProjectionDp = 0f, embrasureCount = 0),
        lookout = 0f,
        precarious = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbartizanStage = ReadingbartizanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbartizanMark = ReadingbartizanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbartizanStats = ReadingbartizanStats.Empty
        private set

    /** 当前楼体悬挑（已钳制）。 */
    private var corbelProjectionDp: Float = 0f

    /** 当前望孔数（已钳制）。 */
    private var embrasureCount: Int = 0

    /** 是否已设悬挑（判据⑥ Empty 口径）。 */
    private var projectionKnown: Boolean = false

    /** 是否已设望孔；未设前不触发孤悬标记，避免空数据误报。 */
    private var embrasuresKnown: Boolean = false

    /** 当前孤悬标记（快照回读）。 */
    private var precarious: Boolean = false

    /** 当前瞭望视野（快照回读）。 */
    private var lookout: Float = 0f

    /** 上一条原始悬挑；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 上一条原始望孔；用于判据⑤幂等比对。 */
    private var rawEmbrasures: Int? = null

    /** 降级置位：发生过 clamped / precarious 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbartizanEvent): BartizanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbartizanEvent.SetProjection -> onSetProjection(event.p)
            is ReadingbartizanEvent.SetEmbrasures -> onSetEmbrasures(event.n)
            ReadingbartizanEvent.Reset -> onReset()
        }
    }

    private fun onSetProjection(p: Float): BartizanState {
        if (stage == ReadingbartizanStage.Failed) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("悬挑非有限值：$p")
            return state
        }
        projectionKnown = true

        // 判据⑤：连续同悬挑幂等，早退不改状态，避免重复累加孤悬 / 钳制计数。
        val idempotent = rawProjection != null && rawProjection == p
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbartizanMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PROJ_MIN || p > PROJ_MAX
        corbelProjectionDp = p.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProjection = p
        rawEmbrasures = embrasureCount

        recomputeLookout()
        // 孤悬归属望孔维度：悬挑事件只回读快照标记，不重复累计孤悬计数，避免同态双计。
        precarious = embrasuresKnown && corbelProjectionDp > PRECARIOUS_PROJ && embrasureCount < PRECARIOUS_EMB
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbartizanMark.CLAMPED
            }
            precarious -> {
                lastMark = ReadingbartizanMark.PRECARIOUS
            }
            else -> lastMark = ReadingbartizanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetEmbrasures(n: Int): BartizanState {
        if (stage == ReadingbartizanStage.Failed) {
            return reject()
        }
        // 判据⑥：未设悬挑时望孔上报被拒，快照保持 Empty。
        if (!projectionKnown) {
            return reject()
        }

        // 判据⑤：连续同望孔幂等，早退不改状态。
        val idempotent = rawEmbrasures != null && rawEmbrasures == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbartizanMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < EMB_MIN || n > EMB_MAX
        embrasureCount = n.coerceIn(EMB_MIN, EMB_MAX)
        embrasuresKnown = true
        rawEmbrasures = n
        rawProjection = corbelProjectionDp

        recomputeLookout()
        precarious = corbelProjectionDp > PRECARIOUS_PROJ && embrasureCount < PRECARIOUS_EMB
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbartizanMark.CLAMPED
            }
            precarious -> {
                degraded = true
                stats = stats.copy(precariousCount = stats.precariousCount + 1)
                lastMark = ReadingbartizanMark.PRECARIOUS
            }
            else -> lastMark = ReadingbartizanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BartizanState {
        corbelProjectionDp = 0f
        embrasureCount = 0
        projectionKnown = false
        embrasuresKnown = false
        precarious = false
        lookout = 0f
        rawProjection = null
        rawEmbrasures = null
        degraded = false
        stage = ReadingbartizanStage.Empty
        reason = null
        lastMark = ReadingbartizanMark.PLAIN
        return publish()
    }

    /** 判据③：瞭望 = min(1, 悬挑/700×0.5 + 望孔/8×0.5)，再钳到 [0, 1]。 */
    private fun recomputeLookout() {
        val projPart = corbelProjectionDp / PROJ_DIV * PROJ_WEIGHT
        val embPart = embrasureCount.toFloat() / EMB_DIV * EMB_WEIGHT
        val rawValue = projPart + embPart
        lookout = min(1f, rawValue).coerceIn(LOOKOUT_MIN, LOOKOUT_MAX)
    }

    private fun refreshStage() {
        if (stage == ReadingbartizanStage.Failed) {
            return
        }
        stage = when {
            !projectionKnown -> ReadingbartizanStage.Empty
            degraded -> ReadingbartizanStage.Degraded
            else -> ReadingbartizanStage.Ready
        }
    }

    private fun reject(): BartizanState {
        lastMark = ReadingbartizanMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingbartizanStage.Failed
        lastMark = ReadingbartizanMark.INVALID
    }

    private fun publish(): BartizanState {
        state = BartizanState(
            spec = BartizanSpec(corbelProjectionDp = corbelProjectionDp, embrasureCount = embrasureCount),
            lookout = lookout,
            precarious = precarious,
        )
        return state
    }
}

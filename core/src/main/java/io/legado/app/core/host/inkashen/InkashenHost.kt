package io.legado.app.core.host.inkashen

import io.legado.app.core.host.inkashen.AshenSpec
import io.legado.app.core.host.inkashen.AshenState
import io.legado.app.core.host.inkashen.InkashenEvent
import io.legado.app.core.host.inkashen.InkashenMark
import io.legado.app.core.host.inkashen.InkashenStage
import io.legado.app.core.host.inkashen.InkashenStats
import kotlin.math.min

/**
 * 墨灰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，覆盖比 / 冷度钳制、
 * 萧索折算与死灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ashCoverRatio 钳到 [0, 1]，越界计 clamped。
 * - ② inkColdness 钳到 [0, 1]，越界计 clamped。
 * - ③ desolation = min(1, cover×0.5 + coldness×0.5)，钳到 [0, 1]。
 * - ④ desolation > 0.85 时 deadGray=true，计 deadGray。
 * - ⑤ 同覆盖同冷度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / deadGray）/ Empty（未设覆盖比）/ Failed。
 */
class InkashenHost {

    private companion object {
        /** 覆盖比下限（判据①）。 */
        const val COVER_MIN = 0f

        /** 覆盖比上限（判据①）。 */
        const val COVER_MAX = 1f

        /** 冷度下限（判据②）。 */
        const val COLD_MIN = 0f

        /** 冷度上限（判据②）。 */
        const val COLD_MAX = 1f

        /** 覆盖项权重（判据③）。 */
        const val COVER_WEIGHT = 0.5f

        /** 冷度项权重（判据③）。 */
        const val COLD_WEIGHT = 0.5f

        /** 萧索下限（判据③）。 */
        const val DESOL_MIN = 0f

        /** 萧索上限（判据③）。 */
        const val DESOL_MAX = 1f

        /** 死灰闸门：萧索严格大于 0.85（判据④）。 */
        const val DEAD_GRAY_GATE = 0.85f
    }

    /** 当前墨灰快照（不可变，外部只读）。 */
    var state: AshenState = AshenState(
        spec = AshenSpec(ashCoverRatio = 0f, inkColdness = 0f),
        desolation = 0f,
        deadGray = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkashenStage = InkashenStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkashenMark = InkashenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkashenStats = InkashenStats.Empty
        private set

    /** 当前灰面覆盖比（已钳制）。 */
    private var cover: Float = 0f

    /** 当前墨冷度（已钳制）。 */
    private var coldness: Float = 0f

    /** 是否已设覆盖比（判据⑥ Empty 口径）。 */
    private var coverKnown: Boolean = false

    /** 当前死灰标记（快照回读）。 */
    private var deadGray: Boolean = false

    /** 当前萧索程度（快照回读）。 */
    private var desolation: Float = 0f

    /** 上一条原始覆盖比；用于判据⑤幂等比对。 */
    private var rawCover: Float? = null

    /** 上一条原始冷度；用于判据⑤幂等比对。 */
    private var rawCold: Float? = null

    /** 降级置位：发生过 clamped / deadGray 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkashenEvent): AshenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkashenEvent.SetCover -> onSetCover(event.c)
            is InkashenEvent.SetColdness -> onSetColdness(event.k)
            InkashenEvent.Reset -> onReset()
        }
    }

    private fun onSetCover(c: Float): AshenState {
        if (stage == InkashenStage.Failed) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("灰面覆盖比非有限值：$c")
            return state
        }
        coverKnown = true

        // 判据⑤：连续同覆盖同冷度幂等，早退不改状态，避免重复累加死灰 / 钳制计数。
        val idempotent = rawCover != null && rawCover == c && rawCold != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkashenMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < COVER_MIN || c > COVER_MAX
        cover = c.coerceIn(COVER_MIN, COVER_MAX)
        rawCover = c

        recomputeDesolation()
        refreshDeadGray()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkashenMark.CLAMPED
            }
            deadGray -> {
                degraded = true
                lastMark = InkashenMark.DEAD_GRAY
            }
            else -> lastMark = InkashenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetColdness(k: Float): AshenState {
        if (stage == InkashenStage.Failed) {
            return reject()
        }
        if (k.isNaN() || k.isInfinite()) {
            fail("墨冷度非有限值：$k")
            return state
        }
        // 判据⑥：未设覆盖比时冷度上报被拒，快照保持 Empty。
        if (!coverKnown) {
            return reject()
        }

        // 判据⑤：连续同冷度同覆盖幂等，早退不改状态。
        val idempotent = rawCover != null && rawCold != null && rawCold == k
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkashenMark.IDEMPOTENT
            return publish()
        }

        val clamped = k < COLD_MIN || k > COLD_MAX
        coldness = k.coerceIn(COLD_MIN, COLD_MAX)
        rawCold = k

        recomputeDesolation()
        refreshDeadGray()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkashenMark.CLAMPED
        } else if (deadGray) {
            lastMark = InkashenMark.DEAD_GRAY
        } else {
            lastMark = InkashenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：萧索 = min(1, cover×0.5 + coldness×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDesolation() {
        val coverPart = cover * COVER_WEIGHT
        val coldPart = coldness * COLD_WEIGHT
        val rawDesol = coverPart + coldPart
        desolation = min(DESOL_MAX, rawDesol.coerceIn(DESOL_MIN, DESOL_MAX))
    }

    /** 判据④：萧索 > 0.85 判死灰；仅在 false→true 跃迁时落账，避免同态双计。 */
    private fun refreshDeadGray() {
        val nextDead = desolation > DEAD_GRAY_GATE
        if (nextDead && !deadGray) {
            degraded = true
            stats = stats.copy(deadGrayCount = stats.deadGrayCount + 1)
        }
        deadGray = nextDead
    }

    private fun onReset(): AshenState {
        cover = 0f
        coldness = 0f
        coverKnown = false
        deadGray = false
        desolation = 0f
        rawCover = null
        rawCold = null
        degraded = false
        stage = InkashenStage.Empty
        reason = null
        lastMark = InkashenMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkashenStage.Failed) {
            return
        }
        stage = when {
            !coverKnown -> InkashenStage.Empty
            degraded -> InkashenStage.Degraded
            else -> InkashenStage.Ready
        }
    }

    private fun reject(): AshenState {
        lastMark = InkashenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkashenStage.Failed
        lastMark = InkashenMark.INVALID
    }

    private fun publish(): AshenState {
        state = AshenState(
            spec = AshenSpec(ashCoverRatio = cover, inkColdness = coldness),
            desolation = desolation,
            deadGray = deadGray,
        )
        return state
    }
}

package io.legado.app.core.host.inkchineseink

import io.legado.app.core.host.inkchineseink.ChineseinkSpec
import io.legado.app.core.host.inkchineseink.ChineseinkState
import io.legado.app.core.host.inkchineseink.InkchineseinkEvent
import io.legado.app.core.host.inkchineseink.InkchineseinkMark
import io.legado.app.core.host.inkchineseink.InkchineseinkStage
import io.legado.app.core.host.inkchineseink.InkchineseinkStats
import kotlin.math.min

/**
 * 中国墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，松烟 / 胶浓钳制、
 * 沉静折算与滞笔判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sootRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueRichness 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 松烟×0.75 + 胶浓×0.25)，钳到 [0, 1]。
 * - ④ glueRichness > 0.8 时 sluggish=true，计 sluggish。
 * - ⑤ 同烟同胶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sluggish）/ Empty（未设松烟）/ Failed。
 */
class InkchineseinkHost {

    private companion object {
        /** 松烟比例下限（判据①）。 */
        const val SOOT_MIN = 0f

        /** 松烟比例上限（判据①）。 */
        const val SOOT_MAX = 1f

        /** 松烟项权重（判据③）。 */
        const val SOOT_WEIGHT = 0.75f

        /** 胶浓下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶浓上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 胶浓项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.25f

        /** 沉静归一下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 沉静归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 滞笔闸门：胶浓严格大于 0.8 才判滞笔（判据④）。 */
        const val SLUGGISH_GATE = 0.8f
    }

    /** 当前中国墨快照（不可变，外部只读）。 */
    var state: ChineseinkState = ChineseinkState(
        spec = ChineseinkSpec(sootRatio = SOOT_MIN, glueRichness = GLUE_MIN),
        depth = 0f,
        sluggish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkchineseinkStage = InkchineseinkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkchineseinkMark = InkchineseinkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkchineseinkStats = InkchineseinkStats.Empty
        private set

    /** 当前松烟比例（已钳制）。 */
    private var soot: Float = SOOT_MIN

    /** 当前胶浓（已钳制）。 */
    private var glue: Float = GLUE_MIN

    /** 是否已设松烟（判据⑥ Empty 口径）。 */
    private var sootKnown: Boolean = false

    /** 是否已设胶浓；未设前不触发滞笔标记，避免空数据误报。 */
    private var glueKnown: Boolean = false

    /** 当前滞笔标记（快照回读）。 */
    private var sluggish: Boolean = false

    /** 当前墨色沉静度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始松烟比例；用于判据⑤幂等比对。 */
    private var rawSoot: Float? = null

    /** 上一条原始胶浓；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / sluggish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkchineseinkEvent): ChineseinkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkchineseinkEvent.SetSoot -> onSetSoot(event.v)
            is InkchineseinkEvent.SetGlue -> onSetGlue(event.v)
            InkchineseinkEvent.Reset -> onReset()
        }
    }

    private fun onSetSoot(v: Float): ChineseinkState {
        if (stage == InkchineseinkStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("松烟比例非有限值：$v")
            return state
        }
        sootKnown = true

        // 判据⑤：连续同烟同胶幂等，早退不改状态，避免重复累加滞笔 / 钳制计数。
        val idempotent = rawSoot != null && rawSoot == v && rawGlue != null && rawGlue == glue
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchineseinkMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SOOT_MIN || v > SOOT_MAX
        soot = v.coerceIn(SOOT_MIN, SOOT_MAX)
        rawSoot = v
        rawGlue = glue

        recomputeDepth()
        // 滞笔由胶浓闸门判定：松烟事件只回读快照标记，不重复累计滞笔计数，避免同态双计。
        sluggish = glueKnown && glue > SLUGGISH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkchineseinkMark.CLAMPED
        } else {
            lastMark = InkchineseinkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(v: Float): ChineseinkState {
        if (stage == InkchineseinkStage.Failed) {
            return reject()
        }
        // 判据⑥：未设松烟时胶浓上报被拒，快照保持 Empty。
        if (!sootKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶法浓淡非有限值：$v")
            return state
        }
        glueKnown = true

        // 判据⑤：连续同胶同烟幂等，早退不改状态。
        val idempotent = rawSoot != null && rawGlue != null && rawGlue == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkchineseinkMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < GLUE_MIN || v > GLUE_MAX
        glue = v.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = v

        recomputeDepth()
        sluggish = glue > SLUGGISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkchineseinkMark.CLAMPED
            }
            sluggish -> {
                degraded = true
                stats = stats.copy(sluggishCount = stats.sluggishCount + 1)
                lastMark = InkchineseinkMark.SLUGGISH
            }
            else -> lastMark = InkchineseinkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉静 = min(1, 松烟×0.75 + 胶浓×0.25)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val sootPart = soot * SOOT_WEIGHT
        val gluePart = glue * GLUE_WEIGHT
        val rawDepth = sootPart + gluePart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): ChineseinkState {
        soot = SOOT_MIN
        glue = GLUE_MIN
        sootKnown = false
        glueKnown = false
        sluggish = false
        depth = 0f
        rawSoot = null
        rawGlue = null
        degraded = false
        stage = InkchineseinkStage.Empty
        reason = null
        lastMark = InkchineseinkMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkchineseinkStage.Failed) {
            return
        }
        stage = when {
            !sootKnown -> InkchineseinkStage.Empty
            degraded -> InkchineseinkStage.Degraded
            else -> InkchineseinkStage.Ready
        }
    }

    private fun reject(): ChineseinkState {
        lastMark = InkchineseinkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkchineseinkStage.Failed
        lastMark = InkchineseinkMark.INVALID
    }

    private fun publish(): ChineseinkState {
        state = ChineseinkState(
            spec = ChineseinkSpec(sootRatio = soot, glueRichness = glue),
            depth = depth,
            sluggish = sluggish,
        )
        return state
    }
}

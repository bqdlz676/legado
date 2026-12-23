package io.legado.app.core.host.inkrouge

import io.legado.app.core.host.inkrouge.InkrougeEvent
import io.legado.app.core.host.inkrouge.InkrougeMark
import io.legado.app.core.host.inkrouge.InkrougeStage
import io.legado.app.core.host.inkrouge.InkrougeStats
import io.legado.app.core.host.inkrouge.RougeSpec
import io.legado.app.core.host.inkrouge.RougeState
import kotlin.math.min

/**
 * 胭脂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，朱砂 / 胶浓度钳制、
 * 艳度折算与淤滞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cinnabarRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueConcentration 钳到 [0, 1]，越界计 clamped。
 * - ③ vividness = min(1, 朱砂×0.7 + (1 − 胶浓度)×0.3)，钳到 [0, 1]。
 * - ④ glueConcentration > 0.8 时 sluggish=true，计 sluggish。
 * - ⑤ 同比同胶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sluggish）/ Empty（未设朱砂）/ Failed。
 */
class InkrougeHost {

    private companion object {
        /** 朱砂比例下限（判据①）。 */
        const val CINNABAR_MIN = 0f

        /** 朱砂比例上限（判据①）。 */
        const val CINNABAR_MAX = 1f

        /** 胶浓度下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶浓度上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 朱砂项权重（判据③）。 */
        const val CINNABAR_WEIGHT = 0.7f

        /** 胶项权重（判据③）。 */
        const val GLUE_WEIGHT = 0.3f

        /** 艳度下限（判据③）。 */
        const val VIVID_MIN = 0f

        /** 艳度上限（判据③）。 */
        const val VIVID_MAX = 1f

        /** 淤滞闸门：胶浓度严格大于 0.8 才判淤滞（判据④）。 */
        const val SLUGGISH_GATE = 0.8f
    }

    /** 当前胭脂墨快照（不可变，外部只读）。 */
    var state: RougeState = RougeState(
        spec = RougeSpec(cinnabarRatio = CINNABAR_MIN, glueConcentration = GLUE_MIN),
        vividness = 0f,
        sluggish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkrougeStage = InkrougeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkrougeMark = InkrougeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkrougeStats = InkrougeStats.Empty
        private set

    /** 当前朱砂比例（已钳制）。 */
    private var cinnabar: Float = CINNABAR_MIN

    /** 当前胶浓度（已钳制）。 */
    private var glue: Float = GLUE_MIN

    /** 是否已设朱砂（判据⑥ Empty 口径）。 */
    private var cinnabarKnown: Boolean = false

    /** 是否已设胶浓度；未设前不触发淤滞标记，避免空数据误报。 */
    private var glueKnown: Boolean = false

    /** 当前淤滞标记（快照回读）。 */
    private var sluggish: Boolean = false

    /** 当前艳度（快照回读）。 */
    private var vividness: Float = 0f

    /** 上一条原始朱砂比例；用于判据⑤幂等比对。 */
    private var rawCinnabar: Float? = null

    /** 上一条原始胶浓度；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / sluggish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkrougeEvent): RougeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkrougeEvent.SetCinnabar -> onSetCinnabar(event.r)
            is InkrougeEvent.SetGlue -> onSetGlue(event.c)
            InkrougeEvent.Reset -> onReset()
        }
    }

    private fun onSetCinnabar(r: Float): RougeState {
        if (stage == InkrougeStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("朱砂比例非有限值：$r")
            return state
        }
        cinnabarKnown = true

        // 判据⑤：连续同比同胶幂等，早退不改状态，避免重复累加淤滞 / 钳制计数。
        val idempotent = rawCinnabar != null && rawCinnabar == r && rawGlue != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkrougeMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < CINNABAR_MIN || r > CINNABAR_MAX
        cinnabar = r.coerceIn(CINNABAR_MIN, CINNABAR_MAX)
        rawCinnabar = r

        recomputeVividness()
        // 淤滞由胶浓度闸门共同判定：朱砂事件只回读快照标记，不重复累计淤滞计数，避免同态双计。
        sluggish = glueKnown && glue > SLUGGISH_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkrougeMark.CLAMPED
        } else {
            lastMark = InkrougeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(c: Float): RougeState {
        if (stage == InkrougeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设朱砂时胶浓度上报被拒，快照保持 Empty。
        if (!cinnabarKnown) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("胶浓度非有限值：$c")
            return state
        }
        glueKnown = true

        // 判据⑤：连续同胶同比幂等，早退不改状态。
        val idempotent = rawCinnabar != null && rawGlue != null && rawGlue == c
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkrougeMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < GLUE_MIN || c > GLUE_MAX
        glue = c.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = c

        recomputeVividness()
        sluggish = glue > SLUGGISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkrougeMark.CLAMPED
            }
            sluggish -> {
                degraded = true
                stats = stats.copy(sluggishCount = stats.sluggishCount + 1)
                lastMark = InkrougeMark.SLUGGISH
            }
            else -> lastMark = InkrougeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：朱砂项 ×0.7 + 胶项 (1−胶浓度)×0.3，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeVividness() {
        val cinnabarPart = cinnabar * CINNABAR_WEIGHT
        val gluePart = (1f - glue) * GLUE_WEIGHT
        val rawVivid = cinnabarPart + gluePart
        vividness = min(VIVID_MAX, rawVivid.coerceIn(VIVID_MIN, VIVID_MAX))
    }

    private fun onReset(): RougeState {
        cinnabar = CINNABAR_MIN
        glue = GLUE_MIN
        cinnabarKnown = false
        glueKnown = false
        sluggish = false
        vividness = 0f
        rawCinnabar = null
        rawGlue = null
        degraded = false
        stage = InkrougeStage.Empty
        reason = null
        lastMark = InkrougeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkrougeStage.Failed) {
            return
        }
        stage = when {
            !cinnabarKnown -> InkrougeStage.Empty
            degraded -> InkrougeStage.Degraded
            else -> InkrougeStage.Ready
        }
    }

    private fun reject(): RougeState {
        lastMark = InkrougeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkrougeStage.Failed
        lastMark = InkrougeMark.INVALID
    }

    private fun publish(): RougeState {
        state = RougeState(
            spec = RougeSpec(cinnabarRatio = cinnabar, glueConcentration = glue),
            vividness = vividness,
            sluggish = sluggish,
        )
        return state
    }
}

package io.legado.app.core.host.inkpalegold

import kotlin.math.min

/**
 * 淡金状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，金粉与胶稠度
 * 钳制、光泽折算与泛灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① goldRatio 钳到 [0, 1]，越界计 clamped。
 * - ② glueViscosity 钳到 [0, 1]，越界计 clamped。
 * - ③ luster = min(1, 金粉×0.7 + 胶稠度×0.3)，钳到 [0, 1]。
 * - ④ 胶稠度 > 0.8 时 greyed=true，计 greyed。
 * - ⑤ 同金粉同胶稠度重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / greyed）/ Empty（未设金粉）/ Failed。
 */
class InkpalegoldHost {

    private companion object {
        /** 金粉下限（判据①）。 */
        const val GOLD_MIN = 0f

        /** 金粉上限（判据①）。 */
        const val GOLD_MAX = 1f

        /** 胶稠度下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶稠度上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 金粉权重（判据③）。 */
        const val GOLD_WEIGHT = 0.7f

        /** 胶稠度权重（判据③）。 */
        const val GLUE_WEIGHT = 0.3f

        /** 光泽归一上限（判据③）。 */
        const val LUSTER_MAX = 1f

        /** 泛灰闸门：胶稠度严格大于该值判泛灰（判据④，不含等号）。 */
        const val GREY_GATE = 0.8f
    }

    /** 当前淡金快照（不可变，外部只读）。 */
    var state: PalegoldState = PalegoldState(
        spec = PalegoldSpec(goldRatio = GOLD_MIN, glueViscosity = GLUE_MIN),
        luster = 0f,
        greyed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpalegoldStage = InkpalegoldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpalegoldMark = InkpalegoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpalegoldStats = InkpalegoldStats.Empty
        private set

    /** 当前金粉（已钳制）。 */
    private var gold: Float = GOLD_MIN

    /** 当前胶稠度（已钳制）。 */
    private var glue: Float = GLUE_MIN

    /** 是否已设金粉（判据⑥ Empty 口径）。 */
    private var goldKnown: Boolean = false

    /** 当前泛灰标记（快照回读）。 */
    private var greyed: Boolean = false

    /** 当前淡金光泽（快照回读）。 */
    private var luster: Float = 0f

    /** 上一条原始金粉；用于判据⑤幂等比对。 */
    private var rawGold: Float? = null

    /** 上一条原始胶稠度；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / greyed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpalegoldEvent): PalegoldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpalegoldEvent.SetGold -> onSetGold(event.v)
            is InkpalegoldEvent.SetGlue -> onSetGlue(event.v)
            InkpalegoldEvent.Reset -> onReset()
        }
    }

    private fun onSetGold(v: Float): PalegoldState {
        if (stage == InkpalegoldStage.Failed) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("gold non-finite")
            return publish()
        }

        val clamped = v < GOLD_MIN || v > GOLD_MAX
        gold = v.coerceIn(GOLD_MIN, GOLD_MAX)
        val idempotent = rawGold != null && rawGlue != null && rawGold == v && rawGlue == glue
        rawGold = v
        goldKnown = true

        recomputeLuster()
        greyed = isGreyed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpalegoldMark.CLAMPED
            }
            greyed -> {
                // 泛灰归属胶稠度维度：金粉事件只回读标记，不重复累计 greyedCount。
                degraded = true
                lastMark = InkpalegoldMark.GREYED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkpalegoldMark.IDEMPOTENT
            }
            else -> lastMark = InkpalegoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(v: Float): PalegoldState {
        if (stage == InkpalegoldStage.Failed) {
            return reject()
        }
        // 判据⑥：未设金粉时胶稠度上报被拒，快照保持 Empty。
        if (!goldKnown) {
            return reject()
        }
        if (!v.isFinite()) {
            fail("glue non-finite")
            return publish()
        }

        val clamped = v < GLUE_MIN || v > GLUE_MAX
        glue = v.coerceIn(GLUE_MIN, GLUE_MAX)
        val idempotent = rawGold != null && rawGlue != null && rawGlue == v && rawGold == gold
        rawGlue = v

        recomputeLuster()
        greyed = isGreyed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpalegoldMark.CLAMPED
            }
            greyed -> {
                degraded = true
                stats = stats.copy(greyedCount = stats.greyedCount + 1)
                lastMark = InkpalegoldMark.GREYED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkpalegoldMark.IDEMPOTENT
            }
            else -> lastMark = InkpalegoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalegoldState {
        gold = GOLD_MIN
        glue = GLUE_MIN
        goldKnown = false
        greyed = false
        luster = 0f
        rawGold = null
        rawGlue = null
        degraded = false
        stage = InkpalegoldStage.Empty
        reason = null
        lastMark = InkpalegoldMark.PLAIN
        return publish()
    }

    /** 判据③：光泽 = min(1, 金粉×0.7 + 胶稠度×0.3)，再钳到 [0, 1]。 */
    private fun recomputeLuster() {
        val raw = gold * GOLD_WEIGHT + glue * GLUE_WEIGHT
        luster = min(LUSTER_MAX, raw.coerceIn(0f, LUSTER_MAX))
    }

    /** 判据④：胶稠度 > 0.8 判泛灰；取值已钳制，不会越界。 */
    private fun isGreyed(): Boolean {
        return glue > GREY_GATE
    }

    private fun refreshStage() {
        if (stage == InkpalegoldStage.Failed) {
            return
        }
        stage = when {
            !goldKnown -> InkpalegoldStage.Empty
            degraded -> InkpalegoldStage.Degraded
            else -> InkpalegoldStage.Ready
        }
    }

    private fun reject(): PalegoldState {
        lastMark = InkpalegoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkpalegoldStage.Failed
        lastMark = InkpalegoldMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): PalegoldState {
        state = PalegoldState(
            spec = PalegoldSpec(goldRatio = gold, glueViscosity = glue),
            luster = luster,
            greyed = greyed,
        )
        return state
    }
}

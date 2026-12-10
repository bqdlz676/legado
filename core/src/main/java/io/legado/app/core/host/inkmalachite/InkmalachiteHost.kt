package io.legado.app.core.host.inkmalachite

import kotlin.math.min

/**
 * 石绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，孔雀石量与胶质比
 * 钳制、石绿层次折算与返黄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① malachiteG 钳到 [0, 90]，越界计 clamped。
 * - ② glueRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ greenness = min(1, 石量/90×0.6 + 胶质比×0.4)，钳到 [0, 1]。
 * - ④ glueRatio < 0.2 时 yellowed=true，计 yellowed。
 * - ⑤ 同石量同胶质重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / yellowed）/ Empty（未设石量）/ Failed。
 */
class InkmalachiteHost {

    private companion object {
        /** 石量下限（判据①）。 */
        const val STONE_MIN = 0f

        /** 石量上限（判据①）。 */
        const val STONE_MAX = 90f

        /** 胶质比下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶质比上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 石量折算分母：满层次对应石量 90g（判据③）。 */
        const val STONE_BASE = 90f

        /** 石量权重（判据③）。 */
        const val STONE_WEIGHT = 0.6f

        /** 胶质比权重（判据③）。 */
        const val GLUE_WEIGHT = 0.4f

        /** 层次归一上限（判据③）。 */
        const val GREEN_MAX = 1f

        /** 返黄闸门：钳制后胶质比严格小于该值判返黄（判据④）。 */
        const val YELLOW_GATE = 0.2f
    }

    /** 当前石绿快照（不可变，外部只读）。 */
    var state: MalachiteState = MalachiteState(
        spec = MalachiteSpec(malachiteG = STONE_MIN, glueRatio = GLUE_MIN),
        greenness = 0f,
        yellowed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmalachiteStage = InkmalachiteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmalachiteMark = InkmalachiteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmalachiteStats = InkmalachiteStats.Empty
        private set

    /** 当前孔雀石量（已钳制）。 */
    private var stone: Float = STONE_MIN

    /** 当前胶质比（已钳制）。 */
    private var glue: Float = GLUE_MIN

    /** 是否已设孔雀石量（判据⑥ Empty 口径）。 */
    private var stoneKnown: Boolean = false

    /** 当前返黄标记（快照回读）。 */
    private var yellowed: Boolean = false

    /** 当前石绿层次（快照回读）。 */
    private var greenness: Float = 0f

    /** 上一条原始石量；用于判据⑤幂等比对。 */
    private var rawStone: Float? = null

    /** 上一条原始胶质比；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / yellowed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmalachiteEvent): MalachiteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmalachiteEvent.SetStone -> onSetStone(event.g)
            is InkmalachiteEvent.SetGlue -> onSetGlue(event.r)
            InkmalachiteEvent.Reset -> onReset()
        }
    }

    private fun onSetStone(g: Float): MalachiteState {
        if (stage == InkmalachiteStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("孔雀石量非有限值：$g")
            return state
        }

        val clamped = g < STONE_MIN || g > STONE_MAX
        stone = g.coerceIn(STONE_MIN, STONE_MAX)
        val idempotent = rawStone != null && rawGlue != null &&
            rawStone == g && rawGlue == glue
        rawStone = g
        stoneKnown = true

        recomputeGreenness()
        // 石量维度落定时胶质仍为默认下限 0，已低于返黄闸门；降级粘性保留，返黄计数归胶质维度。
        yellowed = isYellowed()
        if (yellowed) {
            degraded = true
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmalachiteMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkmalachiteMark.IDEMPOTENT
            }
            else -> lastMark = InkmalachiteMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetGlue(r: Float): MalachiteState {
        if (stage == InkmalachiteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设石量时胶质比上报被拒，快照保持 Empty。
        if (!stoneKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("胶质比非有限值：$r")
            return state
        }

        val clamped = r < GLUE_MIN || r > GLUE_MAX
        glue = r.coerceIn(GLUE_MIN, GLUE_MAX)
        val idempotent = rawStone != null && rawGlue != null &&
            rawGlue == r && rawStone == stone
        rawGlue = r

        recomputeGreenness()
        yellowed = isYellowed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmalachiteMark.CLAMPED
            }
            yellowed -> {
                degraded = true
                stats = stats.copy(yellowedCount = stats.yellowedCount + 1)
                lastMark = InkmalachiteMark.YELLOWED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkmalachiteMark.IDEMPOTENT
            }
            else -> lastMark = InkmalachiteMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): MalachiteState {
        stone = STONE_MIN
        glue = GLUE_MIN
        stoneKnown = false
        yellowed = false
        greenness = 0f
        rawStone = null
        rawGlue = null
        degraded = false
        stage = InkmalachiteStage.Empty
        reason = null
        lastMark = InkmalachiteMark.PLAIN
        return publish()
    }

    /** 判据③：层次 = min(1, 石量/90×0.6 + 胶质比×0.4)，再钳到 [0, 1]。 */
    private fun recomputeGreenness() {
        val stoneTerm = stone / STONE_BASE * STONE_WEIGHT
        val glueTerm = glue * GLUE_WEIGHT
        greenness = min(GREEN_MAX, (stoneTerm + glueTerm).coerceIn(0f, GREEN_MAX))
    }

    /** 判据④：钳制后胶质比严格小于 0.2 判返黄。 */
    private fun isYellowed(): Boolean {
        return glue < YELLOW_GATE
    }

    private fun refreshStage() {
        if (stage == InkmalachiteStage.Failed) {
            return
        }
        stage = when {
            !stoneKnown -> InkmalachiteStage.Empty
            degraded -> InkmalachiteStage.Degraded
            else -> InkmalachiteStage.Ready
        }
    }

    private fun reject(): MalachiteState {
        lastMark = InkmalachiteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkmalachiteStage.Failed
        lastMark = InkmalachiteMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): MalachiteState {
        state = MalachiteState(
            spec = MalachiteSpec(malachiteG = stone, glueRatio = glue),
            greenness = greenness,
            yellowed = yellowed,
        )
        return state
    }
}

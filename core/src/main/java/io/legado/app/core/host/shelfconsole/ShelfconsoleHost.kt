package io.legado.app.core.host.shelfconsole

import kotlin.math.min

/**
 * 书架托台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托台数与出挑比
 * 钳制、陈列纵深折算与倾斜判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bracketCount 钳到 [1, 16]，越界计 clamped。
 * - ② projectionRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 托台数/16×0.5 + 出挑比×0.5)，钳到 [0, 1]。
 * - ④ projectionRatio > 0.8 时 tilted=true，计 tilted。
 * - ⑤ 同托台同出挑重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / tilted）/ Empty（未设托台）/ Failed。
 */
class ShelfconsoleHost {

    private companion object {
        /** 托台数下限（判据①）。 */
        const val BRACKET_MIN = 1

        /** 托台数上限（判据①）。 */
        const val BRACKET_MAX = 16

        /** 出挑比下限（判据②）。 */
        const val PROJ_MIN = 0f

        /** 出挑比上限（判据②）。 */
        const val PROJ_MAX = 1f

        /** 托台数折算分母：满纵深对应托台数 16（判据③）。 */
        const val BRACKET_BASE = 16f

        /** 托台数权重（判据③）。 */
        const val BRACKET_WEIGHT = 0.5f

        /** 出挑比权重（判据③）。 */
        const val PROJ_WEIGHT = 0.5f

        /** 纵深归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 倾斜闸门：钳制后出挑比严格大于该值判倾斜（判据④）。 */
        const val TILT_GATE = 0.8f
    }

    /** 当前托台快照（不可变，外部只读）。 */
    var state: ConsoleState = ConsoleState(
        spec = ConsoleSpec(bracketCount = BRACKET_MIN, projectionRatio = PROJ_MIN),
        depth = 0f,
        tilted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfconsoleStage = ShelfconsoleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfconsoleMark = ShelfconsoleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfconsoleStats = ShelfconsoleStats.Empty
        private set

    /** 当前托台数（已钳制）。 */
    private var brackets: Int = BRACKET_MIN

    /** 当前出挑比（已钳制）。 */
    private var projection: Float = PROJ_MIN

    /** 是否已设托台数（判据⑥ Empty 口径）。 */
    private var bracketKnown: Boolean = false

    /** 当前倾斜标记（快照回读）。 */
    private var tilted: Boolean = false

    /** 当前陈列纵深（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始托台数；用于判据⑤幂等比对。 */
    private var rawBrackets: Int? = null

    /** 上一条原始出挑比；用于判据⑤幂等比对。 */
    private var rawProjection: Float? = null

    /** 降级置位：发生过 clamped / tilted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfconsoleEvent): ConsoleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfconsoleEvent.SetBrackets -> onSetBrackets(event.n)
            is ShelfconsoleEvent.SetProjection -> onSetProjection(event.r)
            ShelfconsoleEvent.Reset -> onReset()
        }
    }

    private fun onSetBrackets(n: Int): ConsoleState {
        if (stage == ShelfconsoleStage.Failed) {
            return reject()
        }

        val clamped = n < BRACKET_MIN || n > BRACKET_MAX
        brackets = n.coerceIn(BRACKET_MIN, BRACKET_MAX)
        val idempotent = rawBrackets != null && rawProjection != null &&
            rawBrackets == n && rawProjection == projection
        rawBrackets = n
        bracketKnown = true

        recomputeDepth()
        tilted = isTilted()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfconsoleMark.CLAMPED
            }
            tilted -> {
                // 倾斜归属出挑维度：托台数事件只回读标记，不重复累计 tiltedCount。
                degraded = true
                lastMark = ShelfconsoleMark.TILTED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfconsoleMark.IDEMPOTENT
            }
            else -> lastMark = ShelfconsoleMark.PLAIN
        }
        // 幂等早退仍计入 successCount：合规处置每发生一次落一次成功账。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(r: Float): ConsoleState {
        if (stage == ShelfconsoleStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("出挑比非有限值：$r")
            return state
        }
        // 判据⑥：未设托台数时出挑比上报被拒，快照保持 Empty。
        if (!bracketKnown) {
            return reject()
        }

        val clamped = r < PROJ_MIN || r > PROJ_MAX
        projection = r.coerceIn(PROJ_MIN, PROJ_MAX)
        val idempotent = rawBrackets != null && rawProjection != null &&
            rawProjection == r && rawBrackets == brackets
        rawProjection = r

        recomputeDepth()
        tilted = isTilted()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfconsoleMark.CLAMPED
            }
            tilted -> {
                degraded = true
                stats = stats.copy(tiltedCount = stats.tiltedCount + 1)
                lastMark = ShelfconsoleMark.TILTED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfconsoleMark.IDEMPOTENT
            }
            else -> lastMark = ShelfconsoleMark.PLAIN
        }
        // 幂等早退仍计入 successCount：合规处置每发生一次落一次成功账。
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ConsoleState {
        brackets = BRACKET_MIN
        projection = PROJ_MIN
        bracketKnown = false
        tilted = false
        depth = 0f
        rawBrackets = null
        rawProjection = null
        degraded = false
        stage = ShelfconsoleStage.Empty
        reason = null
        lastMark = ShelfconsoleMark.PLAIN
        return publish()
    }

    /** 判据③：纵深 = min(1, 托台数/16×0.5 + 出挑比×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val bracketTerm = brackets.toFloat() / BRACKET_BASE * BRACKET_WEIGHT
        val projTerm = projection * PROJ_WEIGHT
        depth = min(DEPTH_MAX, (bracketTerm + projTerm).coerceIn(0f, DEPTH_MAX))
    }

    /** 判据④：钳制后出挑比严格大于 0.8 判倾斜。 */
    private fun isTilted(): Boolean {
        return projection > TILT_GATE
    }

    private fun refreshStage() {
        if (stage == ShelfconsoleStage.Failed) {
            return
        }
        stage = when {
            !bracketKnown -> ShelfconsoleStage.Empty
            degraded -> ShelfconsoleStage.Degraded
            else -> ShelfconsoleStage.Ready
        }
    }

    private fun reject(): ConsoleState {
        lastMark = ShelfconsoleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfconsoleStage.Failed
        lastMark = ShelfconsoleMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): ConsoleState {
        state = ConsoleState(
            spec = ConsoleSpec(bracketCount = brackets, projectionRatio = projection),
            depth = depth,
            tilted = tilted,
        )
        return state
    }
}

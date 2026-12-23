package io.legado.app.core.host.shelfrelief

import kotlin.math.min

/**
 * 书架浮雕板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浮凸高与底纹密
 * 钳制、立体层次折算与磨平判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① reliefHeightMm 钳到 [0.5, 12]，越界计 clamped。
 * - ② groundDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 高度/12×0.6 + 底纹密×0.4)，钳到 [0, 1]。
 * - ④ 钳制后高度 < 1.5 时 worn=true，计 worn。
 * - ⑤ 同高度同底纹密重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / worn）/ Empty（未设浮凸高）/ Failed。
 */
class ShelfreliefHost {

    private companion object {
        /** 浮凸高下限（判据①）。 */
        const val HEIGHT_MIN = 0.5f

        /** 浮凸高上限（判据①）。 */
        const val HEIGHT_MAX = 12f

        /** 底纹密下限（判据②）。 */
        const val GROUND_MIN = 0f

        /** 底纹密上限（判据②）。 */
        const val GROUND_MAX = 1f

        /** 高度折算分母：满层次对应高度 12mm（判据③）。 */
        const val HEIGHT_BASE = 12f

        /** 高度权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 底纹密权重（判据③）。 */
        const val GROUND_WEIGHT = 0.4f

        /** 层次归一上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 磨平阈值：钳制后高度严格小于该值判磨平（判据④）。 */
        const val WORN_GATE = 1.5f
    }

    /** 当前浮雕板快照（不可变，外部只读）。 */
    var state: ReliefState = ReliefState(
        spec = ReliefSpec(reliefHeightMm = HEIGHT_MIN, groundDensity = GROUND_MIN),
        depth = 0f,
        worn = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfreliefStage = ShelfreliefStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfreliefMark = ShelfreliefMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfreliefStats = ShelfreliefStats.Empty
        private set

    /** 当前浮凸高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前底纹密（已钳制）。 */
    private var ground: Float = GROUND_MIN

    /** 是否已设浮凸高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 当前磨平标记（快照回读）。 */
    private var worn: Boolean = false

    /** 当前立体层次（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始浮凸高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始底纹密；用于判据⑤幂等比对。 */
    private var rawGround: Float? = null

    /** 降级置位：发生过 clamped / worn 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfreliefEvent): ReliefState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfreliefEvent.SetHeight -> onSetHeight(event.h)
            is ShelfreliefEvent.SetGround -> onSetGround(event.d)
            ShelfreliefEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): ReliefState {
        if (stage == ShelfreliefStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("浮凸高非有限值：$h")
            return state
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        val idempotent = rawHeight != null && rawGround != null && rawHeight == h && rawGround == ground
        rawHeight = h
        heightKnown = true

        recomputeDepth()
        worn = isWorn()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfreliefMark.CLAMPED
            }
            worn -> {
                degraded = true
                stats = stats.copy(wornCount = stats.wornCount + 1)
                lastMark = ShelfreliefMark.WORN
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfreliefMark.IDEMPOTENT
            }
            else -> lastMark = ShelfreliefMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGround(d: Float): ReliefState {
        if (stage == ShelfreliefStage.Failed) {
            return reject()
        }
        // 判据⑥：未设浮凸高时底纹密上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("底纹密非有限值：$d")
            return state
        }

        val clamped = d < GROUND_MIN || d > GROUND_MAX
        ground = d.coerceIn(GROUND_MIN, GROUND_MAX)
        val idempotent = rawHeight != null && rawGround != null && rawGround == d && rawHeight == height
        rawGround = d

        recomputeDepth()
        worn = isWorn()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfreliefMark.CLAMPED
            }
            worn -> {
                // 磨平归属高度维度：底纹密事件只回读标记，不重复累计 wornCount。
                degraded = true
                lastMark = ShelfreliefMark.WORN
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfreliefMark.IDEMPOTENT
            }
            else -> lastMark = ShelfreliefMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ReliefState {
        height = HEIGHT_MIN
        ground = GROUND_MIN
        heightKnown = false
        worn = false
        depth = 0f
        rawHeight = null
        rawGround = null
        degraded = false
        stage = ShelfreliefStage.Empty
        reason = null
        lastMark = ShelfreliefMark.PLAIN
        return publish()
    }

    /** 判据③：层次 = min(1, 高度/12×0.6 + 底纹密×0.4)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val heightTerm = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val groundTerm = ground * GROUND_WEIGHT
        depth = min(DEPTH_MAX, (heightTerm + groundTerm).coerceIn(0f, DEPTH_MAX))
    }

    /** 判据④：钳制后高度严格小于 1.5 判磨平。 */
    private fun isWorn(): Boolean {
        return height < WORN_GATE
    }

    private fun refreshStage() {
        if (stage == ShelfreliefStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfreliefStage.Empty
            degraded -> ShelfreliefStage.Degraded
            else -> ShelfreliefStage.Ready
        }
    }

    private fun reject(): ReliefState {
        lastMark = ShelfreliefMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfreliefStage.Failed
        lastMark = ShelfreliefMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): ReliefState {
        state = ReliefState(
            spec = ReliefSpec(reliefHeightMm = height, groundDensity = ground),
            depth = depth,
            worn = worn,
        )
        return state
    }
}

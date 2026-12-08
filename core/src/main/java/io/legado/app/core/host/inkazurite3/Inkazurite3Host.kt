package io.legado.app.core.host.inkazurite3

import io.legado.app.core.host.inkazurite3.Azurite3Spec
import io.legado.app.core.host.inkazurite3.Azurite3State
import io.legado.app.core.host.inkazurite3.Inkazurite3Event
import io.legado.app.core.host.inkazurite3.Inkazurite3Mark
import io.legado.app.core.host.inkazurite3.Inkazurite3Stage
import io.legado.app.core.host.inkazurite3.Inkazurite3Stats

/**
 * 石青配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，研度 / 蓝比钳制与
 * 浮粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grit 钳到 [0, 18]，越界计 clamped。
 * - ② blueRatio 钳到 [0, 1]，非有限浮点值（NaN / Inf）落 Failed 计 invalid。
 * - ③ depthBlue = min(1, 研度/18×0.65 + 蓝比×0.35)，再钳到 [0,1]。
 * - ④ blueRatio > 0.88f 时 powdery=true，计 powdery（0.88 不判）；浮粉判定需蓝比
 *   齐套，且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同研度同蓝比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / powdery）/ Empty（未设研度）/ Failed。
 */
class Inkazurite3Host {

    private companion object {
        /** 研度下限（判据①）。 */
        const val GRIT_MIN = 0

        /** 研度上限（判据①）。 */
        const val GRIT_MAX = 18

        /** 研度归一基准：18 档时研度项为 1（判据③）。 */
        const val GRIT_BASE = 18f

        /** 研度项权重（判据③）。 */
        const val GRIT_WEIGHT = 0.65f

        /** 蓝比下限（判据②）。 */
        const val BLUE_MIN = 0f

        /** 蓝比上限（判据②）。 */
        const val BLUE_MAX = 1f

        /** 蓝比项权重（判据③）。 */
        const val BLUE_WEIGHT = 0.35f

        /** 浮粉闸门：蓝比严格大于此值判 powdery（判据④）。 */
        const val POWDERY_ABOVE = 0.88f

        /** 湛蓝调下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 湛蓝调上限（判据③）。 */
        const val DEPTH_MAX = 1f
    }

    /** 当前石青快照（不可变，外部只读）；未设研度时规格为零值。 */
    var state: Azurite3State = Azurite3State(
        spec = Azurite3Spec(grit = GRIT_MIN, blueRatio = BLUE_MIN),
        depthBlue = 0f,
        powdery = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkazurite3Stage = Inkazurite3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkazurite3Mark = Inkazurite3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkazurite3Stats = Inkazurite3Stats.Empty
        private set

    /** 当前研度（已钳制）。 */
    private var grit: Int = GRIT_MIN

    /** 当前蓝比（已钳制）。 */
    private var blue: Float = BLUE_MIN

    /** 是否已设研度（判据⑥ Empty 口径）。 */
    private var gritKnown: Boolean = false

    /** 是否已设蓝比；未设前不触发浮粉回读，避免空数据误报。 */
    private var blueKnown: Boolean = false

    /** 当前浮粉标记（快照回读）。 */
    private var powdery: Boolean = false

    /** 当前湛蓝调（快照回读）。 */
    private var depthBlue: Float = 0f

    /** 上一条原始研度；用于判据⑤幂等比对。 */
    private var rawGrit: Int? = null

    /** 上一条原始蓝比；用于判据⑤幂等比对。 */
    private var rawBlue: Float? = null

    /** 降级置位：发生过 clamped / powdery 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkazurite3Event): Azurite3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkazurite3Event.SetGrit -> onSetGrit(event.n)
            is Inkazurite3Event.SetBlue -> onSetBlue(event.v)
            Inkazurite3Event.Reset -> onReset()
        }
    }

    private fun onSetGrit(n: Int): Azurite3State {
        if (stage == Inkazurite3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且研度未变才幂等，早退不改状态，避免重复累加钳制 / 浮粉计数。
        val idempotent = rawGrit != null && rawGrit == n && blueKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkazurite3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < GRIT_MIN || n > GRIT_MAX
        grit = n.coerceIn(GRIT_MIN, GRIT_MAX)
        rawGrit = n
        gritKnown = true

        recomputeDepthBlue()
        // 判据④：次维（蓝比）未上报时不据默认零值判浮粉；齐套后按 false→true 跃迁落账一次。
        val wasPowdery = powdery
        val powderyNow = blueKnown && blue > POWDERY_ABOVE
        powdery = powderyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkazurite3Mark.CLAMPED
            }
            powderyNow -> {
                degraded = true
                if (!wasPowdery) {
                    stats = stats.copy(powderyCount = stats.powderyCount + 1)
                }
                lastMark = Inkazurite3Mark.POWDERY
            }
            else -> lastMark = Inkazurite3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBlue(v: Float): Azurite3State {
        if (stage == Inkazurite3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设研度时蓝比上报被拒，快照保持 Empty（蓝比先于研度判 rejected）。
        if (!gritKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("蓝比含非有限浮点值：$v")
            return state
        }

        val idempotent = rawGrit != null && rawBlue != null && rawBlue == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkazurite3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BLUE_MIN || v > BLUE_MAX
        blue = v.coerceIn(BLUE_MIN, BLUE_MAX)
        rawBlue = v
        blueKnown = true

        recomputeDepthBlue()
        val wasPowdery = powdery
        val powderyNow = blue > POWDERY_ABOVE
        powdery = powderyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkazurite3Mark.CLAMPED
            }
            powderyNow -> {
                degraded = true
                if (!wasPowdery) {
                    stats = stats.copy(powderyCount = stats.powderyCount + 1)
                }
                lastMark = Inkazurite3Mark.POWDERY
            }
            else -> lastMark = Inkazurite3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：湛蓝调 = min(1, 研度/18×0.65 + 蓝比×0.35)，再钳到 [0, 1]。 */
    private fun recomputeDepthBlue() {
        val gritPart = grit.toFloat() / GRIT_BASE * GRIT_WEIGHT
        val bluePart = blue * BLUE_WEIGHT
        val rawDepth = gritPart + bluePart
        depthBlue = minOf(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): Azurite3State {
        grit = GRIT_MIN
        blue = BLUE_MIN
        gritKnown = false
        blueKnown = false
        powdery = false
        depthBlue = 0f
        rawGrit = null
        rawBlue = null
        degraded = false
        stage = Inkazurite3Stage.Empty
        reason = null
        lastMark = Inkazurite3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkazurite3Stage.Failed) {
            return
        }
        stage = when {
            !gritKnown -> Inkazurite3Stage.Empty
            degraded -> Inkazurite3Stage.Degraded
            else -> Inkazurite3Stage.Ready
        }
    }

    private fun reject(): Azurite3State {
        lastMark = Inkazurite3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkazurite3Stage.Failed
        lastMark = Inkazurite3Mark.INVALID
    }

    private fun publish(): Azurite3State {
        // 空态派生量回零：未设研度时不按钳制下限默认值重算湛蓝调，浮粉一并回读 false。
        val currentDepth = if (gritKnown) depthBlue else 0f
        state = Azurite3State(
            spec = Azurite3Spec(grit = grit, blueRatio = blue),
            depthBlue = currentDepth,
            powdery = gritKnown && powdery,
        )
        return state
    }
}

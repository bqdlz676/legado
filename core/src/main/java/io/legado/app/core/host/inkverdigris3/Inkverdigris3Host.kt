package io.legado.app.core.host.inkverdigris3

import io.legado.app.core.host.inkverdigris3.Inkverdigris3Event
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Mark
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Stage
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Stats
import io.legado.app.core.host.inkverdigris3.Verdigris3Spec
import io.legado.app.core.host.inkverdigris3.Verdigris3State

/**
 * 铜绿配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锈龄 / 铜占比钳制与
 * 结壳判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tarnish 钳到 [0, 24]，越界计 clamped。
 * - ② copperRatio 钳到 [0, 1]，非有限浮点值（NaN / Inf）落 Failed 计 invalid。
 * - ③ green = min(1, 锈龄/24×0.55 + 铜占比×0.45)，再钳到 [0,1]。
 * - ④ copperRatio > 0.8f 时 crusty=true，计 crusty（0.8 不判）；结壳判定需铜占比
 *   齐套，且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同锈龄同铜比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / crusty）/ Empty（未设锈龄）/ Failed。
 */
class Inkverdigris3Host {

    private companion object {
        /** 锈龄下限（判据①）。 */
        const val TARNISH_MIN = 0

        /** 锈龄上限（判据①）。 */
        const val TARNISH_MAX = 24

        /** 锈龄归一基准：24 年时锈龄项为 1（判据③）。 */
        const val TARNISH_BASE = 24f

        /** 锈龄项权重（判据③）。 */
        const val TARNISH_WEIGHT = 0.55f

        /** 铜占比下限（判据②）。 */
        const val COPPER_MIN = 0f

        /** 铜占比上限（判据②）。 */
        const val COPPER_MAX = 1f

        /** 铜占比项权重（判据③）。 */
        const val COPPER_WEIGHT = 0.45f

        /** 结壳闸门：铜占比严格大于此值判 crusty（判据④）。 */
        const val CRUSTY_ABOVE = 0.8f

        /** 绿调下限（判据③）。 */
        const val GREEN_MIN = 0f

        /** 绿调上限（判据③）。 */
        const val GREEN_MAX = 1f
    }

    /** 当前铜绿快照（不可变，外部只读）；未设锈龄时规格为零值。 */
    var state: Verdigris3State = Verdigris3State(
        spec = Verdigris3Spec(tarnish = TARNISH_MIN, copperRatio = COPPER_MIN),
        green = 0f,
        crusty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkverdigris3Stage = Inkverdigris3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkverdigris3Mark = Inkverdigris3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkverdigris3Stats = Inkverdigris3Stats.Empty
        private set

    /** 当前锈龄（已钳制）。 */
    private var tarnish: Int = TARNISH_MIN

    /** 当前铜占比（已钳制）。 */
    private var copper: Float = COPPER_MIN

    /** 是否已设锈龄（判据⑥ Empty 口径）。 */
    private var tarnishKnown: Boolean = false

    /** 是否已设铜占比；未设前不触发结壳回读，避免空数据误报。 */
    private var copperKnown: Boolean = false

    /** 当前结壳标记（快照回读）。 */
    private var crusty: Boolean = false

    /** 当前绿调（快照回读）。 */
    private var green: Float = 0f

    /** 上一条原始锈龄；用于判据⑤幂等比对。 */
    private var rawTarnish: Int? = null

    /** 上一条原始铜占比；用于判据⑤幂等比对。 */
    private var rawCopper: Float? = null

    /** 降级置位：发生过 clamped / crusty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkverdigris3Event): Verdigris3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkverdigris3Event.SetTarnish -> onSetTarnish(event.n)
            is Inkverdigris3Event.SetCopper -> onSetCopper(event.v)
            Inkverdigris3Event.Reset -> onReset()
        }
    }

    private fun onSetTarnish(n: Int): Verdigris3State {
        if (stage == Inkverdigris3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且锈龄未变才幂等，早退不改状态，避免重复累加钳制 / 结壳计数。
        val idempotent = rawTarnish != null && rawTarnish == n && copperKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkverdigris3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TARNISH_MIN || n > TARNISH_MAX
        tarnish = n.coerceIn(TARNISH_MIN, TARNISH_MAX)
        rawTarnish = n
        tarnishKnown = true

        recomputeGreen()
        // 判据④：次维（铜占比）未上报时不据默认零值判结壳；齐套后按 false→true 跃迁落账一次。
        val wasCrusty = crusty
        val crustyNow = copperKnown && copper > CRUSTY_ABOVE
        crusty = crustyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkverdigris3Mark.CLAMPED
            }
            crustyNow -> {
                degraded = true
                if (!wasCrusty) {
                    stats = stats.copy(crustyCount = stats.crustyCount + 1)
                }
                lastMark = Inkverdigris3Mark.CRUSTY
            }
            else -> lastMark = Inkverdigris3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCopper(v: Float): Verdigris3State {
        if (stage == Inkverdigris3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设锈龄时铜占比上报被拒，快照保持 Empty（铜占比先于锈龄判 rejected）。
        if (!tarnishKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铜占比含非有限浮点值：$v")
            return state
        }

        val idempotent = rawTarnish != null && rawCopper != null && rawCopper == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkverdigris3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = v < COPPER_MIN || v > COPPER_MAX
        copper = v.coerceIn(COPPER_MIN, COPPER_MAX)
        rawCopper = v
        copperKnown = true

        recomputeGreen()
        val wasCrusty = crusty
        val crustyNow = copper > CRUSTY_ABOVE
        crusty = crustyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Inkverdigris3Mark.CLAMPED
            }
            crustyNow -> {
                degraded = true
                if (!wasCrusty) {
                    stats = stats.copy(crustyCount = stats.crustyCount + 1)
                }
                lastMark = Inkverdigris3Mark.CRUSTY
            }
            else -> lastMark = Inkverdigris3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：绿调 = min(1, 锈龄/24×0.55 + 铜占比×0.45)，再钳到 [0, 1]。 */
    private fun recomputeGreen() {
        val tarnishPart = tarnish.toFloat() / TARNISH_BASE * TARNISH_WEIGHT
        val copperPart = copper * COPPER_WEIGHT
        val rawGreen = tarnishPart + copperPart
        green = minOf(GREEN_MAX, rawGreen.coerceIn(GREEN_MIN, GREEN_MAX))
    }

    private fun onReset(): Verdigris3State {
        tarnish = TARNISH_MIN
        copper = COPPER_MIN
        tarnishKnown = false
        copperKnown = false
        crusty = false
        green = 0f
        rawTarnish = null
        rawCopper = null
        degraded = false
        stage = Inkverdigris3Stage.Empty
        reason = null
        lastMark = Inkverdigris3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inkverdigris3Stage.Failed) {
            return
        }
        stage = when {
            !tarnishKnown -> Inkverdigris3Stage.Empty
            degraded -> Inkverdigris3Stage.Degraded
            else -> Inkverdigris3Stage.Ready
        }
    }

    private fun reject(): Verdigris3State {
        lastMark = Inkverdigris3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Inkverdigris3Stage.Failed
        lastMark = Inkverdigris3Mark.INVALID
    }

    private fun publish(): Verdigris3State {
        state = Verdigris3State(
            spec = Verdigris3Spec(tarnish = tarnish, copperRatio = copper),
            green = green,
            crusty = crusty,
        )
        return state
    }
}

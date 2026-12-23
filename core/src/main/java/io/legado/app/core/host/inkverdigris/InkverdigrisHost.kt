package io.legado.app.core.host.inkverdigris

import io.legado.app.core.host.inkverdigris.InkverdigrisEvent
import io.legado.app.core.host.inkverdigris.InkverdigrisMark
import io.legado.app.core.host.inkverdigris.InkverdigrisStage
import io.legado.app.core.host.inkverdigris.InkverdigrisStats
import io.legado.app.core.host.inkverdigris.VerdigrisSpec
import io.legado.app.core.host.inkverdigris.VerdigrisState
import kotlin.math.min

/**
 * 墨铜绿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铜尘 / 碱湿钳制、
 * 绿锈厚折算与穿孔判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① copperDustG 钳到 [0, 40]，越界计 clamped。
 * - ② alkaliHumidity 钳到 [0, 1]，越界计 clamped。
 * - ③ verdigrisDepth = min(1, 铜尘/40×0.5 + 碱湿×0.5)，钳到 [0, 1]。
 * - ④ verdigrisDepth > 0.85 时 pitted=true，计 pitted。
 * - ⑤ 同尘同湿幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pitted）/ Empty（未设铜尘）/ Failed。
 */
class InkverdigrisHost {

    private companion object {
        /** 铜尘量下限 g（判据①）。 */
        const val DUST_MIN = 0f

        /** 铜尘量上限 g（判据①）。 */
        const val DUST_MAX = 40f

        /** 铜尘折算基准：40g 时尘项为 1（判据③）。 */
        const val DUST_BASE = 40f

        /** 碱湿度下限（判据②）。 */
        const val HUM_MIN = 0f

        /** 碱湿度上限（判据②）。 */
        const val HUM_MAX = 1f

        /** 尘项权重（判据③）。 */
        const val DUST_WEIGHT = 0.5f

        /** 湿项权重（判据③）。 */
        const val HUM_WEIGHT = 0.5f

        /** 绿锈厚下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 绿锈厚上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 穿孔闸门：绿锈厚严格大于 0.85 才判穿孔（判据④）。 */
        const val PIT_GATE = 0.85f
    }

    /** 当前铜绿快照（不可变，外部只读）。 */
    var state: VerdigrisState = VerdigrisState(
        spec = VerdigrisSpec(copperDustG = DUST_MIN, alkaliHumidity = HUM_MIN),
        verdigrisDepth = 0f,
        pitted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkverdigrisStage = InkverdigrisStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkverdigrisMark = InkverdigrisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkverdigrisStats = InkverdigrisStats.Empty
        private set

    /** 当前铜尘量（已钳制）。 */
    private var dust: Float = DUST_MIN

    /** 当前碱湿度（已钳制）。 */
    private var humidity: Float = HUM_MIN

    /** 是否已设铜尘（判据⑥ Empty 口径）。 */
    private var dustKnown: Boolean = false

    /** 是否已设湿度；未设前不触发穿孔标记，避免空数据误报。 */
    private var humKnown: Boolean = false

    /** 当前穿孔标记（快照回读）。 */
    private var pitted: Boolean = false

    /** 当前绿锈厚（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始铜尘；用于判据⑤幂等比对。 */
    private var rawDust: Float? = null

    /** 上一条原始湿度；用于判据⑤幂等比对。 */
    private var rawHumidity: Float? = null

    /** 降级置位：发生过 clamped / pitted 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkverdigrisEvent): VerdigrisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkverdigrisEvent.SetDust -> onSetDust(event.g)
            is InkverdigrisEvent.SetHumidity -> onSetHumidity(event.h)
            InkverdigrisEvent.Reset -> onReset()
        }
    }

    private fun onSetDust(g: Float): VerdigrisState {
        if (stage == InkverdigrisStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("铜尘量非有限值：$g")
            return state
        }
        dustKnown = true

        // 判据⑤：连续同尘同湿幂等，早退不改状态，避免重复累加穿孔 / 钳制计数。
        val idempotent = rawDust != null && rawDust == g && rawHumidity != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkverdigrisMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < DUST_MIN || g > DUST_MAX
        dust = g.coerceIn(DUST_MIN, DUST_MAX)
        rawDust = g

        recomputeDepth()
        // 穿孔由湿度闸门共同判定：铜尘事件只回读快照标记，不重复累计穿孔计数，避免同态双计。
        pitted = humKnown && depth > PIT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkverdigrisMark.CLAMPED
        } else {
            lastMark = InkverdigrisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHumidity(h: Float): VerdigrisState {
        if (stage == InkverdigrisStage.Failed) {
            return reject()
        }
        // 判据⑥：未设铜尘时湿度上报被拒，快照保持 Empty。
        if (!dustKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("碱湿度非有限值：$h")
            return state
        }
        humKnown = true

        // 判据⑤：连续同湿同尘幂等，早退不改状态。
        val idempotent = rawDust != null && rawHumidity != null && rawHumidity == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkverdigrisMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HUM_MIN || h > HUM_MAX
        humidity = h.coerceIn(HUM_MIN, HUM_MAX)
        rawHumidity = h

        recomputeDepth()
        pitted = depth > PIT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkverdigrisMark.CLAMPED
            }
            pitted -> {
                degraded = true
                stats = stats.copy(pittedCount = stats.pittedCount + 1)
                lastMark = InkverdigrisMark.PITTED
            }
            else -> lastMark = InkverdigrisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：绿锈厚 = min(1, 铜尘/40×0.5 + 碱湿×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val dustPart = dust / DUST_BASE * DUST_WEIGHT
        val humPart = humidity * HUM_WEIGHT
        val rawDepth = dustPart + humPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): VerdigrisState {
        dust = DUST_MIN
        humidity = HUM_MIN
        dustKnown = false
        humKnown = false
        pitted = false
        depth = 0f
        rawDust = null
        rawHumidity = null
        degraded = false
        stage = InkverdigrisStage.Empty
        reason = null
        lastMark = InkverdigrisMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkverdigrisStage.Failed) {
            return
        }
        stage = when {
            !dustKnown -> InkverdigrisStage.Empty
            degraded -> InkverdigrisStage.Degraded
            else -> InkverdigrisStage.Ready
        }
    }

    private fun reject(): VerdigrisState {
        lastMark = InkverdigrisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkverdigrisStage.Failed
        lastMark = InkverdigrisMark.INVALID
    }

    private fun publish(): VerdigrisState {
        state = VerdigrisState(
            spec = VerdigrisSpec(copperDustG = dust, alkaliHumidity = humidity),
            verdigrisDepth = depth,
            pitted = pitted,
        )
        return state
    }
}

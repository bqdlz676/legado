package io.legado.app.core.host.inksapgreen

import io.legado.app.core.host.inksapgreen.InksapgreenEvent
import io.legado.app.core.host.inksapgreen.InksapgreenMark
import io.legado.app.core.host.inksapgreen.InksapgreenStage
import io.legado.app.core.host.inksapgreen.InksapgreenStats
import io.legado.app.core.host.inksapgreen.SapgreenSpec
import io.legado.app.core.host.inksapgreen.SapgreenState
import kotlin.math.min

/**
 * 树汁绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，树汁 / 明矾钳制、
 * 绿意折算与褪色判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① juiceRatio 钳到 [0, 1]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 0.5]，越界计 clamped。
 * - ③ verdancy = min(1, 树汁×0.7 + 明矾/0.5×0.3)，钳到 [0, 1]。
 * - ④ alumRatio < 0.1 时 faded=true，计 faded。
 * - ⑤ 同汁同矾幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / faded）/ Empty（未设树汁）/ Failed。
 */
class InksapgreenHost {

    private companion object {
        /** 树汁比下限（判据①）。 */
        const val JUICE_MIN = 0f

        /** 树汁比上限（判据①）。 */
        const val JUICE_MAX = 1f

        /** 树汁项权重（判据③）。 */
        const val JUICE_WEIGHT = 0.7f

        /** 明矾比下限（判据②）。 */
        const val ALUM_MIN = 0f

        /** 明矾比上限（判据②）。 */
        const val ALUM_MAX = 0.5f

        /** 明矾折算基准：0.5 时明矾项为 1（判据③）。 */
        const val ALUM_BASE = 0.5f

        /** 明矾项权重（判据③）。 */
        const val ALUM_WEIGHT = 0.3f

        /** 绿意下限（判据③）。 */
        const val VERDANCY_MIN = 0f

        /** 绿意上限（判据③）。 */
        const val VERDANCY_MAX = 1f

        /** 褪色闸门：明矾比严格小于 0.1 才计入褪色（判据④）。 */
        const val FADE_GATE = 0.1f
    }

    /** 当前树汁绿墨快照（不可变，外部只读）。 */
    var state: SapgreenState = SapgreenState(
        spec = SapgreenSpec(juiceRatio = JUICE_MIN, alumRatio = ALUM_MIN),
        verdancy = 0f,
        faded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksapgreenStage = InksapgreenStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksapgreenMark = InksapgreenMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksapgreenStats = InksapgreenStats.Empty
        private set

    /** 当前树汁比（已钳制）。 */
    private var juice: Float = JUICE_MIN

    /** 当前明矾比（已钳制）。 */
    private var alum: Float = ALUM_MIN

    /** 是否已设树汁（判据⑥ Empty 口径）。 */
    private var juiceKnown: Boolean = false

    /** 是否已设明矾；未设前不触发褪色标记，避免空数据误报。 */
    private var alumKnown: Boolean = false

    /** 当前褪色标记（快照回读）。 */
    private var faded: Boolean = false

    /** 当前绿意（快照回读）。 */
    private var verdancy: Float = 0f

    /** 上一条原始树汁比；用于判据⑤幂等比对。 */
    private var rawJuice: Float? = null

    /** 上一条原始明矾比；用于判据⑤幂等比对。 */
    private var rawAlum: Float? = null

    /** 降级置位：发生过 clamped / faded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksapgreenEvent): SapgreenState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksapgreenEvent.SetJuice -> onSetJuice(event.v)
            is InksapgreenEvent.SetAlum -> onSetAlum(event.v)
            InksapgreenEvent.Reset -> onReset()
        }
    }

    private fun onSetJuice(v: Float): SapgreenState {
        if (stage == InksapgreenStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("树汁比非有限值：$v")
            return state
        }
        juiceKnown = true

        // 判据⑤：连续同汁同矾幂等，早退不改状态，避免重复累加褪色 / 钳制计数。
        val idempotent = rawJuice != null && rawJuice == v && rawAlum != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksapgreenMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < JUICE_MIN || v > JUICE_MAX
        juice = v.coerceIn(JUICE_MIN, JUICE_MAX)
        rawJuice = v

        recomputeVerdancy()
        // 褪色由明矾闸门判定：树汁事件只回读快照标记，不重复累计褪色计数，避免同态双计。
        faded = alumKnown && alum < FADE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksapgreenMark.CLAMPED
            }
            faded -> {
                degraded = true
                stats = stats.copy(fadedCount = stats.fadedCount + 1)
                lastMark = InksapgreenMark.FADED
            }
            else -> lastMark = InksapgreenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(v: Float): SapgreenState {
        if (stage == InksapgreenStage.Failed) {
            return reject()
        }
        // 判据⑥：未设树汁时明矾上报被拒，快照保持 Empty。
        if (!juiceKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("明矾比非有限值：$v")
            return state
        }
        alumKnown = true

        // 判据⑤：连续同矾同汁幂等，早退不改状态。
        val idempotent = rawJuice != null && rawAlum != null && rawAlum == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksapgreenMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ALUM_MIN || v > ALUM_MAX
        alum = v.coerceIn(ALUM_MIN, ALUM_MAX)
        rawAlum = v

        recomputeVerdancy()
        faded = alum < FADE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksapgreenMark.CLAMPED
            }
            faded -> {
                degraded = true
                stats = stats.copy(fadedCount = stats.fadedCount + 1)
                lastMark = InksapgreenMark.FADED
            }
            else -> lastMark = InksapgreenMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：绿意 = min(1, 树汁×0.7 + 明矾/0.5×0.3)，再钳到 [0, 1]。 */
    private fun recomputeVerdancy() {
        val juicePart = juice * JUICE_WEIGHT
        val alumPart = alum / ALUM_BASE * ALUM_WEIGHT
        val rawVerdancy = juicePart + alumPart
        verdancy = min(VERDANCY_MAX, rawVerdancy.coerceIn(VERDANCY_MIN, VERDANCY_MAX))
    }

    private fun onReset(): SapgreenState {
        juice = JUICE_MIN
        alum = ALUM_MIN
        juiceKnown = false
        alumKnown = false
        faded = false
        verdancy = 0f
        rawJuice = null
        rawAlum = null
        degraded = false
        stage = InksapgreenStage.Empty
        reason = null
        lastMark = InksapgreenMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksapgreenStage.Failed) {
            return
        }
        stage = when {
            !juiceKnown -> InksapgreenStage.Empty
            degraded -> InksapgreenStage.Degraded
            else -> InksapgreenStage.Ready
        }
    }

    private fun reject(): SapgreenState {
        lastMark = InksapgreenMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksapgreenStage.Failed
        lastMark = InksapgreenMark.INVALID
    }

    private fun publish(): SapgreenState {
        state = SapgreenState(
            spec = SapgreenSpec(juiceRatio = juice, alumRatio = alum),
            verdancy = verdancy,
            faded = faded,
        )
        return state
    }
}

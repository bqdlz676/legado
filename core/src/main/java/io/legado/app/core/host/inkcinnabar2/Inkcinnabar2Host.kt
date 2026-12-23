package io.legado.app.core.host.inkcinnabar2

import kotlin.math.min

/**
 * 朱砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，配比钳制、
 * 明艳折算与封存判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型、不启协程、不做 IO、不记日志、不取随机数）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mercuryRatio 钳到 [0, 1]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ vermilion = min(1, mercury×0.75 + oil×0.2)，钳到 [0, 1]。
 * - ④ Seal 后 vermilion > 0.5 判 sealed=true（严格大于）；未越过判 Ground。
 * - ⑤ 同汞同油同阶段再入幂等，vermilion 不变。
 * - ⑥ 四态 Raw / Ground / Sealed / Reset 穷尽。
 *
 * @param initial 构造入参规格；两维越界在构造时先钳到合法区间作为基线，Reset 回到该基线。
 */
class Inkcinnabar2Host(initial: CinnabarSpec) {

    private companion object {
        /** 汞料配比下限（判据①）。 */
        const val MERCURY_MIN = 0f

        /** 汞料配比上限（判据①）。 */
        const val MERCURY_MAX = 1f

        /** 油料配比下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油料配比上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 汞料权重（判据③）。 */
        const val MERCURY_WEIGHT = 0.75f

        /** 油料权重（判据③）。 */
        const val OIL_WEIGHT = 0.2f

        /** 明艳归一上限（判据③）。 */
        const val VERMILION_MAX = 1f

        /** 封存闸门：vermilion 严格大于该值判 Sealed（判据④，不含等号）。 */
        const val SEAL_GATE = 0.5f
    }

    /** 构造基线汞料配比（钳制后），Reset 回到该值。 */
    private val baseMercury: Float = initial.mercuryRatio.coerceIn(MERCURY_MIN, MERCURY_MAX)

    /** 构造基线油料配比（钳制后），Reset 回到该值。 */
    private val baseOil: Float = initial.oilRatio.coerceIn(OIL_MIN, OIL_MAX)

    /** 当前汞料配比（钳制后）。 */
    private var mercury: Float = baseMercury

    /** 当前油料配比（钳制后）。 */
    private var oil: Float = baseOil

    /** 当前朱光明艳（判据③折算结果）。 */
    private var vermilion: Float = 0f

    init {
        // 基线配比在构造时即折算明艳，避免无 Set 事件时初始 vermilion 停在 0。
        recomputeVermilion()
    }

    /** 是否已封存成功；下一次 Set 事件清除（判据⑥ Sealed）。 */
    private var sealedFlag: Boolean = false

    /** 是否已研成未封；下一次 Set 事件清除（判据⑥ Ground）。 */
    private var groundFlag: Boolean = false

    /** 是否处于复位态；Reset 后置位，下一条非复位事件清除（判据⑥ Reset）。 */
    private var resetFlag: Boolean = false

    /** 上一条原始汞料配比；用于判据⑤幂等比对。 */
    private var lastRawMercury: Float? = null

    /** 上一条原始油料配比；用于判据⑤幂等比对。 */
    private var lastRawOil: Float? = null

    /** 上一条事件处置落定后的阶段；用于判据⑤「同阶段再入」比对。 */
    private var lastStage: CinnabarStage? = null

    /** 当前朱砂墨快照（不可变，外部只读）。 */
    var state: CinnabarState = CinnabarState(
        spec = CinnabarSpec(mercuryRatio = mercury, oilRatio = oil),
        vermilion = vermilion,
        sealed = false,
    )
        private set

    /** 宿主显式阶段：Raw / Ground / Sealed / Reset。 */
    var stage: CinnabarStage = CinnabarStage.Raw
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CinnabarMark = CinnabarMark.PLAIN
        private set

    /** 非法输入携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkcinnabar2Stats = Inkcinnabar2Stats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CinnabarEvent): CinnabarState {
        stats = stats.bump(Inkcinnabar2Stats.Kind.EVENT)
        return when (event) {
            is CinnabarEvent.SetMercury -> onSetMercury(event.m)
            is CinnabarEvent.SetOil -> onSetOil(event.o)
            CinnabarEvent.Seal -> onSeal()
            CinnabarEvent.Reset -> onReset()
        }
    }

    /** 只读快照：等价于 [state]，供接线侧一次性取走不可变视图。 */
    fun snapshot(): CinnabarState = state

    private fun onSetMercury(m: Float): CinnabarState {
        if (m.isNaN() || m.isInfinite()) {
            invalidate("汞料配比非有限值：$m")
            return publish()
        }

        val clamped = m < MERCURY_MIN || m > MERCURY_MAX
        val idempotent = isIdempotent()
        mercury = m.coerceIn(MERCURY_MIN, MERCURY_MAX)
        resetFlag = false
        sealedFlag = false
        groundFlag = false

        recomputeVermilion()

        when {
            clamped -> {
                lastMark = CinnabarMark.CLAMPED
                stats = stats.bump(Inkcinnabar2Stats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = CinnabarMark.IDEMPOTENT
                stats = stats.bump(Inkcinnabar2Stats.Kind.IDEMPOTENT)
            }
            else -> lastMark = CinnabarMark.PLAIN
        }
        stats = stats.bump(Inkcinnabar2Stats.Kind.SUCCESS)
        refreshStage()
        rememberRaw()
        return publish()
    }

    private fun onSetOil(o: Float): CinnabarState {
        if (o.isNaN() || o.isInfinite()) {
            invalidate("油料配比非有限值：$o")
            return publish()
        }

        val clamped = o < OIL_MIN || o > OIL_MAX
        val idempotent = isIdempotent()
        oil = o.coerceIn(OIL_MIN, OIL_MAX)
        resetFlag = false
        sealedFlag = false
        groundFlag = false

        recomputeVermilion()

        when {
            clamped -> {
                lastMark = CinnabarMark.CLAMPED
                stats = stats.bump(Inkcinnabar2Stats.Kind.CLAMPED)
            }
            idempotent -> {
                lastMark = CinnabarMark.IDEMPOTENT
                stats = stats.bump(Inkcinnabar2Stats.Kind.IDEMPOTENT)
            }
            else -> lastMark = CinnabarMark.PLAIN
        }
        stats = stats.bump(Inkcinnabar2Stats.Kind.SUCCESS)
        refreshStage()
        rememberRaw()
        return publish()
    }

    private fun onSeal(): CinnabarState {
        resetFlag = false
        sealedFlag = vermilion > SEAL_GATE
        groundFlag = !sealedFlag

        when {
            sealedFlag -> {
                lastMark = CinnabarMark.SEALED
                stats = stats.bump(Inkcinnabar2Stats.Kind.SEALED)
            }
            else -> lastMark = CinnabarMark.GROUND
        }
        stats = stats.bump(Inkcinnabar2Stats.Kind.SUCCESS)
        refreshStage()
        return publish()
    }

    private fun onReset(): CinnabarState {
        mercury = baseMercury
        oil = baseOil
        sealedFlag = false
        groundFlag = false
        resetFlag = true
        lastRawMercury = null
        lastRawOil = null
        lastStage = null
        reason = null
        recomputeVermilion()
        stage = CinnabarStage.Reset
        lastMark = CinnabarMark.PLAIN
        return publish()
    }

    /** 判据③：vermilion = min(1, mercury×0.75 + oil×0.2)，再钳到 [0, 1]。 */
    private fun recomputeVermilion() {
        val raw = mercury * MERCURY_WEIGHT + oil * OIL_WEIGHT
        vermilion = min(VERMILION_MAX, raw.coerceIn(0f, VERMILION_MAX))
    }

    /** 判据⑤幂等：原始汞料、原始油料与处置落定阶段全等再入。 */
    private fun isIdempotent(): Boolean {
        if (lastRawMercury == null || lastRawOil == null || lastStage == null) {
            return false
        }
        return lastRawMercury == mercury && lastRawOil == oil && lastStage == stage
    }

    private fun rememberRaw() {
        lastRawMercury = mercury
        lastRawOil = oil
        lastStage = stage
    }

    private fun refreshStage() {
        stage = when {
            resetFlag -> CinnabarStage.Reset
            sealedFlag -> CinnabarStage.Sealed
            groundFlag -> CinnabarStage.Ground
            else -> CinnabarStage.Raw
        }
    }

    private fun invalidate(reasonText: String) {
        reason = reasonText
        lastMark = CinnabarMark.INVALID
        stats = stats.bump(Inkcinnabar2Stats.Kind.REJECTED)
    }

    private fun publish(): CinnabarState {
        state = CinnabarState(
            spec = CinnabarSpec(mercuryRatio = mercury, oilRatio = oil),
            vermilion = vermilion,
            sealed = sealedFlag,
        )
        return state
    }
}

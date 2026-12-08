package io.legado.app.core.host.readingimpluvium

import io.legado.app.core.host.readingimpluvium.ImpluviumSpec
import io.legado.app.core.host.readingimpluvium.ImpluviumState
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumEvent
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumMark
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumStage
import io.legado.app.core.host.readingimpluvium.ReadingimpluviumStats
import kotlin.math.min

/**
 * 阅读天井蓄水池状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，池面积 / 挑出钳制、
 * 反射度折算与溢水判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① poolAreaM2 钳到 [1, 30]，越界计 clamped。
 * - ② eaveOverhangMm 钳到 [200, 2500]，越界计 clamped。
 * - ③ reflection = min(1, 面积/30×0.5 + 挑出/2500×0.5)，钳到 [0, 1]。
 * - ④ eaveOverhangMm < 500 时 overflowing=true，计 overflowing。
 * - ⑤ 同面积同挑出幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overflowing）/ Empty（未设池面积）/ Failed。
 */
class ReadingimpluviumHost {

    private companion object {
        /** 池面积下限（平方米，判据①）。 */
        const val AREA_MIN = 1f

        /** 池面积上限（平方米，判据①）。 */
        const val AREA_MAX = 30f

        /** 面积折算基准：30 平方米时面积项为 1（判据③）。 */
        const val AREA_BASE = 30f

        /** 面积项权重（判据③）。 */
        const val AREA_WEIGHT = 0.5f

        /** 挑出下限（毫米，判据②）。 */
        const val OVER_MIN = 200

        /** 挑出上限（毫米，判据②）。 */
        const val OVER_MAX = 2500

        /** 挑出折算基准：2500mm 时挑出项为 1（判据③）。 */
        const val OVER_BASE = 2500f

        /** 挑出项权重（判据③）。 */
        const val OVER_WEIGHT = 0.5f

        /** 反射度下限（判据③）。 */
        const val REFLECTION_MIN = 0f

        /** 反射度上限（判据③）。 */
        const val REFLECTION_MAX = 1f

        /** 溢水闸门：挑出严格小于 500mm 才计入溢水（判据④）。 */
        const val OVERFLOW_GATE = 500
    }

    /** 当前蓄水池快照（不可变，外部只读）。 */
    var state: ImpluviumState = ImpluviumState(
        spec = ImpluviumSpec(poolAreaM2 = AREA_MIN, eaveOverhangMm = OVER_MIN),
        reflection = 0f,
        overflowing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingimpluviumStage = ReadingimpluviumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingimpluviumMark = ReadingimpluviumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingimpluviumStats = ReadingimpluviumStats.Empty
        private set

    /** 当前池面积（已钳制）。 */
    private var areaM2: Float = AREA_MIN

    /** 当前挑出（已钳制）。 */
    private var overhang: Int = OVER_MIN

    /** 是否已设池面积（判据⑥ Empty 口径）。 */
    private var areaKnown: Boolean = false

    /** 当前溢水标记（快照回读）。 */
    private var overflowing: Boolean = false

    /** 当前反射度（快照回读）。 */
    private var reflection: Float = 0f

    /** 上一条原始面积；用于判据⑤幂等比对。 */
    private var rawArea: Float? = null

    /** 上一条原始挑出；用于判据⑤幂等比对。 */
    private var rawOverhang: Int? = null

    /** 降级置位：发生过 clamped / overflowing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingimpluviumEvent): ImpluviumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingimpluviumEvent.SetArea -> onSetArea(event.v)
            is ReadingimpluviumEvent.SetOverhang -> onSetOverhang(event.n)
            ReadingimpluviumEvent.Reset -> onReset()
        }
    }

    private fun onSetArea(v: Float): ImpluviumState {
        if (stage == ReadingimpluviumStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("池面积非有限值：$v")
            return state
        }
        areaKnown = true

        // 判据⑤：连续同面积同挑出幂等，早退不改状态，避免重复累加溢水 / 钳制计数。
        val idempotent = rawArea != null && rawArea == v && rawOverhang != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingimpluviumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < AREA_MIN || v > AREA_MAX
        areaM2 = v.coerceIn(AREA_MIN, AREA_MAX)
        rawArea = v

        recomputeReflection()
        // 溢水由挑出闸门判定：面积事件只回读已设挑出的快照标记；挑出未设不得按默认最小值判溢水。
        overflowing = rawOverhang != null && overhang < OVERFLOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingimpluviumMark.CLAMPED
            }
            overflowing -> {
                degraded = true
                stats = stats.copy(overflowingCount = stats.overflowingCount + 1)
                lastMark = ReadingimpluviumMark.OVERFLOWING
            }
            else -> lastMark = ReadingimpluviumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOverhang(n: Int): ImpluviumState {
        if (stage == ReadingimpluviumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设池面积时挑出上报被拒，快照保持 Empty。
        if (!areaKnown) {
            return reject()
        }

        // 判据⑤：连续同挑出同面积幂等，早退不改状态。
        val idempotent = rawArea != null && rawOverhang != null && rawOverhang == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingimpluviumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < OVER_MIN || n > OVER_MAX
        overhang = n.coerceIn(OVER_MIN, OVER_MAX)
        rawOverhang = n

        recomputeReflection()
        overflowing = overhang < OVERFLOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingimpluviumMark.CLAMPED
            }
            overflowing -> {
                degraded = true
                stats = stats.copy(overflowingCount = stats.overflowingCount + 1)
                lastMark = ReadingimpluviumMark.OVERFLOWING
            }
            else -> lastMark = ReadingimpluviumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：反射度 = min(1, 面积/30×0.5 + 挑出/2500×0.5)，再钳到 [0, 1]。 */
    private fun recomputeReflection() {
        val areaPart = areaM2 / AREA_BASE * AREA_WEIGHT
        val overPart = overhang.toFloat() / OVER_BASE * OVER_WEIGHT
        val rawReflection = areaPart + overPart
        reflection = min(REFLECTION_MAX, rawReflection.coerceIn(REFLECTION_MIN, REFLECTION_MAX))
    }

    private fun onReset(): ImpluviumState {
        areaM2 = AREA_MIN
        overhang = OVER_MIN
        areaKnown = false
        overflowing = false
        reflection = 0f
        rawArea = null
        rawOverhang = null
        degraded = false
        stage = ReadingimpluviumStage.Empty
        reason = null
        lastMark = ReadingimpluviumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingimpluviumStage.Failed) {
            return
        }
        stage = when {
            !areaKnown -> ReadingimpluviumStage.Empty
            degraded -> ReadingimpluviumStage.Degraded
            else -> ReadingimpluviumStage.Ready
        }
    }

    private fun reject(): ImpluviumState {
        lastMark = ReadingimpluviumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingimpluviumStage.Failed
        lastMark = ReadingimpluviumMark.INVALID
    }

    private fun publish(): ImpluviumState {
        state = ImpluviumState(
            spec = ImpluviumSpec(poolAreaM2 = areaM2, eaveOverhangMm = overhang),
            reflection = reflection,
            overflowing = overflowing,
        )
        return state
    }
}

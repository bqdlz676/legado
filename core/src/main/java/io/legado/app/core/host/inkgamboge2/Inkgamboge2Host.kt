package io.legado.app.core.host.inkgamboge2

import kotlin.math.min

/**
 * 藤黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例钳制、亮度折算
 * 与溶开 / 发亮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① resinRatio 钳到 [0, 1]，越界计 clamped。
 * - ② waterRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ brightness = min(1, resin×0.55 + water×0.45)，钳到 [0, 1]。
 * - ④ waterRatio > 0.6 判 dissolved=true。
 * - ⑤ 同树脂同水比重复提交幂等，计 idempotent。
 * - ⑥ 四态 Dry / Mixed / Bright / Reset 穷尽。
 */
class Inkgamboge2Host(
    initial: Gamboge2Spec = Gamboge2Spec(RESIN_DEF, WATER_DEF),
) {

    private companion object {
        /** 树脂比下限（判据①）。 */
        const val RESIN_MIN = 0f

        /** 树脂比上限（判据①）。 */
        const val RESIN_MAX = 1f

        /** 水比下限（判据②）。 */
        const val WATER_MIN = 0f

        /** 水比上限（判据②）。 */
        const val WATER_MAX = 1f

        /** 树脂权重（判据③）。 */
        const val RESIN_WEIGHT = 0.55f

        /** 水权重（判据③）。 */
        const val WATER_WEIGHT = 0.45f

        /** 亮度归一上限（判据③）。 */
        const val BRIGHT_MAX = 1f

        /** 溶开闸门：水比严格大于该值判 dissolved（判据④）。 */
        const val DISSOLVE_GATE = 0.6f

        /** 发亮闸门：溶开后亮度严格不低于该值判 Bright（判据⑥）。 */
        const val BRIGHT_GATE = 0.85f

        /** 复位 / 缺省树脂比。 */
        const val RESIN_DEF = 0f

        /** 复位 / 缺省水比。 */
        const val WATER_DEF = 0f
    }

    /** 当前藤黄墨快照（不可变，外部只读）；初始默认值由 init 块 publish 回写。 */
    var state: Gamboge2State = Gamboge2State(
        spec = Gamboge2Spec(RESIN_DEF, WATER_DEF),
        brightness = 0f,
        dissolved = false,
    )
        private set

    /** 宿主显式状态：Dry / Mixed / Bright / Reset。 */
    var stage: Gamboge2Stage = Gamboge2Stage.Dry
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Gamboge2Mark = Gamboge2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkgamboge2Stats = Inkgamboge2Stats.Empty
        private set

    /** 当前树脂比（已钳制）。 */
    private var resin: Float = initial.resinRatio.coerceIn(RESIN_MIN, RESIN_MAX)

    /** 当前水比（已钳制）。 */
    private var water: Float = initial.waterRatio.coerceIn(WATER_MIN, WATER_MAX)

    /** 当前亮度（快照回读）。 */
    private var brightness: Float = 0f

    /** 当前溶开标记（快照回读）。 */
    private var dissolved: Boolean = false

    /** 上一条原始树脂比；用于判据⑤幂等比对。 */
    private var rawResin: Float? = null

    /** 上一条原始水比；用于判据⑤幂等比对。 */
    private var rawWater: Float? = null

    init {
        recomputeBrightness()
        recomputeDissolved()
        publish()
    }

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkgamboge2Event): Gamboge2State {
        stats = stats.bump(eventTotal = 1)
        return when (event) {
            is Inkgamboge2Event.SetResin -> onSetResin(event.r)
            is Inkgamboge2Event.SetWater -> onSetWater(event.w)
            Inkgamboge2Event.Dissolve -> onDissolve()
            Inkgamboge2Event.Reset -> onReset()
        }
    }

    /** 只读快照回读：与 [state] 同源，供接线侧一次性取走。 */
    fun snapshot(): Gamboge2State = state

    private fun onSetResin(r: Float): Gamboge2State {
        // 非有限浮点不参与归一计算，直接拒入，避免 NaN 过渡污染快照。
        if (r.isNaN() || r.isInfinite()) {
            return reject()
        }

        val clamped = r < RESIN_MIN || r > RESIN_MAX
        resin = r.coerceIn(RESIN_MIN, RESIN_MAX)
        val idempotent = rawResin != null && rawWater != null &&
            rawResin == r && rawWater == water
        rawResin = r

        recomputeBrightness()
        recomputeDissolved()
        when {
            clamped -> {
                stats = stats.bump(clamped = 1, success = 1)
                lastMark = Gamboge2Mark.CLAMPED
            }
            idempotent -> {
                stats = stats.bump(idempotent = 1)
                lastMark = Gamboge2Mark.IDEMPOTENT
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Gamboge2Mark.PLAIN
            }
        }
        refreshStageAfterSet()
        return publish()
    }

    private fun onSetWater(w: Float): Gamboge2State {
        if (w.isNaN() || w.isInfinite()) {
            return reject()
        }

        val clamped = w < WATER_MIN || w > WATER_MAX
        water = w.coerceIn(WATER_MIN, WATER_MAX)
        val idempotent = rawWater != null && rawResin != null &&
            rawWater == w && rawResin == resin
        rawWater = w

        recomputeBrightness()
        recomputeDissolved()
        when {
            clamped -> {
                stats = stats.bump(clamped = 1, success = 1)
                lastMark = Gamboge2Mark.CLAMPED
            }
            idempotent -> {
                stats = stats.bump(idempotent = 1)
                lastMark = Gamboge2Mark.IDEMPOTENT
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Gamboge2Mark.PLAIN
            }
        }
        refreshStageAfterSet()
        return publish()
    }

    private fun onDissolve(): Gamboge2State {
        recomputeBrightness()
        recomputeDissolved()
        when {
            !dissolved -> {
                // 水比未过闸门：仍归 Dry，不计发亮。
                stage = Gamboge2Stage.Dry
                stats = stats.bump(success = 1)
                lastMark = Gamboge2Mark.PLAIN
            }
            brightness >= BRIGHT_GATE -> {
                stage = Gamboge2Stage.Bright
                stats = stats.bump(bright = 1, success = 1)
                lastMark = Gamboge2Mark.BRIGHT
            }
            else -> {
                stage = Gamboge2Stage.Mixed
                stats = stats.bump(success = 1)
                lastMark = Gamboge2Mark.PLAIN
            }
        }
        return publish()
    }

    private fun onReset(): Gamboge2State {
        resin = RESIN_DEF
        water = WATER_DEF
        brightness = 0f
        dissolved = false
        rawResin = null
        rawWater = null
        stage = Gamboge2Stage.Reset
        lastMark = Gamboge2Mark.PLAIN
        return publish()
    }

    /** 判据③：brightness = min(1, 树脂×0.55 + 水×0.45)，再钳到 [0, 1]。 */
    private fun recomputeBrightness() {
        val raw = resin * RESIN_WEIGHT + water * WATER_WEIGHT
        brightness = min(BRIGHT_MAX, raw.coerceIn(0f, BRIGHT_MAX))
    }

    /** 判据④：水比严格大于 0.6 判溶开。 */
    private fun recomputeDissolved() {
        dissolved = water > DISSOLVE_GATE
    }

    /** 复位后再设参回到 Dry；Mixed / Bright 在下次 Dissolve 前保持粘性。 */
    private fun refreshStageAfterSet() {
        if (stage == Gamboge2Stage.Reset) {
            stage = Gamboge2Stage.Dry
        }
    }

    private fun reject(): Gamboge2State {
        lastMark = Gamboge2Mark.REJECTED
        stats = stats.bump(rejected = 1)
        return publish()
    }

    private fun publish(): Gamboge2State {
        state = Gamboge2State(
            spec = Gamboge2Spec(resin, water),
            brightness = brightness,
            dissolved = dissolved,
        )
        return state
    }
}

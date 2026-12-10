package io.legado.app.core.host.shelfanthemia

import kotlin.math.min

/**
 * 花叶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，花瓣数 / 节距钳制、
 * 繁密度折算与缠结判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① petals 钳到 [3, 32]，越界计 clamped。
 * - ② tendrilPitchMm 钳到 [2, 60]，越界计 clamped。
 * - ③ density = min(1, 花瓣/32×0.55 + (60 − 节距)/58×0.45)，钳到 [0, 1]。
 * - ④ tendrilPitchMm < 8mm 时 tangled=true，计 tangled。
 * - ⑤ 同花瓣同节距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tangled）/ Empty（未设花瓣）/ Failed。
 */
class ShelfanthemiaHost {

    private companion object {
        /** 花瓣数下限（判据①）。 */
        const val PETALS_MIN = 3

        /** 花瓣数上限（判据①）。 */
        const val PETALS_MAX = 32

        /** 花瓣数折算基准：32 个时花瓣项为 1（判据③）。 */
        const val PETALS_BASE = 32f

        /** 节距下限（毫米，判据②）。 */
        const val PITCH_MIN = 2f

        /** 节距上限（毫米，判据②）。 */
        const val PITCH_MAX = 60f

        /** 节距折算跨度：60 − 2 = 58（判据③）。 */
        const val PITCH_SPAN = 58f

        /** 花瓣项权重（判据③）。 */
        const val PETALS_WEIGHT = 0.55f

        /** 节距项权重（判据③）。 */
        const val PITCH_WEIGHT = 0.45f

        /** 繁密度下限（判据③）。 */
        const val DENSITY_MIN = 0f

        /** 繁密度上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 缠结闸门：节距严格小于 8mm 才计入（判据④）。 */
        const val TANGLE_GATE = 8f
    }

    /** 当前花叶饰快照（不可变，外部只读）。 */
    var state: AnthemiaState = AnthemiaState(
        spec = AnthemiaSpec(petals = PETALS_MIN, tendrilPitchMm = PITCH_MIN),
        density = 0f,
        tangled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: AnthemiaStage = AnthemiaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AnthemiaMark = AnthemiaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfanthemiaStats = ShelfanthemiaStats.Empty
        private set

    /** 当前花瓣数（已钳制）。 */
    private var petals: Int = PETALS_MIN

    /** 当前节距（已钳制）。 */
    private var pitch: Float = PITCH_MIN

    /** 是否已设花瓣数（判据⑥ Empty 口径）。 */
    private var petalsKnown: Boolean = false

    /** 是否已设节距；未设前不触发缠结标记，避免空数据误报。 */
    private var pitchKnown: Boolean = false

    /** 当前缠结标记（快照回读）。 */
    private var tangled: Boolean = false

    /** 当前繁密度（快照回读）。 */
    private var density: Float = 0f

    /** 上一条原始花瓣数；用于判据⑤幂等比对。 */
    private var rawPetals: Int? = null

    /** 上一条原始节距；用于判据⑤幂等比对。 */
    private var rawPitch: Float? = null

    /** 降级置位：发生过 clamped / tangled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: AnthemiaEvent): AnthemiaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is AnthemiaEvent.SetPetals -> onSetPetals(event.n)
            is AnthemiaEvent.SetPitch -> onSetPitch(event.v)
            AnthemiaEvent.Reset -> onReset()
        }
    }

    private fun onSetPetals(n: Int): AnthemiaState {
        if (stage == AnthemiaStage.Failed) {
            return reject()
        }
        petalsKnown = true

        // 判据⑤：连续同花瓣同节距幂等，早退不改状态，避免重复累加缠结 / 钳制计数。
        val idempotent = rawPetals != null && rawPetals == n && rawPitch != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AnthemiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PETALS_MIN || n > PETALS_MAX
        petals = n.coerceIn(PETALS_MIN, PETALS_MAX)
        rawPetals = n

        recomputeDensity()
        // 缠结由节距闸门判定：花瓣事件只回读快照标记，不重复累计缠结计数，避免同态双计。
        tangled = pitchKnown && pitch < TANGLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = AnthemiaMark.CLAMPED
        } else {
            lastMark = AnthemiaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPitch(v: Float): AnthemiaState {
        if (stage == AnthemiaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("卷须节距非有限值：$v")
            return state
        }
        // 判据⑥：未设花瓣数时节距上报被拒，快照保持 Empty。
        if (!petalsKnown) {
            return reject()
        }
        pitchKnown = true

        // 判据⑤：连续同节距同花瓣幂等，早退不改状态。
        val idempotent = rawPetals != null && rawPitch != null && rawPitch == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AnthemiaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PITCH_MIN || v > PITCH_MAX
        pitch = v.coerceIn(PITCH_MIN, PITCH_MAX)
        rawPitch = v

        recomputeDensity()
        tangled = pitch < TANGLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = AnthemiaMark.CLAMPED
            }
            tangled -> {
                degraded = true
                stats = stats.copy(tangledCount = stats.tangledCount + 1)
                lastMark = AnthemiaMark.TANGLED
            }
            else -> lastMark = AnthemiaMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：繁密度 = min(1, 花瓣/32×0.55 + (60 − 节距)/58×0.45)，再钳到 [0, 1]。 */
    private fun recomputeDensity() {
        val petalsPart = petals.toFloat() / PETALS_BASE * PETALS_WEIGHT
        val pitchPart = (PITCH_MAX - pitch) / PITCH_SPAN * PITCH_WEIGHT
        val rawDensity = petalsPart + pitchPart
        density = min(DENSITY_MAX, rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX))
    }

    private fun onReset(): AnthemiaState {
        petals = PETALS_MIN
        pitch = PITCH_MIN
        petalsKnown = false
        pitchKnown = false
        tangled = false
        density = 0f
        rawPetals = null
        rawPitch = null
        degraded = false
        stage = AnthemiaStage.Empty
        reason = null
        lastMark = AnthemiaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == AnthemiaStage.Failed) {
            return
        }
        stage = when {
            !petalsKnown -> AnthemiaStage.Empty
            degraded -> AnthemiaStage.Degraded
            else -> AnthemiaStage.Ready
        }
    }

    private fun reject(): AnthemiaState {
        lastMark = AnthemiaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = AnthemiaStage.Failed
        lastMark = AnthemiaMark.INVALID
    }

    private fun publish(): AnthemiaState {
        state = AnthemiaState(
            spec = AnthemiaSpec(petals = petals, tendrilPitchMm = pitch),
            density = density,
            tangled = tangled,
        )
        return state
    }
}

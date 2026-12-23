package io.legado.app.core.host.inkmanganese

import kotlin.math.min

/**
 * 锰黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锰矿比例钳制、
 * 冷黑浓度折算与结块判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① oreRatio 钳到 [0, 1]，越界计 clamped。
 * - ② bakeStep 钳到 [0, 9]，越界计 clamped。
 * - ③ coolBlack = min(1, 锰矿×0.7 + 温阶/9×0.3)，钳到 [0, 1]。
 * - ④ bakeStep >= 8 时 caked=true，计 caked。
 * - ⑤ 同矿同阶幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / caked）/ Empty（未设锰矿比例）/ Failed。
 */
class InkmanganeseHost {

    private companion object {
        /** 锰矿比例下限（判据①）。 */
        const val ORE_MIN = 0f

        /** 锰矿比例上限（判据①）。 */
        const val ORE_MAX = 1f

        /** 焙烧温阶下限（判据②）。 */
        const val BAKE_MIN = 0

        /** 焙烧温阶上限（判据②）。 */
        const val BAKE_MAX = 9

        /** 焙烧温阶折算基准：满冷黑对应温阶 9（判据③）。 */
        const val BAKE_BASE = 9f

        /** 锰矿项权重（判据③）。 */
        const val ORE_WEIGHT = 0.7f

        /** 温阶项权重（判据③）。 */
        const val BAKE_WEIGHT = 0.3f

        /** 冷黑浓度归一上限（判据③）。 */
        const val COOLBLACK_MAX = 1f

        /** 结块闸门：温阶大于等于 8 判结块（判据④）。 */
        const val CAKE_GATE = 8
    }

    /** 当前锰黑快照（不可变，外部只读）。 */
    var state: ManganeseState = ManganeseState(
        spec = ManganeseSpec(oreRatio = 0f, bakeStep = 0),
        coolBlack = 0f,
        caked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkmanganeseStage = InkmanganeseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkmanganeseMark = InkmanganeseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkmanganeseStats = InkmanganeseStats.Empty
        private set

    /** 当前锰矿比例（已钳制）。 */
    private var ore: Float = 0f

    /** 当前焙烧温阶（已钳制）。 */
    private var bake: Int = 0

    /** 是否已设锰矿比例（判据⑥ Empty 口径）。 */
    private var oreKnown: Boolean = false

    /** 是否已设焙烧温阶；未设前不触发结块回读，避免空数据误报。 */
    private var bakeKnown: Boolean = false

    /** 当前结块标记（快照回读）。 */
    private var caked: Boolean = false

    /** 当前冷黑浓度（快照回读）。 */
    private var coolBlack: Float = 0f

    /** 上一条原始锰矿比例；用于判据⑤幂等比对。 */
    private var rawOre: Float? = null

    /** 上一条原始焙烧温阶；用于判据⑤幂等比对。 */
    private var rawBake: Int? = null

    /** 降级置位：发生过 clamped / caked 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkmanganeseEvent): ManganeseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkmanganeseEvent.SetOre -> onSetOre(event.v)
            is InkmanganeseEvent.SetBake -> onSetBake(event.n)
            InkmanganeseEvent.Reset -> onReset()
        }
    }

    private fun onSetOre(v: Float): ManganeseState {
        if (stage == InkmanganeseStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("锰矿比例非有限值：$v")
            return state
        }
        oreKnown = true

        // 判据⑤：连续同矿同阶幂等，早退不改状态，避免重复累加结块 / 钳制计数。
        val idempotent = rawOre != null && rawOre == v && rawBake != null && rawBake == bake
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmanganeseMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ORE_MIN || v > ORE_MAX
        ore = v.coerceIn(ORE_MIN, ORE_MAX)
        rawOre = v
        rawBake = bake

        recomputeCoolBlack()
        // 结块由温阶闸门判定：锰矿事件只回读快照标记，不重复累计结块计数，避免同态双计。
        caked = bake >= CAKE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkmanganeseMark.CLAMPED
        } else {
            lastMark = InkmanganeseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBake(n: Int): ManganeseState {
        if (stage == InkmanganeseStage.Failed) {
            return reject()
        }
        // 判据⑥：未设锰矿比例时温阶上报被拒，快照保持 Empty。
        if (!oreKnown) {
            return reject()
        }
        bakeKnown = true

        // 判据⑤：连续同阶同矿幂等，早退不改状态。
        val idempotent = rawBake != null && rawBake == n && rawOre != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkmanganeseMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAKE_MIN || n > BAKE_MAX
        bake = n.coerceIn(BAKE_MIN, BAKE_MAX)
        rawBake = n

        recomputeCoolBlack()
        caked = bake >= CAKE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkmanganeseMark.CLAMPED
            }
            caked -> {
                degraded = true
                stats = stats.copy(cakedCount = stats.cakedCount + 1)
                lastMark = InkmanganeseMark.CAKED
            }
            else -> lastMark = InkmanganeseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：冷黑 = min(1, 锰矿×0.7 + 温阶/9×0.3)，再钳到 [0, 1]。 */
    private fun recomputeCoolBlack() {
        val orePart = ore * ORE_WEIGHT
        val bakePart = bake.toFloat() / BAKE_BASE * BAKE_WEIGHT
        val rawCoolBlack = orePart + bakePart
        coolBlack = min(COOLBLACK_MAX, rawCoolBlack.coerceIn(0f, COOLBLACK_MAX))
    }

    private fun onReset(): ManganeseState {
        ore = 0f
        bake = 0
        oreKnown = false
        bakeKnown = false
        caked = false
        coolBlack = 0f
        rawOre = null
        rawBake = null
        degraded = false
        stage = InkmanganeseStage.Empty
        reason = null
        lastMark = InkmanganeseMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkmanganeseStage.Failed) {
            return
        }
        stage = when {
            !oreKnown -> InkmanganeseStage.Empty
            degraded -> InkmanganeseStage.Degraded
            else -> InkmanganeseStage.Ready
        }
    }

    private fun reject(): ManganeseState {
        lastMark = InkmanganeseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkmanganeseStage.Failed
        lastMark = InkmanganeseMark.INVALID
    }

    private fun publish(): ManganeseState {
        state = ManganeseState(
            spec = ManganeseSpec(oreRatio = ore, bakeStep = bake),
            coolBlack = coolBlack,
            caked = caked,
        )
        return state
    }
}

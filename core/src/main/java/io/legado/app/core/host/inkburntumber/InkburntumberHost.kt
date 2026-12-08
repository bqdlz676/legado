package io.legado.app.core.host.inkburntumber

import kotlin.math.abs
import kotlin.math.min

/**
 * 焦赭墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，煅温钳制、
 * 暖褐深度折算与发黑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① calcineTempC 钳到 [120, 600]，越界计 clamped。
 * - ② ironOxideRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ warmth = min(1, 煅温/600×0.5 + (1 − |铁氧比−0.4|/1.0)×0.5)，钳到 [0, 1]。
 * - ④ calcineTempC > 520 时 blackened=true，计 blackened；只在 false→true 跃迁时落
 *   一次账，重复落定事件不重复累计。
 * - ⑤ 同温同铁幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / blackened）/ Empty（未设煅温）/ Failed。
 */
class InkburntumberHost {

    private companion object {
        /** 煅温下限（判据①）。 */
        const val TEMP_MIN = 120f

        /** 煅温上限（判据①）。 */
        const val TEMP_MAX = 600f

        /** 铁氧比下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁氧比上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 煅温折算分母：满暖褐深度对应 600℃（判据③）。 */
        const val TEMP_BASE = 600f

        /** 铁氧比甜点位：距 0.4 越近越暖（判据③）。 */
        const val IRON_SWEET = 0.4f

        /** 铁氧比折算跨度（判据③）。 */
        const val IRON_SPAN = 1.0f

        /** 煅温权重（判据③）。 */
        const val TEMP_WEIGHT = 0.5f

        /** 铁氧权重（判据③）。 */
        const val IRON_WEIGHT = 0.5f

        /** 暖褐深度归一上限（判据③）。 */
        const val WARMTH_MAX = 1f

        /** 发黑阈值：煅温严格大于该值判发黑（判据④）。 */
        const val BLACKEN_GATE = 520f
    }

    /** 当前焦赭墨快照（不可变，外部只读）。 */
    var state: BurntumberState = BurntumberState(
        spec = BurntumberSpec(calcineTempC = 0f, ironOxideRatio = 0f),
        warmth = 0f,
        blackened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkburntumberStage = InkburntumberStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkburntumberMark = InkburntumberMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkburntumberStats = InkburntumberStats.Empty
        private set

    /** 当前煅温（已钳制）。 */
    private var tempC: Float = 0f

    /** 当前铁氧比（已钳制）。 */
    private var iron: Float = 0f

    /** 是否已设煅温（判据⑥ Empty 口径）。 */
    private var tempKnown: Boolean = false

    /** 当前发黑标记（快照回读）。 */
    private var blackened: Boolean = false

    /** 当前暖褐深度（快照回读）。 */
    private var warmth: Float = 0f

    /** 上一条原始煅温；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 上一条原始铁氧比；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 降级置位：发生过 clamped / blackened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkburntumberEvent): BurntumberState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkburntumberEvent.SetTemp -> onSetTemp(event.t)
            is InkburntumberEvent.SetIron -> onSetIron(event.r)
            InkburntumberEvent.Reset -> onReset()
        }
    }

    private fun onSetTemp(t: Float): BurntumberState {
        if (stage == InkburntumberStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("煅烧温非有限值：$t")
            return state
        }
        tempKnown = true

        // 判据⑤：连续同温同铁幂等，早退不改状态，避免重复累加发黑 / 钳制计数。
        val idempotent = rawTemp != null && rawTemp == t && rawIron != null && rawIron == iron
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkburntumberMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        tempC = t.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = t
        rawIron = iron

        recomputeWarmth()
        val wasBlackened = blackened
        val blackenedNow = tempC > BLACKEN_GATE
        blackened = blackenedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkburntumberMark.CLAMPED
            }
            blackenedNow -> {
                degraded = true
                if (!wasBlackened) {
                    stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
                }
                lastMark = InkburntumberMark.BLACKENED
            }
            else -> lastMark = InkburntumberMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(r: Float): BurntumberState {
        if (stage == InkburntumberStage.Failed) {
            return reject()
        }
        // 判据⑥：未设煅温时铁氧上报被拒，快照保持 Empty。
        if (!tempKnown) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("铁氧比非有限值：$r")
            return state
        }

        // 判据⑤：连续同铁同温幂等，早退不改状态。
        val idempotent = rawTemp != null && rawIron != null && rawIron == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkburntumberMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < IRON_MIN || r > IRON_MAX
        iron = r.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = r

        recomputeWarmth()
        val wasBlackened = blackened
        val blackenedNow = tempC > BLACKEN_GATE
        blackened = blackenedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkburntumberMark.CLAMPED
            }
            blackenedNow -> {
                degraded = true
                if (!wasBlackened) {
                    stats = stats.copy(blackenedCount = stats.blackenedCount + 1)
                }
                lastMark = InkburntumberMark.BLACKENED
            }
            else -> lastMark = InkburntumberMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BurntumberState {
        tempC = 0f
        iron = 0f
        tempKnown = false
        blackened = false
        warmth = 0f
        rawTemp = null
        rawIron = null
        degraded = false
        stage = InkburntumberStage.Empty
        reason = null
        lastMark = InkburntumberMark.PLAIN
        return publish()
    }

    /** 判据③：暖褐深度 = min(1, 煅温/600×0.5 + (1 − |铁氧比−0.4|/1.0)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeWarmth() {
        val tempRatio = tempC / TEMP_BASE
        val ironRatio = 1f - abs(iron - IRON_SWEET) / IRON_SPAN
        val raw = tempRatio * TEMP_WEIGHT + ironRatio * IRON_WEIGHT
        warmth = min(WARMTH_MAX, raw.coerceIn(0f, WARMTH_MAX))
    }

    private fun refreshStage() {
        if (stage == InkburntumberStage.Failed) {
            return
        }
        stage = when {
            !tempKnown -> InkburntumberStage.Empty
            degraded -> InkburntumberStage.Degraded
            else -> InkburntumberStage.Ready
        }
    }

    private fun reject(): BurntumberState {
        lastMark = InkburntumberMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkburntumberStage.Failed
        lastMark = InkburntumberMark.INVALID
    }

    private fun publish(): BurntumberState {
        state = BurntumberState(
            spec = BurntumberSpec(calcineTempC = tempC, ironOxideRatio = iron),
            warmth = warmth,
            blackened = blackened,
        )
        return state
    }
}

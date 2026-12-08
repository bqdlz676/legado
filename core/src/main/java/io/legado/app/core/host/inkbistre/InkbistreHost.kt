package io.legado.app.core.host.inkbistre

import io.legado.app.core.host.inkbistre.BistreSpec
import io.legado.app.core.host.inkbistre.BistreState
import io.legado.app.core.host.inkbistre.InkbistreEvent
import io.legado.app.core.host.inkbistre.InkbistreMark
import io.legado.app.core.host.inkbistre.InkbistreStage
import io.legado.app.core.host.inkbistre.InkbistreStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 焦茶墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，茶汤 / 烘焙温钳制、
 * 褐润度折算与焦苦判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① teaLiquorRatio 钳到 [0, 1]，越界计 clamped。
 * - ② roastTempC 钳到 [60, 200]，越界计 clamped。
 * - ③ mellowness = min(1, 茶汤×0.5 + (1 − |烘焙温−120|/200)×0.5)，钳到 [0, 1]。
 * - ④ roastTempC > 180 时 bitter=true，计 bitter。
 * - ⑤ 同浓度同温幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bitter）/ Empty（未设茶汤）/ Failed。
 */
class InkbistreHost {

    private companion object {
        /** 茶汤浓度下限（判据①）。 */
        const val LIQUOR_MIN = 0f

        /** 茶汤浓度上限（判据①）。 */
        const val LIQUOR_MAX = 1f

        /** 烘焙温下限（摄氏度，判据②）。 */
        const val TEMP_MIN = 60f

        /** 烘焙温上限（摄氏度，判据②）。 */
        const val TEMP_MAX = 200f

        /** 茶汤项权重（判据③）。 */
        const val LIQUOR_WEIGHT = 0.5f

        /** 烘焙温项权重（判据③）。 */
        const val TEMP_WEIGHT = 0.5f

        /** 烘焙温居中基准：120℃ 时烘焙温项最饱满（判据③）。 */
        const val TEMP_CENTER = 120f

        /** 烘焙温偏离基准的归一化跨度（判据③）。 */
        const val TEMP_SPREAD = 200f

        /** 褐润度下限（判据③）。 */
        const val MELLOW_MIN = 0f

        /** 褐润度上限（判据③）。 */
        const val MELLOW_MAX = 1f

        /** 焦苦闸门：烘焙温严格大于 180℃ 才判焦苦（判据④）。 */
        const val BITTER_GATE = 180f
    }

    /** 当前焦茶墨快照（不可变，外部只读）。 */
    var state: BistreState = BistreState(
        spec = BistreSpec(teaLiquorRatio = LIQUOR_MIN, roastTempC = TEMP_MIN),
        mellowness = 0f,
        bitter = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbistreStage = InkbistreStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbistreMark = InkbistreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbistreStats = InkbistreStats.Empty
        private set

    /** 当前茶汤浓度（已钳制）。 */
    private var liquor: Float = LIQUOR_MIN

    /** 当前烘焙温（已钳制）。 */
    private var tempC: Float = TEMP_MIN

    /** 是否已设茶汤（判据⑥ Empty 口径）。 */
    private var liquorKnown: Boolean = false

    /** 是否已设烘焙温；未设前不触发焦苦标记，避免空数据误报。 */
    private var tempKnown: Boolean = false

    /** 当前焦苦标记（快照回读）。 */
    private var bitter: Boolean = false

    /** 当前褐润度（快照回读）。 */
    private var mellowness: Float = 0f

    /** 上一条原始茶汤浓度；用于判据⑤幂等比对。 */
    private var rawLiquor: Float? = null

    /** 上一条原始烘焙温；用于判据⑤幂等比对。 */
    private var rawTemp: Float? = null

    /** 降级置位：发生过 clamped / bitter 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbistreEvent): BistreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbistreEvent.SetLiquor -> onSetLiquor(event.r)
            is InkbistreEvent.SetTemp -> onSetTemp(event.t)
            InkbistreEvent.Reset -> onReset()
        }
    }

    private fun onSetLiquor(r: Float): BistreState {
        if (stage == InkbistreStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("茶汤浓度非有限值：$r")
            return state
        }
        liquorKnown = true

        // 判据⑤：连续同浓度同温幂等，早退不改状态，避免重复累加焦苦 / 钳制计数。
        val idempotent = rawLiquor != null && rawLiquor == r && rawTemp != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbistreMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < LIQUOR_MIN || r > LIQUOR_MAX
        liquor = r.coerceIn(LIQUOR_MIN, LIQUOR_MAX)
        rawLiquor = r

        recomputeMellowness()
        // 焦苦由烘焙温闸门共同判定：茶汤事件只回读快照标记，不重复累计焦苦计数，避免同态双计。
        bitter = tempKnown && tempC > BITTER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkbistreMark.CLAMPED
        } else {
            lastMark = InkbistreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): BistreState {
        if (stage == InkbistreStage.Failed) {
            return reject()
        }
        // 反例边界：非有限温度直接落 Failed，优先于未设茶汤的拒绝支路。
        if (!t.isFinite()) {
            fail("烘焙温非有限值：$t")
            return state
        }
        // 判据⑥：未设茶汤时烘焙温上报被拒，快照保持 Empty。
        if (!liquorKnown) {
            return reject()
        }
        tempKnown = true

        // 判据⑤：连续同温同浓度幂等，早退不改状态。
        val idempotent = rawLiquor != null && rawTemp != null && rawTemp == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbistreMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TEMP_MIN || t > TEMP_MAX
        tempC = t.coerceIn(TEMP_MIN, TEMP_MAX)
        rawTemp = t

        recomputeMellowness()
        bitter = tempC > BITTER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbistreMark.CLAMPED
            }
            bitter -> {
                degraded = true
                stats = stats.copy(bitterCount = stats.bitterCount + 1)
                lastMark = InkbistreMark.BITTER
            }
            else -> lastMark = InkbistreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：褐润度 = min(1, 茶汤×0.5 + (1 − |烘焙温−120|/200)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeMellowness() {
        val liquorPart = liquor * LIQUOR_WEIGHT
        val tempPart = (1f - abs(tempC - TEMP_CENTER) / TEMP_SPREAD) * TEMP_WEIGHT
        val rawMellow = liquorPart + tempPart
        mellowness = min(MELLOW_MAX, rawMellow.coerceIn(MELLOW_MIN, MELLOW_MAX))
    }

    private fun onReset(): BistreState {
        liquor = LIQUOR_MIN
        tempC = TEMP_MIN
        liquorKnown = false
        tempKnown = false
        bitter = false
        mellowness = 0f
        rawLiquor = null
        rawTemp = null
        degraded = false
        stage = InkbistreStage.Empty
        reason = null
        lastMark = InkbistreMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkbistreStage.Failed) {
            return
        }
        stage = when {
            !liquorKnown -> InkbistreStage.Empty
            degraded -> InkbistreStage.Degraded
            else -> InkbistreStage.Ready
        }
    }

    private fun reject(): BistreState {
        lastMark = InkbistreMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkbistreStage.Failed
        lastMark = InkbistreMark.INVALID
    }

    private fun publish(): BistreState {
        state = BistreState(
            spec = BistreSpec(teaLiquorRatio = liquor, roastTempC = tempC),
            mellowness = mellowness,
            bitter = bitter,
        )
        return state
    }
}

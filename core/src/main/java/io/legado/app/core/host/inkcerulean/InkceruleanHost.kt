package io.legado.app.core.host.inkcerulean

import kotlin.math.min

import io.legado.app.core.host.inkcerulean.CeruleanSpec
import io.legado.app.core.host.inkcerulean.CeruleanState
import io.legado.app.core.host.inkcerulean.InkceruleanEvent
import io.legado.app.core.host.inkcerulean.InkceruleanMark
import io.legado.app.core.host.inkcerulean.InkceruleanStage
import io.legado.app.core.host.inkcerulean.InkceruleanStats

/**
 * 天青状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钴蓝份 / 蜡比钳制与
 * 发闷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cobaltParts 钳到 [0, 12]，越界计 clamped。
 * - ② waxRatio 钳到 [0, 1]，非有限浮点落 Failed 计 invalid。
 * - ③ sky = 钴蓝份/12×0.7 + (1 − 蜡比)×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ waxRatio > 0.75f 时 flat=true，计 flat（0.75 不判）。
 * - ⑤ 同 cobalt / wax 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / flat）/ Empty（未设钴蓝份）/ Failed；wax 先于 cobalt 判 rejected。
 */
class InkceruleanHost {

    private companion object {
        /** 钴蓝份下限（判据①）。 */
        const val COBALT_MIN = 0

        /** 钴蓝份上限（判据①）。 */
        const val COBALT_MAX = 12

        /** 蜡比下限（判据②）。 */
        const val WAX_MIN = 0f

        /** 蜡比上限（判据②）。 */
        const val WAX_MAX = 1f

        /** 发闷阈值：蜡比严格大于此值判 flat（判据④）。 */
        const val FLAT_ABOVE = 0.75f

        /** 钴蓝份折合明亮度权重（判据③）。 */
        const val WEIGHT_COBALT = 0.7f

        /** 蜡比折合明亮度权重（判据③）。 */
        const val WEIGHT_WAX = 0.3f
    }

    /** 当前天青快照（不可变，外部只读）；未设钴蓝份时规格为零值。 */
    var state: CeruleanState = CeruleanState(
        spec = CeruleanSpec(cobaltParts = 0, waxRatio = 0f),
        sky = 0f,
        flat = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkceruleanStage = InkceruleanStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkceruleanMark = InkceruleanMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkceruleanStats = InkceruleanStats.Empty
        private set

    /** 当前钴蓝份；null 表示未设钴蓝份（Empty）。 */
    private var cobalt: Int? = null

    /** 当前蜡比（判据②）。 */
    private var wax: Float = 0f

    /** 是否已设过钴蓝份；未设落 Empty（判据⑥）。 */
    private var cobaltSet: Boolean = false

    /** 蜡比是否已设过；用于区分首次下发与同值幂等。 */
    private var waxSet: Boolean = false

    /** 降级置位：发生过 clamped / flat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkceruleanEvent): CeruleanState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkceruleanEvent.SetCobalt -> onSetCobalt(event.n)
            is InkceruleanEvent.SetWax -> onSetWax(event.v)
            is InkceruleanEvent.Reset -> onReset()
        }
    }

    private fun onSetCobalt(raw: Int): CeruleanState {
        if (stage == InkceruleanStage.Failed) {
            return reject()
        }
        val stored = cobalt
        if (cobaltSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkceruleanMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COBALT_MIN || raw > COBALT_MAX
        cobalt = raw.coerceIn(COBALT_MIN, COBALT_MAX)
        cobaltSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkceruleanMark.CLAMPED else InkceruleanMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWax(raw: Float): CeruleanState {
        if (stage == InkceruleanStage.Failed) {
            return reject()
        }
        if (!cobaltSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("蜡比含非有限浮点值：$raw")
            return state
        }
        if (waxSet && raw == wax) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkceruleanMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < WAX_MIN || raw > WAX_MAX
        wax = raw.coerceIn(WAX_MIN, WAX_MAX)
        waxSet = true
        val flat = wax > FLAT_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (flat) {
            degraded = true
            stats = stats.copy(flatCount = stats.flatCount + 1)
        }
        lastMark = when {
            flat -> InkceruleanMark.FLAT
            clamped -> InkceruleanMark.CLAMPED
            else -> InkceruleanMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CeruleanState {
        cobalt = null
        wax = 0f
        cobaltSet = false
        waxSet = false
        degraded = false
        reason = null
        stage = InkceruleanStage.Empty
        lastMark = InkceruleanMark.PLAIN
        return publish()
    }

    /** 明亮度：钴蓝份/12×0.7 + (1 − 蜡比)×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun skyOf(): Float {
        val cobaltPart = (cobalt ?: 0).toFloat() / COBALT_MAX.toFloat() * WEIGHT_COBALT
        val waxPart = (1f - wax) * WEIGHT_WAX
        val raw = min(1f, cobaltPart + waxPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发闷：蜡比严格大于 0.75（判据④）。 */
    private fun flatOf(): Boolean = wax > FLAT_ABOVE

    private fun refreshStage() {
        if (stage == InkceruleanStage.Failed) {
            return
        }
        stage = when {
            !cobaltSet -> InkceruleanStage.Empty
            degraded -> InkceruleanStage.Degraded
            else -> InkceruleanStage.Ready
        }
    }

    private fun reject(): CeruleanState {
        lastMark = InkceruleanMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkceruleanStage.Failed
        lastMark = InkceruleanMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): CeruleanState {
        val spec = CeruleanSpec(cobaltParts = cobalt ?: 0, waxRatio = wax)
        state = CeruleanState(spec = spec, sky = skyOf(), flat = flatOf())
        return state
    }
}

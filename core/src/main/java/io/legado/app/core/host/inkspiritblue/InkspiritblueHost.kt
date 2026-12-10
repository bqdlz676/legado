package io.legado.app.core.host.inkspiritblue

import kotlin.math.min

import io.legado.app.core.host.inkspiritblue.InkspiritblueEvent
import io.legado.app.core.host.inkspiritblue.InkspiritblueMark
import io.legado.app.core.host.inkspiritblue.InkspiritblueStage
import io.legado.app.core.host.inkspiritblue.InkspiritblueStats
import io.legado.app.core.host.inkspiritblue.SpiritblueSpec
import io.legado.app.core.host.inkspiritblue.SpiritblueState

/**
 * 酒精蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，酒精份 / 胶比钳制与
 * 晕散判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① spiritParts 钳到 [0, 16]，越界计 clamped。
 * - ② gumRatio 钳到 [0, 1]；NaN / 无穷大落 Failed 计 INVALID。
 * - ③ clarity = min(1, 酒精份/16×0.6 + (1−胶比)×0.4)，再钳到 [0,1]。
 * - ④ gumRatio > 0.7f 时 blooming=true，计 blooming。
 * - ⑤ 同酒精份 / 胶比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/blooming）/ Empty（未设酒精份）/ Failed。
 */
class InkspiritblueHost {

    private companion object {
        /** 酒精份下限（判据①）。 */
        const val SPIRIT_MIN = 0

        /** 酒精份上限（判据①）。 */
        const val SPIRIT_MAX = 16

        /** 胶比下限（判据②）。 */
        const val GUM_MIN = 0f

        /** 胶比上限（判据②）。 */
        const val GUM_MAX = 1f

        /** 晕散阈值：胶比严格大于此值判 blooming（判据④）。 */
        const val BLOOMING_ABOVE = 0.7f

        /** 酒精份折合清澈度权重（判据③）。 */
        const val WEIGHT_SPIRIT = 0.6f

        /** 胶比折合清澈度权重（判据③）。 */
        const val WEIGHT_GUM = 0.4f
    }

    /** 当前配色快照（不可变，外部只读）；未设酒精份时规格为零值。 */
    var state: SpiritblueState = SpiritblueState(
        spec = SpiritblueSpec(spiritParts = 0, gumRatio = 0f),
        clarity = 0f,
        blooming = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkspiritblueStage = InkspiritblueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkspiritblueMark = InkspiritblueMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkspiritblueStats = InkspiritblueStats.Empty
        private set

    /** 当前酒精份数；null 表示未设酒精份（Empty）。 */
    private var spirit: Int? = null

    /** 当前胶比（判据②）。 */
    private var gum: Float = 0f

    /** 是否已设过酒精份；未设落 Empty（判据⑥）。 */
    private var spiritSet: Boolean = false

    /** 胶比是否已设过；用于区分首次下发与同值幂等。 */
    private var gumSet: Boolean = false

    /** 降级置位：发生过 clamped / blooming 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkspiritblueEvent): SpiritblueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkspiritblueEvent.SetSpirit -> onSetSpirit(event.n)
            is InkspiritblueEvent.SetGum -> onSetGum(event.v)
            is InkspiritblueEvent.Reset -> onReset()
        }
    }

    private fun onSetSpirit(raw: Int): SpiritblueState {
        if (stage == InkspiritblueStage.Failed) {
            return reject()
        }
        val stored = spirit
        if (spiritSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkspiritblueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SPIRIT_MIN || raw > SPIRIT_MAX
        spirit = raw.coerceIn(SPIRIT_MIN, SPIRIT_MAX)
        spiritSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkspiritblueMark.CLAMPED else InkspiritblueMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGum(raw: Float): SpiritblueState {
        if (stage == InkspiritblueStage.Failed) {
            return reject()
        }
        if (!spiritSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("胶比含非有限浮点值：$raw")
            return state
        }
        if (gumSet && raw == gum) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkspiritblueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GUM_MIN || raw > GUM_MAX
        gum = raw.coerceIn(GUM_MIN, GUM_MAX)
        gumSet = true
        val blooming = gum > BLOOMING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blooming) {
            degraded = true
            stats = stats.copy(bloomingCount = stats.bloomingCount + 1)
        }
        lastMark = when {
            blooming -> InkspiritblueMark.BLOOMING
            clamped -> InkspiritblueMark.CLAMPED
            else -> InkspiritblueMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SpiritblueState {
        spirit = null
        gum = 0f
        spiritSet = false
        gumSet = false
        degraded = false
        reason = null
        stage = InkspiritblueStage.Empty
        lastMark = InkspiritblueMark.PLAIN
        return publish()
    }

    /** 清澈度：酒精份/16×0.6 + (1−胶比)×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun clarityOf(): Float {
        val spiritPart = (spirit ?: 0) / 16f * WEIGHT_SPIRIT
        val gumPart = (1f - gum) * WEIGHT_GUM
        val raw = min(1f, spiritPart + gumPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 晕散：胶比严格大于 0.7（判据④）。 */
    private fun bloomingOf(): Boolean = gum > BLOOMING_ABOVE

    private fun refreshStage() {
        if (stage == InkspiritblueStage.Failed) {
            return
        }
        stage = when {
            !spiritSet -> InkspiritblueStage.Empty
            degraded -> InkspiritblueStage.Degraded
            else -> InkspiritblueStage.Ready
        }
    }

    private fun reject(): SpiritblueState {
        lastMark = InkspiritblueMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkspiritblueStage.Failed
        lastMark = InkspiritblueMark.INVALID
    }

    private fun publish(): SpiritblueState {
        val spec = SpiritblueSpec(spiritParts = spirit ?: 0, gumRatio = gum)
        state = SpiritblueState(spec = spec, clarity = clarityOf(), blooming = bloomingOf())
        return state
    }
}

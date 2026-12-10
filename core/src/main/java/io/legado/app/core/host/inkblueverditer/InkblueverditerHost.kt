package io.legado.app.core.host.inkblueverditer

import kotlin.math.min

import io.legado.app.core.host.inkblueverditer.BlueverditerSpec
import io.legado.app.core.host.inkblueverditer.BlueverditerState
import io.legado.app.core.host.inkblueverditer.InkblueverditerEvent
import io.legado.app.core.host.inkblueverditer.InkblueverditerMark
import io.legado.app.core.host.inkblueverditer.InkblueverditerStage
import io.legado.app.core.host.inkblueverditer.InkblueverditerStats

/**
 * 铜绿蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铜份 / 粉笔比钳制、
 * 色相折算与发粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① copperParts 钳到 [0, 12]，越界计 clamped。
 * - ② chalkRatio 钳到 [0, 1]，非有限浮点落 Failed，越界计 clamped；未设铜份时先到的粉笔事件被拒。
 * - ③ hue = 铜份/12×0.75 + (1 − 粉笔比)×0.25，取 min(1) 后钳到 [0,1]。
 * - ④ chalkRatio > 0.7f 时 chalky=true，计 chalky。
 * - ⑤ 同 copper / chalk 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / chalky）/ Empty（未设铜份）/ Failed。
 */
class InkblueverditerHost {

    private companion object {
        /** 铜份下限（判据①）。 */
        const val COPPER_MIN = 0

        /** 铜份上限（判据①）。 */
        const val COPPER_MAX = 12

        /** 粉笔比下限（判据②）。 */
        const val CHALK_MIN = 0f

        /** 粉笔比上限（判据②）。 */
        const val CHALK_MAX = 1f

        /** 发粉阈值：粉笔比严格大于此值判 chalky（判据④）。 */
        const val CHALKY_ABOVE = 0.7f

        /** 铜份折合色相权重（判据③）。 */
        const val WEIGHT_COPPER = 0.75f

        /** 粉笔项折合色相权重（判据③）。 */
        const val WEIGHT_CHALK = 0.25f
    }

    /** 当前铜绿蓝快照（不可变，外部只读）；未设铜份时规格为零值。 */
    var state: BlueverditerState = BlueverditerState(
        spec = BlueverditerSpec(copperParts = 0, chalkRatio = 0f),
        hue = 0f,
        chalky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkblueverditerStage = InkblueverditerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkblueverditerMark = InkblueverditerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkblueverditerStats = InkblueverditerStats.Empty
        private set

    /** 当前铜份份数；null 表示未设铜份（Empty）。 */
    private var copper: Int? = null

    /** 当前粉笔掺入比（判据②）。 */
    private var chalk: Float = 0f

    /** 是否已设过铜份；未设落 Empty（判据⑥）。 */
    private var copperSet: Boolean = false

    /** 粉笔比是否已设过；用于区分首次下发与同值幂等。 */
    private var chalkSet: Boolean = false

    /** 降级置位：发生过 clamped / chalky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkblueverditerEvent): BlueverditerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkblueverditerEvent.SetCopper -> onSetCopper(event.n)
            is InkblueverditerEvent.SetChalk -> onSetChalk(event.v)
            InkblueverditerEvent.Reset -> onReset()
        }
    }

    private fun onSetCopper(raw: Int): BlueverditerState {
        if (stage == InkblueverditerStage.Failed) {
            return reject()
        }
        val stored = copper
        if (copperSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblueverditerMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COPPER_MIN || raw > COPPER_MAX
        copper = raw.coerceIn(COPPER_MIN, COPPER_MAX)
        copperSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkblueverditerMark.CLAMPED else InkblueverditerMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetChalk(raw: Float): BlueverditerState {
        if (stage == InkblueverditerStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("粉笔掺入比含非有限浮点值：$raw")
            return state
        }
        if (!copperSet) {
            return reject()
        }
        if (chalkSet && raw == chalk) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblueverditerMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CHALK_MIN || raw > CHALK_MAX
        chalk = raw.coerceIn(CHALK_MIN, CHALK_MAX)
        chalkSet = true
        val chalky = chalk > CHALKY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chalky) {
            degraded = true
            stats = stats.copy(chalkyCount = stats.chalkyCount + 1)
        }
        lastMark = when {
            chalky -> InkblueverditerMark.CHALKY
            clamped -> InkblueverditerMark.CLAMPED
            else -> InkblueverditerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BlueverditerState {
        copper = null
        chalk = 0f
        copperSet = false
        chalkSet = false
        degraded = false
        reason = null
        stage = InkblueverditerStage.Empty
        lastMark = InkblueverditerMark.PLAIN
        return publish()
    }

    /** 色相：铜份/12×0.75 + (1 − 粉笔比)×0.25，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun hueOf(): Float {
        val copperPart = (copper ?: 0).toFloat() / 12f * WEIGHT_COPPER
        val chalkPart = (1f - chalk) * WEIGHT_CHALK
        val raw = min(1f, copperPart + chalkPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发粉：粉笔比严格大于 0.7（判据④）。 */
    private fun chalkyOf(): Boolean = chalk > CHALKY_ABOVE

    private fun refreshStage() {
        if (stage == InkblueverditerStage.Failed) {
            return
        }
        stage = when {
            !copperSet -> InkblueverditerStage.Empty
            degraded -> InkblueverditerStage.Degraded
            else -> InkblueverditerStage.Ready
        }
    }

    private fun reject(): BlueverditerState {
        lastMark = InkblueverditerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkblueverditerStage.Failed
        lastMark = InkblueverditerMark.INVALID
    }

    private fun publish(): BlueverditerState {
        val spec = BlueverditerSpec(copperParts = copper ?: 0, chalkRatio = chalk)
        state = BlueverditerState(spec = spec, hue = hueOf(), chalky = chalkyOf())
        return state
    }
}

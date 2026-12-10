package io.legado.app.core.host.inkstoneblue

import kotlin.math.min

import io.legado.app.core.host.inkstoneblue.InkstoneblueEvent
import io.legado.app.core.host.inkstoneblue.InkstoneblueMark
import io.legado.app.core.host.inkstoneblue.InkstoneblueStage
import io.legado.app.core.host.inkstoneblue.StoneblueState
import io.legado.app.core.host.inkstoneblue.StoneblueSpec
import io.legado.app.core.host.inkstoneblue.InkstoneblueStats

/**
 * 石青配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，石青份 / 胶比钳制与
 * 颗粒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① azuriteParts 钳到 [0, 14]，越界计 clamped。
 * - ② binderRatio 钳到 [0, 1]；NaN / 无穷大落 Failed 计 INVALID。
 * - ③ coolness = 石青份/14×0.65 + (1−胶比)×0.35，取 min(1) 后钳到 [0,1]。
 * - ④ binderRatio < 0.18f 时 granulating=true，计 granulating；颗粒判定需胶比齐套，
 *   且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同石青份 / 胶比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / granulating）/ Empty（未设石青份）/ Failed。
 */
class InkstoneblueHost {

    private companion object {
        /** 石青份下限（判据①）。 */
        const val AZURITE_MIN = 0

        /** 石青份上限（判据①）。 */
        const val AZURITE_MAX = 14

        /** 胶比下限（判据②）。 */
        const val BINDER_MIN = 0f

        /** 胶比上限（判据②）。 */
        const val BINDER_MAX = 1f

        /** 颗粒阈值：胶比严格小于此值判 granulating（判据④）。 */
        const val GRANULATING_BELOW = 0.18f

        /** 石青份折算冷调权重（判据③）。 */
        const val WEIGHT_AZURITE = 0.65f

        /** 胶比折算冷调权重（判据③）。 */
        const val WEIGHT_BINDER = 0.35f

        /** 石青份满额数（判据③）。 */
        const val AZURITE_FULL = 14
    }

    /** 当前配色快照（不可变，外部只读）；未设石青份时规格为零值。 */
    var state: StoneblueState = StoneblueState(
        spec = StoneblueSpec(azuriteParts = 0, binderRatio = 0f),
        coolness = 0f,
        granulating = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkstoneblueStage = InkstoneblueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkstoneblueMark = InkstoneblueMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkstoneblueStats = InkstoneblueStats.Empty
        private set

    /** 当前石青份；null 表示未设石青份（Empty）。 */
    private var azurite: Int? = null

    /** 当前胶比（判据②）。 */
    private var binder: Float = 0f

    /** 是否已设过石青份；未设落 Empty（判据⑥）。 */
    private var azuriteSet: Boolean = false

    /** 胶比是否已设过；用于区分首次下发与同值幂等。 */
    private var binderSet: Boolean = false

    /** 当前颗粒标记（快照回读）。 */
    private var granulating: Boolean = false

    /** 降级置位：发生过 clamped / granulating 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkstoneblueEvent): StoneblueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkstoneblueEvent.SetAzurite -> onSetAzurite(event.n)
            is InkstoneblueEvent.SetBinder -> onSetBinder(event.v)
            is InkstoneblueEvent.Reset -> onReset()
        }
    }

    private fun onSetAzurite(raw: Int): StoneblueState {
        if (stage == InkstoneblueStage.Failed) {
            return reject()
        }
        val stored = azurite
        if (azuriteSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkstoneblueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < AZURITE_MIN || raw > AZURITE_MAX
        azurite = raw.coerceIn(AZURITE_MIN, AZURITE_MAX)
        azuriteSet = true
        // 判据④：颗粒归属胶比维度；胶比未上报时不据默认零值误置颗粒标记 / 降级锁存。
        granulating = binderSet && binder < GRANULATING_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkstoneblueMark.CLAMPED else InkstoneblueMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBinder(raw: Float): StoneblueState {
        if (stage == InkstoneblueStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("胶比含非有限浮点值：$raw")
            return state
        }
        if (!azuriteSet) {
            return reject()
        }
        if (binderSet && raw == binder) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkstoneblueMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BINDER_MIN || raw > BINDER_MAX
        binder = raw.coerceIn(BINDER_MIN, BINDER_MAX)
        binderSet = true
        val wasGranulating = granulating
        granulating = binder < GRANULATING_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (granulating) {
            degraded = true
            if (!wasGranulating) {
                stats = stats.copy(granulatingCount = stats.granulatingCount + 1)
            }
        }
        lastMark = when {
            granulating -> InkstoneblueMark.GRANULATING
            clamped -> InkstoneblueMark.CLAMPED
            else -> InkstoneblueMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): StoneblueState {
        azurite = null
        binder = 0f
        azuriteSet = false
        binderSet = false
        granulating = false
        degraded = false
        reason = null
        stage = InkstoneblueStage.Empty
        lastMark = InkstoneblueMark.PLAIN
        return publish()
    }

    /** 冷调深度：石青份/14×0.65 + (1−胶比)×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun coolnessOf(): Float {
        val azuritePart = (azurite ?: 0).toFloat() / AZURITE_FULL * WEIGHT_AZURITE
        val binderPart = (1f - binder) * WEIGHT_BINDER
        val raw = min(1f, azuritePart + binderPart)
        return raw.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == InkstoneblueStage.Failed) {
            return
        }
        stage = when {
            !azuriteSet -> InkstoneblueStage.Empty
            degraded -> InkstoneblueStage.Degraded
            else -> InkstoneblueStage.Ready
        }
    }

    private fun reject(): StoneblueState {
        lastMark = InkstoneblueMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkstoneblueStage.Failed
        lastMark = InkstoneblueMark.INVALID
    }

    private fun publish(): StoneblueState {
        val spec = StoneblueSpec(azuriteParts = azurite ?: 0, binderRatio = binder)
        state = StoneblueState(spec = spec, coolness = coolnessOf(), granulating = azuriteSet && granulating)
        return state
    }
}

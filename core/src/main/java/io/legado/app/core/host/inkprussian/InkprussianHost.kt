package io.legado.app.core.host.inkprussian

import kotlin.math.min

import io.legado.app.core.host.inkprussian.InkprussianEvent
import io.legado.app.core.host.inkprussian.InkprussianMark
import io.legado.app.core.host.inkprussian.InkprussianStage
import io.legado.app.core.host.inkprussian.InkprussianStats
import io.legado.app.core.host.inkprussian.PrussianSpec
import io.legado.app.core.host.inkprussian.PrussianState

/**
 * 普鲁士蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铁份 / 酸比钳制与
 * 泛铜判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ironParts 钳到 [0, 16]，越界计 clamped。
 * - ② acidRatio 钳到 [0, 1]，越界计 clamped；非有限浮点（NaN / Inf）落 Failed；未设铁份时先到的酸比被拒。
 * - ③ depth = 铁份/16×0.75 + 酸比×0.25，取 min(1) 后钳到 [0,1]。
 * - ④ acidRatio > 0.6f 时 bronzing=true，计 bronzing（0.6 不判）。
 * - ⑤ 同 iron / acid 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / bronzing）/ Empty（未设铁份）/ Failed。
 */
class InkprussianHost {

    private companion object {
        /** 铁份下限（判据①）。 */
        const val IRON_MIN = 0

        /** 铁份上限（判据①）。 */
        const val IRON_MAX = 16

        /** 酸比下限（判据②）。 */
        const val ACID_MIN = 0f

        /** 酸比上限（判据②）。 */
        const val ACID_MAX = 1f

        /** 泛铜阈值：酸比严格大于此值判 bronzing（判据④）。 */
        const val BRONZING_ABOVE = 0.6f

        /** 铁份浓重度权重（判据③）。 */
        const val WEIGHT_IRON = 0.75f

        /** 酸比浓重度权重（判据③）。 */
        const val WEIGHT_ACID = 0.25f
    }

    /** 当前颜料快照（不可变，外部只读）；未设铁份时规格为零值。 */
    var state: PrussianState = PrussianState(
        spec = PrussianSpec(ironParts = 0, acidRatio = 0f),
        depth = 0f,
        bronzing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkprussianStage = InkprussianStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkprussianMark = InkprussianMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkprussianStats = InkprussianStats.Empty
        private set

    /** 当前铁份份数；null 表示未设铁份（Empty）。 */
    private var iron: Int? = null

    /** 当前酸比（判据②）。 */
    private var acid: Float = 0f

    /** 是否已设过铁份；未设落 Empty（判据⑥）。 */
    private var ironSet: Boolean = false

    /** 酸比是否已设过；用于区分首次下发与同值幂等。 */
    private var acidSet: Boolean = false

    /** 降级置位：发生过 clamped / bronzing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkprussianEvent): PrussianState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkprussianEvent.SetIron -> onSetIron(event.n)
            is InkprussianEvent.SetAcid -> onSetAcid(event.v)
            is InkprussianEvent.Reset -> onReset()
        }
    }

    private fun onSetIron(raw: Int): PrussianState {
        if (stage == InkprussianStage.Failed) {
            return reject()
        }
        val stored = iron
        if (ironSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkprussianMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < IRON_MIN || raw > IRON_MAX
        iron = raw.coerceIn(IRON_MIN, IRON_MAX)
        ironSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) InkprussianMark.CLAMPED else InkprussianMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAcid(raw: Float): PrussianState {
        if (stage == InkprussianStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("酸比含非有限浮点值：$raw")
            return state
        }
        if (!ironSet) {
            return reject()
        }
        if (acidSet && raw == acid) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkprussianMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ACID_MIN || raw > ACID_MAX
        val wasBronzing = bronzingOf()
        acid = raw.coerceIn(ACID_MIN, ACID_MAX)
        acidSet = true
        val bronzingNow = acid > BRONZING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (bronzingNow) {
            degraded = true
            if (!wasBronzing) {
                stats = stats.copy(bronzingCount = stats.bronzingCount + 1)
            }
        }
        lastMark = when {
            bronzingNow -> InkprussianMark.BRONZING
            clamped -> InkprussianMark.CLAMPED
            else -> InkprussianMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PrussianState {
        iron = null
        acid = 0f
        ironSet = false
        acidSet = false
        degraded = false
        reason = null
        stage = InkprussianStage.Empty
        lastMark = InkprussianMark.PLAIN
        return publish()
    }

    /** 浓重度：铁份/16×0.75 + 酸比×0.25，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun depthOf(): Float {
        val ironPart = (iron ?: 0).toFloat() / IRON_MAX.toFloat() * WEIGHT_IRON
        val acidPart = acid * WEIGHT_ACID
        val raw = min(1f, ironPart + acidPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 泛铜：酸比严格大于 0.6（判据④）。 */
    private fun bronzingOf(): Boolean = acid > BRONZING_ABOVE

    private fun refreshStage() {
        if (stage == InkprussianStage.Failed) {
            return
        }
        stage = when {
            !ironSet -> InkprussianStage.Empty
            degraded -> InkprussianStage.Degraded
            else -> InkprussianStage.Ready
        }
    }

    private fun reject(): PrussianState {
        lastMark = InkprussianMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkprussianStage.Failed
        lastMark = InkprussianMark.INVALID
    }

    private fun publish(): PrussianState {
        val spec = PrussianSpec(ironParts = iron ?: 0, acidRatio = acid)
        state = PrussianState(spec = spec, depth = depthOf(), bronzing = bronzingOf())
        return state
    }
}

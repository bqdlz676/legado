package io.legado.app.core.host.inksoldierred

import kotlin.math.min

import io.legado.app.core.host.inksoldierred.SoldierredEvent
import io.legado.app.core.host.inksoldierred.SoldierredMark
import io.legado.app.core.host.inksoldierred.SoldierredStage
import io.legado.app.core.host.inksoldierred.SoldierredSpec
import io.legado.app.core.host.inksoldierred.SoldierredState
import io.legado.app.core.host.inksoldierred.InksoldierredStats

/**
 * 军服红状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，菘蓝份 / 明矾比钳制与
 * 花斑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① woadParts 钳到 [0, 18]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 1]；NaN / 无穷大校验落 Failed 计 INVALID。
 * - ③ evenness = min(1, 菘蓝份/18×0.65 + 明矾比×0.35)，再钳到 [0,1]。
 * - ④ alumRatio > 0.8f 时 blotchy=true，计 blotchy（0.8 不判）。
 * - ⑤ 同菘蓝份 / 明矾比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/blotchy）/ Empty（未设菘蓝份）/ Failed。
 */
class InksoldierredHost {

    private companion object {
        /** 菘蓝份下限（判据①）。 */
        const val WOAD_MIN = 0

        /** 菘蓝份上限（判据①）。 */
        const val WOAD_MAX = 18

        /** 明矾比下限（判据②）。 */
        const val ALUM_MIN = 0f

        /** 明矾比上限（判据②）。 */
        const val ALUM_MAX = 1f

        /** 花斑阈值：明矾比严格大于此值判 blotchy（判据④）。 */
        const val BLOTCHY_ABOVE = 0.8f

        /** 菘蓝份折合均匀度权重（判据③）。 */
        const val WEIGHT_WOAD = 0.65f

        /** 明矾比折合均匀度权重（判据③）。 */
        const val WEIGHT_ALUM = 0.35f

        /** 菘蓝份折算满额（判据③）。 */
        const val WOAD_DENOM = 18f
    }

    /** 当前军服红快照（不可变，外部只读）；未设菘蓝份时规格为零值。 */
    var state: SoldierredState = SoldierredState(
        spec = SoldierredSpec(woadParts = 0, alumRatio = 0f),
        evenness = 0f,
        blotchy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SoldierredStage = SoldierredStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SoldierredMark = SoldierredMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksoldierredStats = InksoldierredStats.Empty
        private set

    /** 当前菘蓝份数；null 表示未设菘蓝份（Empty）。 */
    private var woad: Int? = null

    /** 当前明矾比（判据②）。 */
    private var alum: Float = 0f

    /** 是否已设过菘蓝份；未设落 Empty（判据⑥）。 */
    private var woadSet: Boolean = false

    /** 明矾比是否已设过；用于区分首次下发与同值幂等。 */
    private var alumSet: Boolean = false

    /** 降级置位：发生过 clamped / blotchy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SoldierredEvent): SoldierredState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SoldierredEvent.SetWoad -> onSetWoad(event.n)
            is SoldierredEvent.SetAlum -> onSetAlum(event.v)
            is SoldierredEvent.Reset -> onReset()
        }
    }

    private fun onSetWoad(raw: Int): SoldierredState {
        if (stage == SoldierredStage.Failed) {
            return reject()
        }
        val stored = woad
        if (woadSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SoldierredMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < WOAD_MIN || raw > WOAD_MAX
        woad = raw.coerceIn(WOAD_MIN, WOAD_MAX)
        woadSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) SoldierredMark.CLAMPED else SoldierredMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(raw: Float): SoldierredState {
        if (stage == SoldierredStage.Failed) {
            return reject()
        }
        if (!woadSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("明矾比含非有限浮点值：$raw")
            return state
        }
        if (alumSet && raw == alum) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = SoldierredMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ALUM_MIN || raw > ALUM_MAX
        val wasBlotchy = blotchyOf()
        alum = raw.coerceIn(ALUM_MIN, ALUM_MAX)
        alumSet = true
        val blotchyNow = alum > BLOTCHY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blotchyNow) {
            degraded = true
            if (!wasBlotchy) {
                stats = stats.copy(blotchyCount = stats.blotchyCount + 1)
            }
        }
        lastMark = when {
            blotchyNow -> SoldierredMark.BLOTCHY
            clamped -> SoldierredMark.CLAMPED
            else -> SoldierredMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SoldierredState {
        woad = null
        alum = 0f
        woadSet = false
        alumSet = false
        degraded = false
        reason = null
        stage = SoldierredStage.Empty
        lastMark = SoldierredMark.PLAIN
        return publish()
    }

    /** 均匀度：菘蓝份/18×0.65 + 明矾比×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun evennessOf(): Float {
        if (!woadSet) {
            return 0f
        }
        val woadPart = (woad ?: 0) / WOAD_DENOM * WEIGHT_WOAD
        val alumPart = alum * WEIGHT_ALUM
        val raw = min(1f, woadPart + alumPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 花斑：明矾比严格大于 0.8f（判据④）。 */
    private fun blotchyOf(): Boolean = alum > BLOTCHY_ABOVE

    private fun refreshStage() {
        if (stage == SoldierredStage.Failed) {
            return
        }
        stage = when {
            !woadSet -> SoldierredStage.Empty
            degraded -> SoldierredStage.Degraded
            else -> SoldierredStage.Ready
        }
    }

    private fun reject(): SoldierredState {
        lastMark = SoldierredMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SoldierredStage.Failed
        lastMark = SoldierredMark.INVALID
    }

    private fun publish(): SoldierredState {
        val spec = SoldierredSpec(woadParts = woad ?: 0, alumRatio = alum)
        state = SoldierredState(spec = spec, evenness = evennessOf(), blotchy = blotchyOf())
        return state
    }
}

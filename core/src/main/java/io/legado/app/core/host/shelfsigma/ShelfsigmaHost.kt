package io.legado.app.core.host.shelfsigma

import io.legado.app.core.host.shelfsigma.ShelfsigmaEvent
import io.legado.app.core.host.shelfsigma.ShelfsigmaMark
import io.legado.app.core.host.shelfsigma.ShelfsigmaStage
import io.legado.app.core.host.shelfsigma.ShelfsigmaStats
import io.legado.app.core.host.shelfsigma.SigmaSpec
import io.legado.app.core.host.shelfsigma.SigmaState

/**
 * 半月形榻状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，榻长 / 凸度钳制与
 * 塌腰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① couchLengthMm 钳到 [600, 2400] mm，越界计 clamped。
 * - ② arcBulge 钳到 [0, 1]，越界计 clamped。
 * - ③ fit = 榻长/2400×0.4 + 凸度×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ arcBulge < 0.2f 时 sagged=true，计 sagged。
 * - ⑤ 同 length / bulge 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / sagged）/ Empty（未设榻长）/ Failed。
 */
class ShelfsigmaHost {

    private companion object {
        /** 榻长下限 mm（判据①）。 */
        const val LENGTH_MIN = 600f

        /** 榻长上限 mm（判据①）。 */
        const val LENGTH_MAX = 2400f

        /** 凸度下限（判据②）。 */
        const val BULGE_MIN = 0f

        /** 凸度上限（判据②）。 */
        const val BULGE_MAX = 1f

        /** 塌腰阈值：凸度严格小于此值判 sagged（判据④）。 */
        const val SAGGED_BELOW = 0.2f

        /** 榻长折合贴合度权重（判据③）。 */
        const val WEIGHT_LENGTH = 0.4f

        /** 凸度折合贴合度权重（判据③）。 */
        const val WEIGHT_BULGE = 0.6f
    }

    /** 当前半月形榻快照（不可变，外部只读）；未设榻长时规格为零值。 */
    var state: SigmaState = SigmaState(
        spec = SigmaSpec(couchLengthMm = 0f, arcBulge = 0f),
        fit = 0f,
        sagged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsigmaStage = ShelfsigmaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsigmaMark = ShelfsigmaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsigmaStats = ShelfsigmaStats.Empty
        private set

    /** 当前榻长 mm；null 表示未设榻长（Empty）。 */
    private var length: Float? = null

    /** 当前弧形凸度（判据②）。 */
    private var bulge: Float = 0f

    /** 是否已设过榻长；未设落 Empty（判据⑥）。 */
    private var lengthSet: Boolean = false

    /** 凸度是否已设过；用于区分首次下发与同值幂等。 */
    private var bulgeSet: Boolean = false

    /** 降级置位：发生过 clamped / sagged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsigmaEvent): SigmaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsigmaEvent.SetLength -> onSetLength(event.v)
            is ShelfsigmaEvent.SetBulge -> onSetBulge(event.v)
            is ShelfsigmaEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(raw: Float): SigmaState {
        if (stage == ShelfsigmaStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("榻长含非有限浮点值：$raw")
            return state
        }
        val stored = length
        if (lengthSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsigmaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LENGTH_MIN || raw > LENGTH_MAX
        length = raw.coerceIn(LENGTH_MIN, LENGTH_MAX)
        lengthSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfsigmaMark.CLAMPED else ShelfsigmaMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBulge(raw: Float): SigmaState {
        if (stage == ShelfsigmaStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("凸度含非有限浮点值：$raw")
            return state
        }
        if (bulgeSet && raw == bulge) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsigmaMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BULGE_MIN || raw > BULGE_MAX
        bulge = raw.coerceIn(BULGE_MIN, BULGE_MAX)
        bulgeSet = true
        val sagged = saggedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (sagged) {
            degraded = true
            stats = stats.copy(saggedCount = stats.saggedCount + 1)
        }
        lastMark = when {
            sagged -> ShelfsigmaMark.SAGGED
            clamped -> ShelfsigmaMark.CLAMPED
            else -> ShelfsigmaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SigmaState {
        length = null
        bulge = 0f
        lengthSet = false
        bulgeSet = false
        degraded = false
        reason = null
        stage = ShelfsigmaStage.Empty
        lastMark = ShelfsigmaMark.PLAIN
        return publish()
    }

    /** 贴合度：榻长/2400×0.4 + 凸度×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun fitOf(): Float {
        val lengthPart = (length ?: 0f) / LENGTH_MAX * WEIGHT_LENGTH
        val bulgePart = bulge * WEIGHT_BULGE
        val raw = minOf(1f, lengthPart + bulgePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 塌腰：凸度严格小于 0.2f（判据④）。 */
    private fun saggedOf(): Boolean = bulgeSet && bulge < SAGGED_BELOW

    private fun refreshStage() {
        if (stage == ShelfsigmaStage.Failed) {
            return
        }
        stage = when {
            !lengthSet -> ShelfsigmaStage.Empty
            degraded -> ShelfsigmaStage.Degraded
            else -> ShelfsigmaStage.Ready
        }
    }

    private fun reject(): SigmaState {
        lastMark = ShelfsigmaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfsigmaStage.Failed
        lastMark = ShelfsigmaMark.INVALID
    }

    private fun publish(): SigmaState {
        val spec = SigmaSpec(couchLengthMm = length ?: 0f, arcBulge = bulge)
        state = SigmaState(spec = spec, fit = fitOf(), sagged = saggedOf())
        return state
    }
}

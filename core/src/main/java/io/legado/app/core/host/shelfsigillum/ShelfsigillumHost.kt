package io.legado.app.core.host.shelfsigillum

import io.legado.app.core.host.shelfsigillum.SigillumEvent
import io.legado.app.core.host.shelfsigillum.ShelfsigillumMark
import io.legado.app.core.host.shelfsigillum.ShelfsigillumStage
import io.legado.app.core.host.shelfsigillum.ShelfsigillumStats
import io.legado.app.core.host.shelfsigillum.SigillumSpec
import io.legado.app.core.host.shelfsigillum.SigillumState

/**
 * 印章状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，印面宽 / 压印次数钳制与
 * 模糊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stampMm 钳到 [10, 60]，越界计 clamped。
 * - ② presses 钳到 [1, 5]，越界计 clamped；未设印面时先到的压印事件被拒。
 * - ③ imprint = 印面宽/60×0.5 + 压印次数/5×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ stampMm > 45 时 blurry=true，计 blurry；只在 false→true 跃迁时落一次账，
 *   重复落定事件不重复累计。
 * - ⑤ 同 stamp / presses 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / blurry）/ Empty（未设印面）/ Failed。
 */
class ShelfsigillumHost {

    private companion object {
        /** 印面宽下限（判据①）。 */
        const val STAMP_MIN = 10

        /** 印面宽上限（判据①）。 */
        const val STAMP_MAX = 60

        /** 压印次数下限（判据②）。 */
        const val PRESSES_MIN = 1

        /** 压印次数上限（判据②）。 */
        const val PRESSES_MAX = 5

        /** 模糊阈值：印面宽严格大于此值判 blurry（判据④）。 */
        const val BLURRY_ABOVE = 45

        /** 印面宽折合清晰度权重（判据③）。 */
        const val WEIGHT_STAMP = 0.5f

        /** 压印次数折合清晰度权重（判据③）。 */
        const val WEIGHT_PRESSES = 0.5f
    }

    /** 当前印章快照（不可变，外部只读）；未设印面时规格为零值。 */
    var state: SigillumState = SigillumState(
        spec = SigillumSpec(stampMm = 0, presses = 0),
        imprint = 0f,
        blurry = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsigillumStage = ShelfsigillumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsigillumMark = ShelfsigillumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsigillumStats = ShelfsigillumStats.Empty
        private set

    /** 当前印面宽；null 表示未设印面（Empty）。 */
    private var stamp: Int? = null

    /** 当前压印次数（判据②）。 */
    private var presses: Int = 0

    /** 是否已设过印面；未设落 Empty（判据⑥）。 */
    private var stampSet: Boolean = false

    /** 压印次数是否已设过；用于区分首次下发与同值幂等。 */
    private var pressesSet: Boolean = false

    /** 当前模糊标记（快照回读）。 */
    private var blurry: Boolean = false

    /** 降级置位：发生过 clamped / blurry 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SigillumEvent): SigillumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SigillumEvent.SetStamp -> onSetStamp(event.mm)
            is SigillumEvent.SetPresses -> onSetPresses(event.n)
            is SigillumEvent.Reset -> onReset()
        }
    }

    private fun onSetStamp(raw: Int): SigillumState {
        if (stage == ShelfsigillumStage.Failed) {
            return reject()
        }
        val stored = stamp
        if (stampSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsigillumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < STAMP_MIN || raw > STAMP_MAX
        stamp = raw.coerceIn(STAMP_MIN, STAMP_MAX)
        stampSet = true
        // 判据④：模糊只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
        val wasBlurry = blurry
        blurry = (stamp ?: 0) > BLURRY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blurry) {
            degraded = true
            if (!wasBlurry) {
                stats = stats.copy(blurryCount = stats.blurryCount + 1)
            }
        }
        lastMark = when {
            blurry -> ShelfsigillumMark.BLURRY
            clamped -> ShelfsigillumMark.CLAMPED
            else -> ShelfsigillumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPresses(raw: Int): SigillumState {
        if (stage == ShelfsigillumStage.Failed) {
            return reject()
        }
        if (!stampSet) {
            return reject()
        }
        if (pressesSet && raw == presses) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsigillumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PRESSES_MIN || raw > PRESSES_MAX
        presses = raw.coerceIn(PRESSES_MIN, PRESSES_MAX)
        pressesSet = true
        blurry = (stamp ?: 0) > BLURRY_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfsigillumMark.CLAMPED else ShelfsigillumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SigillumState {
        stamp = null
        presses = 0
        stampSet = false
        pressesSet = false
        blurry = false
        degraded = false
        reason = null
        stage = ShelfsigillumStage.Empty
        lastMark = ShelfsigillumMark.PLAIN
        return publish()
    }

    /** 清晰度：印面宽/60×0.5 + 压印次数/5×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun imprintOf(): Float {
        val stampPart = (stamp ?: 0).toFloat() / 60f * WEIGHT_STAMP
        val pressesPart = presses / 5f * WEIGHT_PRESSES
        val raw = minOf(1f, stampPart + pressesPart)
        return raw.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ShelfsigillumStage.Failed) {
            return
        }
        stage = when {
            !stampSet -> ShelfsigillumStage.Empty
            degraded -> ShelfsigillumStage.Degraded
            else -> ShelfsigillumStage.Ready
        }
    }

    private fun reject(): SigillumState {
        lastMark = ShelfsigillumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): SigillumState {
        val spec = SigillumSpec(stampMm = stamp ?: 0, presses = presses)
        state = SigillumState(spec = spec, imprint = imprintOf(), blurry = stampSet && blurry)
        return state
    }
}

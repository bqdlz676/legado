package io.legado.app.core.host.shelfrail

import io.legado.app.core.host.shelfrail.RailSpec
import io.legado.app.core.host.shelfrail.RailState
import io.legado.app.core.host.shelfrail.ShelfrailEvent
import io.legado.app.core.host.shelfrail.ShelfrailMark
import io.legado.app.core.host.shelfrail.ShelfrailStage
import io.legado.app.core.host.shelfrail.ShelfrailStats

/**
 * 书架挡条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挡条高 / 倾角钳制
 * 与妨碍取书判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① railHeightMm 钳到 [10, 60]，越界计 clamped。
 * - ② tiltDeg 钳到 [0, 45]，越界计 clamped。
 * - ③ antiFall = min(1, 挡条高/60 × 0.7 + 倾角/45 × 0.3)，钳到 [0, 1]。
 * - ④ tiltDeg > 30 时 blocksRetrieval=true，计 blocks。
 * - ⑤ 同高同倾角重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / blocks）/ Empty（未设挡条高）/ Failed。
 */
class ShelfrailHost {

    private companion object {
        /** 挡条高下限 mm（判据①）。 */
        const val HEIGHT_MIN = 10f

        /** 挡条高上限 mm（判据①）。 */
        const val HEIGHT_MAX = 60f

        /** 倾角下限（判据②）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（判据②）。 */
        const val TILT_MAX = 45f

        /** 妨碍取书倾角阈值（判据④）：严格大于才妨碍。 */
        const val BLOCK_TILT = 30f
    }

    /** 当前挡条快照（不可变，外部只读）。 */
    var state: RailState = RailState(
        spec = RailSpec(railHeightMm = HEIGHT_MIN, tiltDeg = TILT_MIN),
        antiFall = 0f,
        blocksRetrieval = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfrailStage = ShelfrailStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfrailMark = ShelfrailMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfrailStats = ShelfrailStats.Empty
        private set

    /** 挡条高是否已设置；未设置落 Empty（判据⑥）。 */
    private var hasHeight: Boolean = false

    /** 当前挡条高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前倾角（钳制后）。 */
    private var tilt: Float = TILT_MIN

    /** 上一条原始挡条高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 上一条原始倾角；用于判据⑤幂等比对。 */
    private var lastRawTilt: Float? = null

    /** 降级置位：发生过 clamped / blocks 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 当前防倒率快照；Reset 后按下限口径重算，不归零。 */
    private var antiFall: Float = 0f

    /** 当前妨碍取书标记快照。 */
    private var blocks: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfrailEvent): RailState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfrailEvent.SetHeight -> onSetHeight(event.h)
            is ShelfrailEvent.SetTilt -> onSetTilt(event.a)
            ShelfrailEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): RailState {
        if (stage == ShelfrailStage.Failed) {
            return reject()
        }
        if (!h.isFinite()) {
            return fail("挡条高非有限值：$h")
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        hasHeight = true
        val idempotent = lastRawHeight != null && lastRawTilt != null &&
            lastRawHeight == h && lastRawTilt == tilt
        lastRawHeight = h
        lastRawTilt = tilt

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfrailMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfrailMark.IDEMPOTENT
            }
            else -> lastMark = ShelfrailMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTilt(a: Float): RailState {
        if (stage == ShelfrailStage.Failed) {
            return reject()
        }
        // 判据⑥：未设挡条高时倾角动作被拒，快照保持空态。
        if (!hasHeight) {
            return reject()
        }
        if (!a.isFinite()) {
            return fail("倾角非有限值：$a")
        }

        val clamped = a < TILT_MIN || a > TILT_MAX
        tilt = a.coerceIn(TILT_MIN, TILT_MAX)
        val idempotent = lastRawHeight != null && lastRawTilt != null &&
            lastRawHeight == height && lastRawTilt == a
        lastRawHeight = height
        lastRawTilt = a

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfrailMark.CLAMPED
            }
            blocksNow() -> {
                degraded = true
                stats = stats.copy(blocksCount = stats.blocksCount + 1)
                lastMark = ShelfrailMark.BLOCKS
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ShelfrailMark.IDEMPOTENT
            }
            else -> lastMark = ShelfrailMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): RailState {
        height = HEIGHT_MIN
        tilt = TILT_MIN
        hasHeight = false
        lastRawHeight = null
        lastRawTilt = null
        antiFall = computeAntiFall()
        blocks = false
        degraded = false
        stage = ShelfrailStage.Empty
        reason = null
        lastMark = ShelfrailMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfrailStage.Failed) {
            return
        }
        stage = when {
            !hasHeight -> ShelfrailStage.Empty
            degraded -> ShelfrailStage.Degraded
            else -> ShelfrailStage.Ready
        }
    }

    private fun reject(): RailState {
        lastMark = ShelfrailMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): RailState {
        stage = ShelfrailStage.Failed
        reason = message
        lastMark = ShelfrailMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): RailState {
        if (!hasHeight) {
            state = RailState(
                spec = RailSpec(railHeightMm = height, tiltDeg = tilt),
                antiFall = antiFall,
                blocksRetrieval = blocks,
            )
            return state
        }
        antiFall = computeAntiFall()
        blocks = blocksNow()
        state = RailState(
            spec = RailSpec(railHeightMm = height, tiltDeg = tilt),
            antiFall = antiFall,
            blocksRetrieval = blocks,
        )
        return state
    }

    /** 防倒率 = 挡条高/60 × 0.7 + 倾角/45 × 0.3，钳到 [0, 1]（判据③）。 */
    private fun computeAntiFall(): Float {
        val raw = height / HEIGHT_MAX * 0.7f + tilt / TILT_MAX * 0.3f
        return raw.coerceIn(0f, 1f)
    }

    /** 倾角 > 30 即妨碍取书（判据④）。 */
    private fun blocksNow(): Boolean = tilt > BLOCK_TILT
}

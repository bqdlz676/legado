package io.legado.app.core.host.readingbelvedere

import io.legado.app.core.host.readingbelvedere.BelvedereSpec
import io.legado.app.core.host.readingbelvedere.BelvedereState
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereEvent
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereMark
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereStage
import io.legado.app.core.host.readingbelvedere.ReadingbelvedereStats
import kotlin.math.min

/**
 * 阅读望楼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，楼高 / 窗比钳制
 * 与眩晕判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① towerHeightDp 钳到 [600, 2000]，越界计 clamped。
 * - ② windowRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ vista = min(1, 楼高/2000×0.5 + 窗比×0.5)，钳到 [0, 1]。
 * - ④ 楼高 > 1600 且窗比 > 0.8 时 dizzy=true，计 dizzy。
 * - ⑤ 同高同窗重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / dizzy）/ Empty（未设楼高）/ Failed。
 */
class ReadingbelvedereHost {

    private companion object {
        /** 楼高下限（判据①）。 */
        const val HEIGHT_MIN = 600f

        /** 楼高上限（判据①）。 */
        const val HEIGHT_MAX = 2000f

        /** 窗比下限（判据②）。 */
        const val RATIO_MIN = 0f

        /** 窗比上限（判据②）。 */
        const val RATIO_MAX = 1f

        /** 开阔度归一上限（判据③）。 */
        const val VISTA_MAX = 1f

        /** 眩晕楼高阈值（判据④，严格大于）。 */
        const val DIZZY_HEIGHT = 1600f

        /** 眩晕窗比阈值（判据④，严格大于）。 */
        const val DIZZY_RATIO = 0.8f

        /** 楼高在开阔度中的权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.5f

        /** 窗比在开阔度中的权重（判据③）。 */
        const val RATIO_WEIGHT = 0.5f
    }

    /** 当前望楼快照（不可变，外部只读）。 */
    var state: BelvedereState = BelvedereState(
        spec = BelvedereSpec(towerHeightDp = HEIGHT_MIN, windowRatio = RATIO_MIN),
        vista = 0f,
        dizzy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbelvedereStage = ReadingbelvedereStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbelvedereMark = ReadingbelvedereMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbelvedereStats = ReadingbelvedereStats.Empty
        private set

    /** 楼高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightSet: Boolean = false

    /** 当前楼高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前窗比（钳制后）。 */
    private var ratio: Float = RATIO_MIN

    /** 当前眩晕标记（快照回读；记忆前值供边沿收口，避免同态二次累计）。 */
    private var dizzy: Boolean = false

    /** 上一条原始楼高；用于判据⑤幂等比对。 */
    private var lastRawHeight: Float? = null

    /** 上一条原始窗比；用于判据⑤幂等比对。 */
    private var lastRawRatio: Float? = null

    /** 降级置位：发生过 clamped / dizzy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbelvedereEvent): BelvedereState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbelvedereEvent.SetHeight -> onSetHeight(event.h)
            is ReadingbelvedereEvent.SetWindow -> onSetWindow(event.r)
            ReadingbelvedereEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): BelvedereState {
        if (stage == ReadingbelvedereStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("楼高非有限值：$h")
            return state
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightSet = true
        val idempotent = lastRawHeight != null && lastRawRatio != null &&
            lastRawHeight == h && lastRawRatio == ratio
        lastRawHeight = h
        lastRawRatio = ratio

        val wasDizzy = dizzy
        dizzy = isDizzy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbelvedereMark.CLAMPED
            }
            dizzy && !wasDizzy -> {
                degraded = true
                stats = stats.copy(dizzyCount = stats.dizzyCount + 1)
                lastMark = ReadingbelvedereMark.DIZZY
            }
            dizzy -> {
                degraded = true
                lastMark = ReadingbelvedereMark.DIZZY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingbelvedereMark.IDEMPOTENT
            }
            else -> lastMark = ReadingbelvedereMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWindow(r: Float): BelvedereState {
        if (stage == ReadingbelvedereStage.Failed) {
            return reject()
        }
        // 判据⑥：未设楼高时窗比动作被拒，快照保持空态。
        if (!heightSet) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("窗比非有限值：$r")
            return state
        }

        val clamped = r < RATIO_MIN || r > RATIO_MAX
        ratio = r.coerceIn(RATIO_MIN, RATIO_MAX)
        val idempotent = lastRawHeight != null && lastRawRatio != null &&
            lastRawHeight == height && lastRawRatio == r
        lastRawHeight = height
        lastRawRatio = r

        val wasDizzy = dizzy
        dizzy = isDizzy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbelvedereMark.CLAMPED
            }
            dizzy && !wasDizzy -> {
                degraded = true
                stats = stats.copy(dizzyCount = stats.dizzyCount + 1)
                lastMark = ReadingbelvedereMark.DIZZY
            }
            dizzy -> {
                degraded = true
                lastMark = ReadingbelvedereMark.DIZZY
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingbelvedereMark.IDEMPOTENT
            }
            else -> lastMark = ReadingbelvedereMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BelvedereState {
        height = HEIGHT_MIN
        ratio = RATIO_MIN
        heightSet = false
        lastRawHeight = null
        lastRawRatio = null
        dizzy = false
        degraded = false
        stage = ReadingbelvedereStage.Empty
        reason = null
        lastMark = ReadingbelvedereMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbelvedereStage.Failed) {
            return
        }
        stage = when {
            !heightSet -> ReadingbelvedereStage.Empty
            degraded -> ReadingbelvedereStage.Degraded
            else -> ReadingbelvedereStage.Ready
        }
    }

    private fun reject(): BelvedereState {
        lastMark = ReadingbelvedereMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingbelvedereStage.Failed
        lastMark = ReadingbelvedereMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): BelvedereState {
        val vista = computeVista()
        state = BelvedereState(
            spec = BelvedereSpec(towerHeightDp = height, windowRatio = ratio),
            vista = vista,
            dizzy = dizzy,
        )
        return state
    }

    /** 眩晕双条件：楼高 > 1600 且窗比 > 0.8（判据④），均按钳后值判定。 */
    private fun isDizzy(): Boolean = height > DIZZY_HEIGHT && ratio > DIZZY_RATIO

    /** 开阔度 = min(1, 楼高/2000×0.5 + 窗比×0.5)，钳到 [0, 1]（判据③）。 */
    private fun computeVista(): Float {
        val heightTerm = height / HEIGHT_MAX * HEIGHT_WEIGHT
        val ratioTerm = ratio * RATIO_WEIGHT
        return min(VISTA_MAX, (heightTerm + ratioTerm).coerceIn(0f, VISTA_MAX))
    }
}

package io.legado.app.core.host.readingverge

import io.legado.app.core.host.readingverge.ReadingvergeEvent
import io.legado.app.core.host.readingverge.ReadingvergeMark
import io.legado.app.core.host.readingverge.ReadingvergeStage
import io.legado.app.core.host.readingverge.ReadingvergeStats
import io.legado.app.core.host.readingverge.VergeSpec
import io.legado.app.core.host.readingverge.VergeState
import kotlin.math.min

/**
 * 边缘标记状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，页高钳制 / 溢出判定
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① noteCount ≤ 0 不画边缘标记，计 rejected。
 * - ② pageHeightDp 钳到 [320, 1200]，越界计 clamped。
 * - ③ tickDensity = min(1, noteCount×8/pageHeight)，钳到 [0, 1]。
 * - ④ noteCount×8 > pageHeight 溢出 overflow=true，计 overflow。
 * - ⑤ 同 count+height 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / overflow）/ Empty（无批注）/ Failed。
 */
class ReadingvergeHost {

    private companion object {
        /** 页高下限（dp，判据②）。 */
        const val HEIGHT_MIN = 320f

        /** 页高上限（dp，判据②）。 */
        const val HEIGHT_MAX = 1200f

        /** 未设页高时的折算基准（dp）。 */
        const val DEFAULT_HEIGHT = 600f

        /** 每条批注占用的标记高度（判据③④）。 */
        const val TICK_PER_NOTE = 8

        /** 密度上限（判据③）。 */
        const val DENSITY_MAX = 1f
    }

    /** 当前边缘标记快照（不可变，外部只读）。 */
    var state: VergeState = VergeState(
        spec = VergeSpec(noteCount = 0, pageHeightDp = 0f),
        tickDensity = 0f,
        overflow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingvergeStage = ReadingvergeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingvergeMark = ReadingvergeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingvergeStats = ReadingvergeStats.Empty
        private set

    /** 批注数是否已就绪；未就绪落 Empty（判据⑥）。 */
    private var countSet: Boolean = false

    /** 当前批注数量。 */
    private var noteCount: Int = 0

    /** 页高是否已设置；未设置按基准高度折算。 */
    private var heightSet: Boolean = false

    /** 当前页高（dp，钳制后）。 */
    private var pageHeightDp: Float = 0f

    /** 降级置位：发生过 clamped / overflow 即保持，Reset 才清。 */
    private var degraded: Boolean = false
    /** ④ 的负向标记上次值：用于 false→true 跃迁落账，Reset 清。 */
    private var overflow: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingvergeEvent): VergeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingvergeEvent.DataReady -> onDataReady(event.count)
            is ReadingvergeEvent.SetPageHeight -> onSetPageHeight(event.h)
            ReadingvergeEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(count: Int): VergeState {
        if (stage == ReadingvergeStage.Failed) {
            return reject()
        }
        if (count <= 0) {
            return reject()
        }

        val idempotent = countSet && count == noteCount
        noteCount = count
        countSet = true
        // 判据④：页高维未上报时不按兜底默认高度复合误判溢出；齐套后按 false→true 跃迁落账一次。
        val wasOverflow = overflow
        val overflowNow = heightSet && isOverflow()
        overflow = overflowNow
        when {
            overflowNow -> {
                degraded = true
                if (!wasOverflow) {
                    stats = stats.copy(overflowCount = stats.overflowCount + 1)
                }
                lastMark = ReadingvergeMark.OVERFLOW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingvergeMark.IDEMPOTENT
            }
            else -> lastMark = ReadingvergeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPageHeight(h: Float): VergeState {
        if (stage == ReadingvergeStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            return reject()
        }

        val idempotent = heightSet && h == pageHeightDp
        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        pageHeightDp = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        heightSet = true
        val wasOverflow = overflow
        val overflowNow = isOverflow()
        overflow = overflowNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvergeMark.CLAMPED
            }
            overflowNow -> {
                degraded = true
                if (!wasOverflow) {
                    stats = stats.copy(overflowCount = stats.overflowCount + 1)
                }
                lastMark = ReadingvergeMark.OVERFLOW
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingvergeMark.IDEMPOTENT
            }
            else -> lastMark = ReadingvergeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VergeState {
        overflow = false
        countSet = false
        noteCount = 0
        heightSet = false
        pageHeightDp = 0f
        degraded = false
        stage = ReadingvergeStage.Empty
        reason = null
        lastMark = ReadingvergeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingvergeStage.Failed) {
            return
        }
        stage = when {
            !countSet || noteCount <= 0 -> ReadingvergeStage.Empty
            degraded -> ReadingvergeStage.Degraded
            else -> ReadingvergeStage.Ready
        }
    }

    private fun reject(): VergeState {
        lastMark = ReadingvergeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun effectiveHeight(): Float = if (heightSet) pageHeightDp else DEFAULT_HEIGHT

    /** 批注占用高度 > 页高即溢出（判据④）。 */
    private fun isOverflow(): Boolean =
        noteCount.toFloat() * TICK_PER_NOTE.toFloat() > effectiveHeight()

    private fun publish(): VergeState {
        state = VergeState(
            spec = VergeSpec(noteCount = noteCount, pageHeightDp = pageHeightDp),
            tickDensity = computeDensity(),
            overflow = heightSet && overflow,
        )
        return state
    }

    /** 密度 = min(1, 批注数×8/页高)，钳到 [0, 1]（判据③）。 */
    private fun computeDensity(): Float {
        val raw = noteCount.toFloat() * TICK_PER_NOTE.toFloat() / effectiveHeight()
        return min(DENSITY_MAX, raw.coerceIn(0f, DENSITY_MAX))
    }
}

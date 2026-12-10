package io.legado.app.core.host.brushtip

import io.legado.app.core.host.brushtip.BrushtipEvent
import io.legado.app.core.host.brushtip.BrushtipMark
import io.legado.app.core.host.brushtip.BrushtipStage
import io.legado.app.core.host.brushtip.BrushtipState
import io.legado.app.core.host.brushtip.BrushtipStats
import io.legado.app.core.host.brushtip.StrokeSample

/**
 * 笔锋状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [BrushtipEvent]，依据本包冻结的迁移规则产出下一个 [BrushtipState] 与显式
 * [BrushtipStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：speed / pressure 非有限（NaN / Infinite）样本丢弃，计 rejected；
 * - 判据②：speed 钳 [0,3]、pressure 钳 [0,1]，越界计 clamped；
 * - 判据③：width = 基线 × (1 − speed 归一化 × 0.6) × (0.4 + pressure × 0.6)，钳 [1.0, 8.0]；
 * - 判据④：taper 只由 End 触发，取末样本 pressure 倒数，pressure 为 0 时取 1.0，计 tapered；
 * - 判据⑤：样本超 120 条丢最旧，计 trimmed；
 * - 判据⑥：Ready 常规；Degraded 有 rejected / clamped / trimmed；Empty 未落笔；Failed 保留位。
 */
class BrushtipHost {

    /** 当前笔锋快照（不可变，外部只读）。 */
    var state: BrushtipState = BrushtipState(samples = emptyList(), width = WIDTH_BASE, taper = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BrushtipStage = BrushtipStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BrushtipMark = BrushtipMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrushtipStats = BrushtipStats.Empty
        private set

    /** 是否已起笔；未起笔落 Empty。 */
    private var penDown: Boolean = false

    /** 是否出现过 rejected / clamped / trimmed；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，视觉侧不就地改状态，采样与钳制口径只此一处。 */
    fun dispatch(event: BrushtipEvent): BrushtipState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BrushtipEvent.Begin -> onBegin()
            is BrushtipEvent.Feed -> onFeed(event.speed, event.pressure)
            is BrushtipEvent.End -> onEnd()
            is BrushtipEvent.Reset -> onReset()
        }
    }

    private fun onBegin(): BrushtipState {
        penDown = true
        state = BrushtipState(samples = emptyList(), width = WIDTH_BASE, taper = 0f)
        lastMark = BrushtipMark.PLAIN
        refreshStage()
        return state
    }

    private fun onFeed(rawSpeed: Float, rawPressure: Float): BrushtipState {
        // 判据①：非有限（NaN / Infinite）样本丢弃，不计入采样序列。
        val finite = !rawSpeed.isNaN() && !rawSpeed.isInfinite() &&
            !rawPressure.isNaN() && !rawPressure.isInfinite()
        if (!finite) {
            lastMark = BrushtipMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }

        // 判据②：speed 钳 [0,3]，pressure 钳 [0,1]，越界计 clamped。
        val speed = rawSpeed.coerceIn(SPEED_MIN, SPEED_MAX)
        val pressure = rawPressure.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
        val clamped = rawSpeed < SPEED_MIN || rawSpeed > SPEED_MAX ||
            rawPressure < PRESSURE_MIN || rawPressure > PRESSURE_MAX

        val kept = state.samples.toMutableList()
        kept.add(StrokeSample(speed = speed, pressure = pressure))

        // 判据⑤：样本超 120 条丢最旧，计 trimmed。
        var trimmed = false
        if (kept.size > MAX_SAMPLES) {
            kept.removeAt(0)
            trimmed = true
            degradedSeen = true
        }
        if (clamped) {
            degradedSeen = true
        }

        // 判据③：宽度基线公式，结果钳 [1.0, 8.0]。
        val ratio = speed / SPEED_MAX
        val rawWidth = WIDTH_BASE * (1f - ratio * SPEED_WIDTH_FALLOFF) *
            (PRESSURE_WIDTH_FLOOR + pressure * PRESSURE_WIDTH_GAIN)
        val width = rawWidth.coerceIn(WIDTH_MIN, WIDTH_MAX)

        state = BrushtipState(samples = kept, width = width, taper = state.taper)
        lastMark = when {
            trimmed -> BrushtipMark.TRIMMED
            clamped -> BrushtipMark.CLAMPED
            else -> BrushtipMark.PLAIN
        }
        stats = stats.copy(
            clampedCount = stats.clampedCount + if (clamped) 1 else 0,
            trimmedCount = stats.trimmedCount + if (trimmed) 1 else 0,
        )
        refreshStage()
        return state
    }

    private fun onEnd(): BrushtipState {
        // 判据④：taper 只由 End 触发；末样本 pressure 为 0（或无样本）时取 1.0，否则取倒数。
        val last = state.samples.lastOrNull()
        val taper = if (last == null || last.pressure <= 0f) {
            1.0f
        } else {
            1f / last.pressure
        }
        state = state.copy(taper = taper)
        lastMark = BrushtipMark.TAPERED
        stats = stats.copy(taperedCount = stats.taperedCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): BrushtipState {
        penDown = false
        state = BrushtipState(samples = emptyList(), width = WIDTH_BASE, taper = 0f)
        lastMark = BrushtipMark.PLAIN
        refreshStage()
        return state
    }

    /** 按落笔状态与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            degradedSeen -> BrushtipStage.Degraded
            !penDown -> BrushtipStage.Empty
            else -> BrushtipStage.Ready
        }
    }

    companion object {
        /** 判据②：speed 合法区间（下界 0，上界 3）。 */
        const val SPEED_MIN: Float = 0f
        const val SPEED_MAX: Float = 3f

        /** 判据②：pressure 合法区间（下界 0，上界 1）。 */
        const val PRESSURE_MIN: Float = 0f
        const val PRESSURE_MAX: Float = 1f

        /** 判据③：宽度基线与钳制区间。 */
        const val WIDTH_BASE: Float = 4.0f
        const val WIDTH_MIN: Float = 1.0f
        const val WIDTH_MAX: Float = 8.0f

        /** 判据③：速度衰减系数与压感映射系数。 */
        const val SPEED_WIDTH_FALLOFF: Float = 0.6f
        const val PRESSURE_WIDTH_FLOOR: Float = 0.4f
        const val PRESSURE_WIDTH_GAIN: Float = 0.6f

        /** 判据⑤：采样容量上界，超出即丢最旧。 */
        const val MAX_SAMPLES: Int = 120
    }
}

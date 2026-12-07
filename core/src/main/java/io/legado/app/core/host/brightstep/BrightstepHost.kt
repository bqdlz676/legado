package io.legado.app.core.host.brightstep

/**
 * 亮度微调状态机迁移器（纯 JVM 整数，可单测，不碰系统设置）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 自适应步长 `step = 1 + current / 25`，钳在 [1, 5]：近暗端步长小，近亮端步长大。
 * - ② 新亮度 = 当前亮度 + 档位 × 步长，结果钳在 [0, 100]，越界计 `clamped`。
 * - ③ 新亮度为 0 计触下限 `floorHit`，为 100 计触上限 `ceilingHit`。
 * - ④ 档位不在 [-10, 10] 进 Failed，不产生非法快照。
 * - ⑤ 触下限 / 触上限标记优先于钳制与常规标记。
 * - ⑥ 四态 Ready / Degraded（钳制）/ Empty（未微调）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class BrightstepHost {

    private companion object {
        const val MIN_LEVEL = 0
        const val MAX_LEVEL = 100
        const val MIN_DELTA = -10
        const val MAX_DELTA = 10
        const val MIN_STEP = 1
        const val MAX_STEP = 5
    }

    /** 当前微调输出快照（不可变，外部只读）。 */
    var state: StepState = StepState(
        current = MIN_LEVEL,
        step = MIN_STEP,
        appliedDelta = 0,
        floorHit = false,
        ceilingHit = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BrightstepStage = BrightstepStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BrightstepMark = BrightstepMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrightstepStats = BrightstepStats.Empty
        private set

    private var current: Int = MIN_LEVEL
    private var everSet: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BrightstepEvent): StepState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BrightstepEvent.Adjust -> onAdjust(event.deltaSteps)
            is BrightstepEvent.Reset -> onReset()
        }
    }

    private fun onAdjust(delta: Int): StepState {
        if (stage is BrightstepStage.Failed) {
            reject()
            return state
        }
        if (delta !in MIN_DELTA..MAX_DELTA) {
            fail("微调档位越界：delta=$delta")
            return state
        }
        val step = stepAt(current)
        val raw = current + delta * step
        val next = raw.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val clamped = next != raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val floorHit = next == MIN_LEVEL
        val ceilingHit = next == MAX_LEVEL
        if (floorHit) {
            stats = stats.copy(floorHitCount = stats.floorHitCount + 1)
        }
        if (ceilingHit) {
            stats = stats.copy(ceilingHitCount = stats.ceilingHitCount + 1)
        }
        current = next
        everSet = true
        state = StepState(
            current = current,
            step = step,
            appliedDelta = delta,
            floorHit = floorHit,
            ceilingHit = ceilingHit,
        )
        lastMark = when {
            floorHit -> BrightstepMark.FLOORHIT
            ceilingHit -> BrightstepMark.CEILINGHIT
            clamped -> BrightstepMark.CLAMPED
            else -> BrightstepMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): StepState {
        current = MIN_LEVEL
        everSet = false
        degraded = false
        reason = ""
        lastMark = BrightstepMark.PLAIN
        state = StepState(
            current = MIN_LEVEL,
            step = MIN_STEP,
            appliedDelta = 0,
            floorHit = false,
            ceilingHit = false,
        )
        stage = BrightstepStage.Empty
        return state
    }

    /** 自适应步长：当前亮度每 25 档加 1 步长，钳在 [1, 5]。 */
    private fun stepAt(level: Int): Int =
        (MIN_STEP + level / 25).coerceIn(MIN_STEP, MAX_STEP)

    private fun refreshStage() {
        stage = when {
            stage is BrightstepStage.Failed -> BrightstepStage.Failed
            !everSet -> BrightstepStage.Empty
            degraded -> BrightstepStage.Degraded
            else -> BrightstepStage.Ready
        }
    }

    private fun reject() {
        lastMark = BrightstepMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = BrightstepStage.Failed
        lastMark = BrightstepMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}

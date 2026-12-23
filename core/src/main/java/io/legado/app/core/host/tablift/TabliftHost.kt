package io.legado.app.core.host.tablift

/**
 * 按压抬起状态机迁移器（纯 JVM 整数，可单测，不碰触摸框架）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 抬起高度 lift = progress * [MAX_LIFT] / 1000，整数截断，合法域 [0, 240]。
 * - ② 阴影长度 shadowLen = MAX_SHADOW - progress * MAX_SHADOW / 1000，钳在 [0, 120]。
 * - ③ 进度 ≥ [THRESHOLD] 500 记 toggled；进度 = 1000 记饱和，stage 落 Degraded。
 * - ④ 进度不在 [0, 1000] 进 Failed，不产生非法快照。
 * - ⑤ Release 回弹 lift=0、阴影回满，切换结果按上次按压锁存；除零已先判分母 1000 恒定。
 * - ⑥ 四态 Ready / Degraded（饱和）/ Empty（未按压）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class TabliftHost {

    private companion object {
        const val MIN_PROGRESS = 0
        const val MAX_PROGRESS = 1000
        const val THRESHOLD = 500
        const val MAX_LIFT = 240
        const val MAX_SHADOW = 120
    }

    /** 当前按压快照（不可变，外部只读）。 */
    var state: TabliftState = TabliftState(
        progress = MIN_PROGRESS,
        lift = 0,
        shadowLen = MAX_SHADOW,
        toggled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabliftStage = TabliftStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabliftMark = TabliftMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabliftStats = TabliftStats.Empty
        private set

    private var everPressed: Boolean = false
    private var degraded: Boolean = false
    private var latchedToggle: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabliftEvent): TabliftState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabliftEvent.Press -> onPress(event.progress)
            is TabliftEvent.Release -> onRelease()
            is TabliftEvent.Reset -> onReset()
        }
    }

    private fun onPress(progress: Int): TabliftState {
        if (stage is TabliftStage.Failed) {
            reject()
            return state
        }
        if (progress < MIN_PROGRESS || progress > MAX_PROGRESS) {
            fail("按压进度越界：progress=$progress")
            return state
        }
        val lift = progress * MAX_LIFT / MAX_PROGRESS
        val shadowRaw = MAX_SHADOW - progress * MAX_SHADOW / MAX_PROGRESS
        val shadowLen = shadowRaw.coerceIn(0, MAX_SHADOW)
        val toggled = progress >= THRESHOLD
        val saturated = progress == MAX_PROGRESS
        if (toggled) {
            stats = stats.copy(toggleCount = stats.toggleCount + 1)
        }
        if (saturated) {
            stats = stats.copy(saturatedCount = stats.saturatedCount + 1)
        }
        everPressed = true
        degraded = saturated
        latchedToggle = toggled
        state = TabliftState(
            progress = progress,
            lift = lift,
            shadowLen = shadowLen,
            toggled = toggled,
        )
        lastMark = when {
            saturated -> TabliftMark.SATURATED
            toggled -> TabliftMark.TOGGLED
            else -> TabliftMark.PLAIN
        }
        stats = stats.copy(pressCount = stats.pressCount + 1)
        refreshStage()
        return state
    }

    private fun onRelease(): TabliftState {
        if (stage is TabliftStage.Failed) {
            reject()
            return state
        }
        stats = stats.copy(releaseCount = stats.releaseCount + 1)
        state = TabliftState(
            progress = MIN_PROGRESS,
            lift = 0,
            shadowLen = MAX_SHADOW,
            toggled = latchedToggle,
        )
        lastMark = if (latchedToggle) TabliftMark.TOGGLED else TabliftMark.PLAIN
        refreshStage()
        return state
    }

    private fun onReset(): TabliftState {
        everPressed = false
        degraded = false
        latchedToggle = false
        reason = ""
        lastMark = TabliftMark.PLAIN
        state = TabliftState(
            progress = MIN_PROGRESS,
            lift = 0,
            shadowLen = MAX_SHADOW,
            toggled = false,
        )
        stage = TabliftStage.Empty
        return state
    }

    private fun refreshStage() {
        stage = when {
            stage is TabliftStage.Failed -> TabliftStage.Failed
            !everPressed -> TabliftStage.Empty
            degraded -> TabliftStage.Degraded
            else -> TabliftStage.Ready
        }
    }

    private fun reject() {
        lastMark = TabliftMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabliftStage.Failed
        lastMark = TabliftMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}

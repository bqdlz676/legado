package io.legado.app.core.host.brightcurve

/**
 * 亮度曲线状态机迁移器（纯 JVM 整数，可单测，不碰 WindowManager 与系统设置）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 环境亮度 0–100 经整数分段线性换算屏幕亮度：暗段 [0, knee] 从 floorBoost 抬到 knee，
 *   亮段 (knee, 100] 直通到 100；暗端抬升防全黑。
 * - ② 环境亮度越界钳到 [0, 100]，越界计 `clamped`，标记 CLAMPED。
 * - ③ 暗段内屏幕亮度高于环境亮度即计抬升 `boosted`，标记 BOOSTED。
 * - ④ 参数越界（保底不在 [0,15]、拐点不在 [5,60]、保底不小于拐点）进 Failed，不产生非法快照。
 * - ⑤ 输出屏幕亮度钳在 [0, 100]，Boosted 标记优先于钳制与常规标记。
 * - ⑥ 四态 Ready / Degraded（钳制）/ Empty（未设输入）/ Failed（携带 reason，空串表正常）。
 *
 * Host 不取系统时钟；时间类入参一律由壳层以 Long 下发。
 */
class BrightcurveHost {

    private companion object {
        const val MIN_AMBIENT = 0
        const val MAX_AMBIENT = 100
        const val MIN_FLOOR = 0
        const val MAX_FLOOR = 15
        const val MIN_KNEE = 5
        const val MAX_KNEE = 60
    }

    /** 当前曲线输出快照（不可变，外部只读）。 */
    var state: CurveState = CurveState(
        ambient = MIN_AMBIENT,
        floorBoost = MIN_FLOOR,
        knee = MIN_KNEE,
        screen = MIN_AMBIENT,
        boosted = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BrightcurveStage = BrightcurveStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BrightcurveMark = BrightcurveMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrightcurveStats = BrightcurveStats.Empty
        private set

    private var ambient: Int = MIN_AMBIENT
    private var floorBoost: Int = MIN_FLOOR
    private var knee: Int = MIN_KNEE
    private var everSet: Boolean = false
    private var degraded: Boolean = false
    private var lastClamped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BrightcurveEvent): CurveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BrightcurveEvent.SetAmbient -> onSetAmbient(event.ambient)
            is BrightcurveEvent.SetParams -> onSetParams(event.floorBoost, event.knee)
            is BrightcurveEvent.Reset -> onReset()
        }
    }

    private fun onSetAmbient(raw: Int): CurveState {
        if (stage is BrightcurveStage.Failed) {
            reject()
            return state
        }
        val value = raw.coerceIn(MIN_AMBIENT, MAX_AMBIENT)
        lastClamped = value != raw
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        ambient = value
        everSet = true
        apply()
        return state
    }

    private fun onSetParams(rawFloor: Int, rawKnee: Int): CurveState {
        if (stage is BrightcurveStage.Failed) {
            reject()
            return state
        }
        if (rawFloor !in MIN_FLOOR..MAX_FLOOR || rawKnee !in MIN_KNEE..MAX_KNEE || rawFloor >= rawKnee) {
            fail("曲线参数非法：floorBoost=$rawFloor knee=$rawKnee")
            return state
        }
        floorBoost = rawFloor
        knee = rawKnee
        everSet = true
        apply()
        return state
    }

    private fun onReset(): CurveState {
        ambient = MIN_AMBIENT
        floorBoost = MIN_FLOOR
        knee = MIN_KNEE
        everSet = false
        degraded = false
        lastClamped = false
        reason = ""
        lastMark = BrightcurveMark.PLAIN
        state = CurveState(
            ambient = MIN_AMBIENT,
            floorBoost = MIN_FLOOR,
            knee = MIN_KNEE,
            screen = MIN_AMBIENT,
            boosted = false,
        )
        stage = BrightcurveStage.Empty
        return state
    }

    /** 按当前环境亮度 / 参数重算快照；暗段抬升优先于钳制标记。 */
    private fun apply() {
        val screen = if (ambient <= knee) {
            floorBoost + ambient * (knee - floorBoost) / knee
        } else {
            ambient
        }.coerceIn(MIN_AMBIENT, MAX_AMBIENT)
        val boosted = screen > ambient
        if (boosted) {
            stats = stats.copy(boostedCount = stats.boostedCount + 1)
        }
        state = CurveState(
            ambient = ambient,
            floorBoost = floorBoost,
            knee = knee,
            screen = screen,
            boosted = boosted,
        )
        lastMark = when {
            boosted -> BrightcurveMark.BOOSTED
            lastClamped -> BrightcurveMark.CLAMPED
            else -> BrightcurveMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            stage is BrightcurveStage.Failed -> BrightcurveStage.Failed
            !everSet -> BrightcurveStage.Empty
            degraded -> BrightcurveStage.Degraded
            else -> BrightcurveStage.Ready
        }
    }

    private fun reject() {
        lastMark = BrightcurveMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = BrightcurveStage.Failed
        lastMark = BrightcurveMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}

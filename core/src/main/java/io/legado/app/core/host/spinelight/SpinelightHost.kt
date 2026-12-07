package io.legado.app.core.host.spinelight

/** 书脊宽度合法下界。 */
private const val MIN_WIDTH = 1

/** 角度合法下界。 */
private const val MIN_ANGLE = 0

/** 角度合法上界。 */
private const val MAX_ANGLE = 360

/** 亮度满值（千分比）。 */
private const val FULL_BRIGHTNESS = 1000

/** 高光半宽占书脊宽度的分母：四分之一宽。 */
private const val HALF_DIVISOR = 4

/** 侧光区间起（前段）。 */
private const val SIDE_LOW_A = 60

/** 侧光区间止（前段）。 */
private const val SIDE_HIGH_A = 120

/** 侧光区间起（后段）。 */
private const val SIDE_LOW_B = 240

/** 侧光区间止（后段）。 */
private const val SIDE_HIGH_B = 300

/** 文案键：书脊宽度非法。 */
private const val KEY_WIDTH = "spine.light.width"

/** 文案键：光照角度越界。 */
private const val KEY_ANGLE = "spine.light.angle"

/** 文案键：当前角度无光。 */
private const val KEY_DARK = "spine.light.dark"

/** 文案键：需第二次高光。 */
private const val KEY_SECOND = "spine.light.second"

/** 文案键：单高光就绪。 */
private const val KEY_READY = "spine.light.ready"

/**
 * 光照回执：下一态 + 标记 + 可读原因。
 *
 * @param state 迁移后的光照快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或降级原因；就绪为空串
 */
data class SpinelightResult(
    val state: SpinelightState,
    val mark: SpinelightMark,
    val reason: String,
)

/**
 * 书脊光照宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 裁决口径（按优先级先后）：
 * - 书脊宽度非正：失败态，文案键 [KEY_WIDTH]，建议退回默认光照。
 * - 角度越出 0–360：失败态，文案键 [KEY_ANGLE]，按正面光回退。
 * - 亮度为零：空态，文案键 [KEY_DARK]，建议补一盏侧光。
 * - 侧光且高光带过窄：降级态，文案键 [KEY_SECOND]，补第二次高光。
 * - 其余：就绪态，建议为空串。
 */
class SpinelightHost {

    private var angle: Int = 0
    private var spineWidth: Int = 0
    private var outcome: SpinelightOutcome = SpinelightOutcome(0, 0, 0, FULL_BRIGHTNESS, false, KEY_READY, "", SpinelightStage.Ready)
    private var reason: String = ""
    private val recorder = SpinelightStatsRecorder()

    /** 投递一个光照事件，返回迁移回执。 */
    fun accept(event: SpinelightEvent): SpinelightResult {
        recorder.recordEvent()
        return when (event) {
            is SpinelightEvent.Assess -> onAssess(event.angle, event.spineWidth)
            is SpinelightEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpinelightStats = recorder.snapshot()

    /** 当前光照只读快照。 */
    fun state(): SpinelightState = SpinelightState(angle, spineWidth, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): SpinelightStage = outcome.stage

    private fun onAssess(rawAngle: Int, width: Int): SpinelightResult {
        angle = rawAngle
        spineWidth = width
        when {
            width < MIN_WIDTH -> {
                outcome = SpinelightOutcome(0, 0, 0, 0, false, KEY_WIDTH, "书脊宽度非法，退回默认光照宽度", SpinelightStage.Failed)
                reason = "书脊宽度非正，光照失败"
                recorder.recordFailed()
                return SpinelightResult(state(), SpinelightMark.INVALID, reason)
            }
            rawAngle < MIN_ANGLE || rawAngle > MAX_ANGLE -> {
                outcome = SpinelightOutcome(0, 0, 0, 0, false, KEY_ANGLE, "光照角度越界，按正面光回退", SpinelightStage.Failed)
                reason = "角度不在 0–360 区间，光照失败"
                recorder.recordFailed()
                return SpinelightResult(state(), SpinelightMark.INVALID, reason)
            }
            else -> {
                val half = (width / HALF_DIVISOR).coerceAtLeast(1)
                val center = rawAngle * width / MAX_ANGLE
                var start = center - half
                var end = center + half
                if (start < 0) start = 0
                if (end > width) end = width
                if (start > end) {
                    val swap = start
                    start = end
                    end = swap
                }
                val bandWidth = end - start
                val dist = if (rawAngle > 180) rawAngle - 180 else 180 - rawAngle
                val brightness = FULL_BRIGHTNESS - dist * FULL_BRIGHTNESS / 180
                val sideZone = (rawAngle in SIDE_LOW_A..SIDE_HIGH_A) || (rawAngle in SIDE_LOW_B..SIDE_HIGH_B)
                val needSecond = sideZone && bandWidth * 3 < width * 2
                when {
                    brightness <= 0 -> {
                        outcome = SpinelightOutcome(start, end, bandWidth, 0, false, KEY_DARK, "当前角度无光，补一盏侧光再读脊", SpinelightStage.Empty)
                        reason = "亮度为零，进入无光空态"
                        recorder.recordEmpty()
                        return SpinelightResult(state(), SpinelightMark.REJECTED, reason)
                    }
                    needSecond -> {
                        outcome = SpinelightOutcome(start, end, bandWidth, brightness, true, KEY_SECOND, "单侧高光不足，补第二次高光收边", SpinelightStage.Degraded)
                        reason = "侧光高光带过窄，需要二次补光"
                        recorder.recordDegraded()
                        return SpinelightResult(state(), SpinelightMark.CLAMPED, reason)
                    }
                    else -> {
                        outcome = SpinelightOutcome(start, end, bandWidth, brightness, false, KEY_READY, "", SpinelightStage.Ready)
                        reason = ""
                        recorder.recordReady()
                        return SpinelightResult(state(), SpinelightMark.OK, reason)
                    }
                }
            }
        }
    }

    private fun onReset(): SpinelightResult {
        angle = 0
        spineWidth = 0
        outcome = SpinelightOutcome(0, 0, 0, FULL_BRIGHTNESS, false, KEY_READY, "", SpinelightStage.Ready)
        reason = ""
        return SpinelightResult(state(), SpinelightMark.OK, "")
    }
}

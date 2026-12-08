package io.legado.app.core.host.fleckglow

/**
 * 金片反光迁移器（纯 JVM，可单测；全程整数，乘法走 Long）。
 *
 * 判定口径：
 * - 先判时刻、角度、光照合法性，非法落 Failed，不抛异常；
 * - 对齐度 = 1000 − |角度 − 90| × 10，钳制在 0..1000；正对光源（90°）对齐满格；
 * - 反光强度 = 光照 × 对齐度 / 1000，乘积走 Long 后回折 Int；
 * - 反光强度 > 900 判闪白；闪白建议 45° 压光，反光不足 200 建议 90° 迎光。
 */
class FleckglowHost {

    /** 闪白阈值：反光强度严格大于此值即闪白。 */
    private val flashLimit: Int = 900

    /** 反光不足阈值：低于此值建议转向迎光角。 */
    private val dimLimit: Int = 200

    /** 初始占位面孔：未观测。 */
    var state: FleckglowFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FleckglowStage = FleckglowStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FleckglowMark = FleckglowMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FleckglowStats = FleckglowStats.Empty
        private set

    /** 是否完成过至少一次合法观测。 */
    private var observedOnce: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按反光观测或 Reset 分发；
     *  计数与收口在同一处，避免漏计事件或把复位误当成一次观测结论。 */
    fun dispatch(event: FleckglowEvent): FleckglowFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FleckglowEvent.Glow -> glow(event.angle, event.light, event.nowMs)
            FleckglowEvent.Reset -> onReset()
        }
    }

    /** 一次观测，装配对应面孔。 */
    fun glow(angle: Int, light: Int, nowMs: Long): FleckglowFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "glow time is negative")
        }
        if (angle < 0 || angle > 359) {
            return markInvalid("angle-out-of-range", "angle must be 0..359")
        }
        if (light < 0 || light > 1000) {
            return markInvalid("light-out-of-range", "light must be 0..1000")
        }
        observedOnce = true

        val delta = manualAbs(angle - 90)
        val alignment = clamp(1000 - delta * 10, 0, 1000)
        val reflect = (light.toLong() * alignment.toLong() / 1000L).toInt()
        val flashWhite = reflect > flashLimit
        val suggestedAngle = when {
            flashWhite -> 45
            reflect < dimLimit -> 90
            else -> angle
        }

        val face = FleckglowFace(
            angle = angle,
            light = light,
            reflect = reflect,
            flashWhite = flashWhite,
            suggestedAngle = suggestedAngle,
            copyKey = when {
                flashWhite -> "fleckglow.flash"
                reflect < dimLimit -> "fleckglow.dim"
                else -> "fleckglow.warm"
            },
            prompt = "角度 $angle°，光照 $light，反光 $reflect",
        )
        state = face

        if (flashWhite) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = FleckglowMark.DEGRADED
            lastHint = "flash"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = FleckglowMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 对齐度快照：供单测对照口径，0..1000。 */
    fun alignmentOf(angle: Int): Int {
        val delta = manualAbs(angle - 90)
        return clamp(1000 - delta * 10, 0, 1000)
    }

    private fun manualAbs(v: Int): Int = if (v < 0) -v else v

    private fun clamp(v: Int, lo: Int, hi: Int): Int = when {
        v < lo -> lo
        v > hi -> hi
        else -> v
    }

    private fun markInvalid(hint: String, cause: String): FleckglowFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = FleckglowMark.INVALID
        lastHint = hint
        stage = FleckglowStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): FleckglowFace {
        state = emptyFace()
        observedOnce = false
        stage = FleckglowStage.Empty
        reason = ""
        lastMark = FleckglowMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FleckglowStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> FleckglowStage.Degraded
            !observedOnce -> FleckglowStage.Empty
            else -> FleckglowStage.Ready
        }
    }

    private fun emptyFace(): FleckglowFace = FleckglowFace(
        angle = 0,
        light = 0,
        reflect = 0,
        flashWhite = false,
        suggestedAngle = 0,
        copyKey = "",
        prompt = "",
    )
}

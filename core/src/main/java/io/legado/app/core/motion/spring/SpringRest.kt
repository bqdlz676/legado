package io.legado.app.core.motion.spring

import kotlin.math.abs

/**
 * 静止判定阈值：位移双阈值 + 速度双阈值 + 最长收敛帧数兜底。
 *
 * 〔为什么需要本件〕欠阻尼弹簧会在平衡点附近长尾振荡，若只看位移可能永不判停；本件用
 * 「位移与速度同时入阈」判静止，并设最长收敛帧数兜底——到帧数强制收口，不留永不静止的动效。
 *
 * @property dispThreshold 位移阈值：|x| 不大于此值视为位移入阈。
 * @property velThreshold 速度阈值：|v| 不大于此值视为速度入阈。
 * @property maxFrames 最长收敛帧数：超过即兜底判静止，防长尾。
 */
data class RestThresholds(
    val dispThreshold: Double,
    val velThreshold: Double,
    val maxFrames: Int,
) {

    /** 静止结论枚举：进行中 / 双阈值入阈静止 / 帧数兜底静止 / 阈值配置非法。 */
    enum class Verdict {
        /** 仍在运动：位移或速度未入阈，且未触帧兜底。 */
        ACTIVE,

        /** 双阈值同时入阈，自然静止。 */
        RESTED,

        /** 帧数触顶兜底静止：未入阈但已到最长收敛帧，强制收口。 */
        CAPPED_REST,

        /** 阈值配置非法（非有限 / 阈值为负 / 帧数非正）：不判静止。 */
        INVALID,
    }

    /** 阈值配置是否合法：双阈值有限且 ≥0，帧数 >0。 */
    val valid: Boolean
        get() = dispThreshold.isFinite() && velThreshold.isFinite() &&
            dispThreshold >= 0.0 && velThreshold >= 0.0 && maxFrames > 0

    /**
     * 纯判定：给定当前状态与已走帧数，返回结论；不持可变计数，便于单测逐帧复算。
     *
     * @param state 当前弹簧状态
     * @param frames 已推进帧数（从 1 起计）
     */
    fun verdict(state: SpringState, frames: Int): Verdict {
        if (!valid) return Verdict.INVALID
        if (frames >= maxFrames) return Verdict.CAPPED_REST
        val dispIn = abs(state.x) <= dispThreshold
        val velIn = abs(state.v) <= velThreshold
        return if (dispIn && velIn) Verdict.RESTED else Verdict.ACTIVE
    }

    companion object {
        /** 常用阈值：位移 0.5px、速度 2px/s、最长 240 帧（约 4 秒 @60fps）。 */
        val DEFAULT: RestThresholds = RestThresholds(0.5, 2.0, 240)
    }
}

/**
 * 静止判定记录器：逐帧 [observe] 推进计数，收口双阈值与帧数兜底。
 *
 * 〔分工边界〕本件只累计帧计数并调用 [RestThresholds.verdict]；不积分、不读时钟。
 * 帧计数由调用方逐帧驱动，纯 JVM，可离线单测。
 */
class SpringRest(private val thresholds: RestThresholds = RestThresholds.DEFAULT) {

    private var frames: Int = 0

    /** 已观察帧数（只读留痕）。 */
    val observedFrames: Int
        get() = frames

    /**
     * 观察一帧状态。
     *
     * @return 静止结论；[RestThresholds.Verdict.RESTED] / [CAPPED_REST] 即视为可归位。
     */
    fun observe(state: SpringState): RestThresholds.Verdict {
        frames += 1
        return thresholds.verdict(state, frames)
    }

    /** 重置帧计数：新一轮动效开始前调用。 */
    fun reset() {
        frames = 0
    }
}

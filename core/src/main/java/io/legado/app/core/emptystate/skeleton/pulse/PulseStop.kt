package io.legado.app.core.emptystate.skeleton.pulse

/**
 * 脉冲停止 / 降级闸：两类情形把动画摘下来——
 * - reduceMotion（系统减弱动效）：运动归零，块以固定 0.5 不透明度静止呈现；
 * - 容器不可见：相位不推进，不白白消耗一帧时间线求值。
 *
 * 为什么闸口集中在此：推进与取值若散在各页面，降级态容易漏停，出现后台仍在呼吸的骨架。
 * 本类只给布尔与固定不透明度，时间线求值仍回 [PulseTimeline]，不另造一套相位算法。
 */
object PulseStop {

    /** 减弱动效下的固定静止不透明度：半透底色，不闪不晃。 */
    const val REDUCED_MOTION_ALPHA: Float = 0.5f

    /**
     * 当前帧是否推进相位：可见且未开减弱动效才推进；不可见或降级都停住。
     */
    fun shouldAdvance(visible: Boolean, reduceMotion: Boolean): Boolean =
        visible && !reduceMotion

    /**
     * 当前帧不透明度：
     * - 降级态恒为 [REDUCED_MOTION_ALPHA]，不随时间变；
     * - 不可见冻结在规格谷底不透明度，相位不往前走；
     * - 其余按时间线正常求值。
     */
    fun alpha(visible: Boolean, reduceMotion: Boolean, nowMs: Long, spec: PulseSpec): Float {
        if (reduceMotion) return REDUCED_MOTION_ALPHA
        if (!visible) return spec.normalized().minAlpha
        return PulseTimeline.alpha(nowMs, spec)
    }
}

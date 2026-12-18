package io.legado.app.core.theme.v3

/**
 * 动效降级策略（规格 §6.0：强动效遵循「减弱动效」开关退化为静态进度指示；
 * 加载动效不阻塞操作与阅读；未知/缺失开关默认不减弱，不崩）。
 */

/** 动效种类：加载、转场、信息流卡片、点按反馈。 */
enum class MotionKind { LOADING, TRANSITION, FEED_CARD, TAP }

/** 动效档位：常规动画 / 降级静态进度指示。 */
enum class MotionClass { ANIMATED, DEGRADED_STATIC }

/**
 * 动效配置。
 *
 * @param animated 是否保留动画；false 时退化为静态进度指示。
 * @param durationMs 动效时长；降级态恒 0。
 * @param blocking 是否阻塞操作与阅读；加载动效恒 false。
 * @param staticIndicator 降级态静态指示文案；常规态为 null。
 */
data class MotionProfile(
    val motionClass: MotionClass,
    val animated: Boolean,
    val durationMs: Long,
    val blocking: Boolean,
    val staticIndicator: String?,
) {
    /** 加载动效不阻塞操作与阅读（对外口径）。 */
    val loadingNonBlocking: Boolean get() = !blocking
}

/** 动效策略器：无状态、纯函数，不读平台动画器。 */
object MotionPolicy {

    /** 减弱动效开启后的静态进度指示文案。 */
    const val STATIC_INDICATOR_TEXT: String = "静态进度指示"

    /**
     * 取某类动效配置。
     *
     * reduceMotion=true：全部种类降级静态、时长归零、不阻塞；
     * reduceMotion=null：开关未知/缺失，按未关闭处理，保留常规动效；
     * 加载动效任何情况下都不阻塞。
     */
    fun decide(reduceMotion: Boolean?, kind: MotionKind): MotionProfile {
        if (reduceMotion == true) {
            return MotionProfile(
                motionClass = MotionClass.DEGRADED_STATIC,
                animated = false,
                durationMs = 0L,
                blocking = false,
                staticIndicator = STATIC_INDICATOR_TEXT,
            )
        }

        val base = when (kind) {
            MotionKind.LOADING -> MotionProfile(
                motionClass = MotionClass.ANIMATED,
                animated = true,
                durationMs = 300L,
                blocking = false,
                staticIndicator = null,
            )
            MotionKind.TRANSITION -> MotionProfile(
                motionClass = MotionClass.ANIMATED,
                animated = true,
                durationMs = 240L,
                blocking = true,
                staticIndicator = null,
            )
            MotionKind.FEED_CARD -> MotionProfile(
                motionClass = MotionClass.ANIMATED,
                animated = true,
                durationMs = 180L,
                blocking = false,
                staticIndicator = null,
            )
            MotionKind.TAP -> MotionProfile(
                motionClass = MotionClass.ANIMATED,
                animated = true,
                durationMs = 120L,
                blocking = false,
                staticIndicator = null,
            )
        }
        // 硬约束：加载动效恒不阻塞，即使后续种类被误标阻塞也在这里兜住。
        return if (kind == MotionKind.LOADING) base.copy(blocking = false) else base
    }
}

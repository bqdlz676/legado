package io.legado.app.core.accessibility

/**
 * 动效减弱策略内核（PRIV-ACCESS-01，纯 JVM，零平台依赖）。
 *
 * 为什么需要它：适老与低动效用户需要降级到静态呈现；本件判定动效是否减弱、减弱后是否
 * 退静态且不阻塞交互。关键控件的文本替代不受动效策略影响——减弱只降级动效，不摘标签。
 * 不接动画系统、不碰平台服务与 IO。
 */
object ReducedMotionPolicy {

    /** 动效档位：完整动效 / 减弱。 */
    enum class MotionLevel { FULL, REDUCED }

    /** 减弱策略结果（不可变）。 */
    data class MotionPolicy(
        val level: MotionLevel,
        val degradeToStatic: Boolean,
        val blockInteraction: Boolean,
        val keepTextLabel: Boolean,
    )

    /** 按系统 / 设置开关解析档位；非 true 一律完整动效（回落口径）。 */
    fun resolve(reducedMotionEnabled: Boolean): MotionLevel =
        if (reducedMotionEnabled) MotionLevel.REDUCED else MotionLevel.FULL

    /**
     * 判定动效降级口径：减弱 → 退静态、不阻塞交互；完整动效 → 不动。
     * 两种口径下 [MotionPolicy.keepTextLabel] 恒为 true：文本替代不被动效策略摘掉。
     */
    fun policy(reducedMotionEnabled: Boolean): MotionPolicy {
        val level = resolve(reducedMotionEnabled)
        val reduced = level == MotionLevel.REDUCED
        return MotionPolicy(
            level = level,
            degradeToStatic = reduced,
            blockInteraction = false,
            keepTextLabel = true,
        )
    }

    /** 减弱后保留的文本标签：原样返回，动效降级不得改写或清空关键控件标签。 */
    fun staticLabel(label: String): String = label
}

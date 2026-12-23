package io.legado.app.core.goal.progress.target

/**
 * 计量口径：分钟 / 页数 / 字数。三计量并列，目标值与实绩必须同口径；内核不做单位换算。
 *
 * 为什么独立枚举：把口径写进类型，调用侧无法把分钟、页、字数混传；
 * 与 `core.habit.GoalUnit`（仅分钟/页）概念相近但分属不同 FQN，本件只服务阅读目标设定面。
 */
enum class GoalMeasure {
    /** 分钟口径：目标值与实绩均为阅读分钟数。 */
    MINUTES,

    /** 页数口径：目标值与实绩均为阅读页数。 */
    PAGES,

    /** 字数口径：目标值与实绩均为阅读字数。 */
    WORDS;

    /**
     * 该计量的自然日默认目标值。
     * 为什么需要兜底默认：用户填 ≤0 时按此回落，保证生效目标恒 >0，避免下游除零与空目标态。
     */
    val dailyDefault: Long
        get() = when (this) {
            MINUTES -> 30L
            PAGES -> 50L
            WORDS -> 500L
        }
}

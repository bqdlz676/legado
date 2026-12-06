package io.legado.app.core.goal.progress.target

/**
 * 统计周期：自然日 / 自然周 / 自然月。
 *
 * 周期只决定目标倍率与归档口径；本件不读系统钟、不解析日历，具体日期归属由 streak 包日历工具处理。
 * 为什么独立枚举：周期切换时旧周期实绩要冻结保留，周期本身是留痕标签；
 * 与 `core.host.readinggoal` 下既有模型分属不同 FQN，互不引用。
 */
enum class GoalPeriod {
    /** 自然日：按一日计。 */
    DAILY,

    /** 自然周：按七日摊算。 */
    WEEKLY,

    /** 自然月：按三十日摊算。 */
    MONTHLY;

    /**
     * 相对日目标的倍率：周 7 日、月 30 日。
     * 为什么用固定倍率：月目标按整月摊算，不做日历天数（28/29/30/31）折算，口径稳定可回源。
     */
    val dayMultiplier: Int
        get() = when (this) {
            DAILY -> 1
            WEEKLY -> 7
            MONTHLY -> 30
        }
}

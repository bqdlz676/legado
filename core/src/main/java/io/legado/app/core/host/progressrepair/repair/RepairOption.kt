package io.legado.app.core.host.progressrepair.repair

/**
 * 修复档位封闭集合；每档自带触发条件的简短说明，供挑选层与报告层直接引用。
 */
enum class RepairOption(
    val triggerCondition: String,
) {
    /** 保留旧：新记录倒退或越界，表内旧进度有效，不按新件回写。 */
    KEEP_OLD("新记录倒退或越界，保留表内旧进度，不按新件回写"),

    /** 采用新：新记录时刻更新且位置有效，采用新进度刷新位置与时刻。 */
    ADOPT_NEW("新记录时刻更新且位置有效，采用新进度刷新位置与时刻"),

    /** 取中间：新旧位置分歧有限，取两者章序与下标的中间值折中。 */
    MIDDLE("新旧位置分歧有限，取两者章序与下标的中间值折中"),
}

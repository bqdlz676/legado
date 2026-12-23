package io.legado.app.core.host.settinggroup

/**
 * 一个设置分组：标题 + 组内设置项标识列表。
 *
 * @param groupId 分组稳定标识；折叠状态与回跳按此键
 * @param groupTitle 分组标题；上屏直接展示
 * @param entryIds 组内设置项标识，顺序即组内顺序
 */
data class GroupEntry(
    val groupId: String,
    val groupTitle: String,
    val entryIds: List<String>,
)

/**
 * 分组折叠后的上屏条目：命中数 + 展开态 + 可见态。
 *
 * @param groupId 分组标识
 * @param groupTitle 分组标题
 * @param hitCount 组内命中设置项数
 * @param expanded 是否展开；命中分组自动展开，手动折叠可覆盖
 * @param visible 展开分组视为可见（子项上屏）；折叠分组只留标题行
 */
data class GroupHit(
    val groupId: String,
    val groupTitle: String,
    val hitCount: Int,
    val expanded: Boolean,
    val visible: Boolean,
)

/**
 * 分组只读快照：分组上屏清单、手动展开标识、总命中数、折叠分组数。
 *
 * @param groups 上屏分组，保持载入顺序
 * @param expandedIds 当前处于展开态的分组标识序列
 * @param totalHits 全部分组命中数之和
 * @param collapsedCount 当前折叠分组数
 */
data class GroupState(
    val groups: List<GroupHit>,
    val expandedIds: List<String>,
    val totalHits: Int,
    val collapsedCount: Int,
)

/**
 * 分组折叠状态机输入事件封闭集合。
 *
 * 视觉层只把分组载入、命中回执与折叠手势翻译成这些事件；自动展开、手动覆盖口径
 * 全部收口在 [SettinggroupHost]，渲染层不得自行决定分组展开态。
 */
sealed interface GroupEvent {

    /** 载入分组清单；替换既有分组，清空手动覆盖。 */
    data class Load(
        val groups: List<GroupEntry>,
    ) : GroupEvent

    /** 命中条目回执：按组内标识交集统计各组命中数。 */
    data class Filter(
        val hitEntryIds: List<String>,
    ) : GroupEvent

    /** 手动翻转分组展开态；未知分组标识被拦截。 */
    data class Toggle(
        val groupId: String,
    ) : GroupEvent

    /** 数据缺失回执：携带可读原因码，等待下一次载入恢复。 */
    data class Failure(
        val reasonCode: String,
    ) : GroupEvent

    /** 清空分组与命中。 */
    data object Clear : GroupEvent

    /** 复位：回到无分组初始态；累计统计不清零。 */
    data object Reset : GroupEvent
}

/** 宿主显式状态枚举，供视觉层按态分流；与宿主四态一一对应。 */
enum class GroupStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

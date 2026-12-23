package io.legado.app.core.host.menugroup

/**
 * 长按与选中菜单 · 菜单分组模型（纯 JVM 纯数据）。
 *
 * 按功能域分组：复制 / 笔记 / 翻译 / 更多；每组给出可见项数与折叠标记。
 * 本包不持有任何 UI / 平台类型，不引用其他 host 包。
 */

/** 功能域；[order] 为固定展示序。 */
enum class GroupDomain(val order: Int) {
    Copy(0),
    Note(1),
    Translate(2),
    More(3),
}

/**
 * 待分组条目。
 *
 * @property id 条目唯一标识。
 * @property domain 所属功能域。
 * @property enabled 是否可见；禁用项不计入任何分组。
 */
data class GroupItem(
    val id: String,
    val domain: GroupDomain,
    val enabled: Boolean,
)

/**
 * 分组条目。
 *
 * @property visibleIds 本组可见项 id，保持输入序。
 * @property collapsed 本组是否处于折叠态。
 */
data class GroupEntry(
    val domain: GroupDomain,
    val visibleIds: List<String>,
    val collapsed: Boolean,
) {
    /** 本组可见项数。 */
    val visibleCount: Int get() = visibleIds.size
}

/**
 * 分组快照（不可变，外部只读）。
 *
 * @property groups 非空分组，按 [GroupDomain.order] 排序。
 * @property allItems 归一化后的全量条目。
 */
data class GroupState(
    val groups: List<GroupEntry>,
    val allItems: List<GroupItem>,
)

/** 事件封闭集合：装配侧发动作，迁移规则收口在 [MenugroupHost]。 */
sealed interface GroupEvent {

    /** 条目就绪：按功能域重新分组，capacity 为单组展开项数上限。 */
    data class ItemsReady(val items: List<GroupItem>, val capacity: Int) : GroupEvent

    /** 折叠 / 展开某分组；目标分组不存在记拒绝。 */
    data class ToggleCollapse(val domain: GroupDomain) : GroupEvent

    /** 条目上下文缺失 / 无法解释，落 Failed。 */
    data class ItemsMissing(val reason: String) : GroupEvent

    /** 复位：清空分组，回 Empty。 */
    data object Reset : GroupEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 事件被拒；[DEGRADED] 条目被降级处置。 */
enum class GroupMark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规；[Degraded] 有非法条目被丢弃；[Empty] 无可见项；[Failed] 上下文缺失。 */
enum class GroupStage { Ready, Degraded, Empty, Failed }

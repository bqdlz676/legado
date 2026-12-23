package io.legado.app.core.host.shelfgroup

/**
 * 书架分组键位：分类 / 作者 / 阅读状态 / 自定义分组。
 *
 * 为什么四键并列：视觉层切换分组方式时只发 [GroupEvent.SwitchKind]，
 * 键位枚举收口在功能侧，渲染层不得自行拼装分组规则。
 */
enum class GroupKind {

    CATEGORY,
    AUTHOR,
    READ_STATE,
    CUSTOM,
}

/**
 * 书架单书记录（分组状态机输入）。
 *
 * @param id 书唯一标识，稳定不变
 * @param name 书名，仅展示用，分组不依赖
 * @param category 分类；null 落「未分类」兜底组，不丢书
 * @param author 作者；null 落「佚名」兜底组，不丢书
 * @param groupId 自定义分组归属；null 落自定义兜底组
 */
data class ShelfBook(
    val id: String,
    val name: String,
    val category: String?,
    val author: String?,
    val groupId: String?,
)

/**
 * 分组条目（快照内展示单元）。
 *
 * @param id 组标识；派生组用分组键原文，兜底组用内置常量 id
 * @param title 组标题，渲染层直接展示
 * @param kind 生成本组的分组键位
 */
data class ShelfGroup(
    val id: String,
    val title: String,
    val kind: GroupKind,
)

/**
 * 分组只读快照：组列表、组内书 id 列表、显式折叠的组 id 集合。
 *
 * 口径：空组不出现在 [groups] 与 [booksByGroup]；[collapsed] 只存被显式
 * 折叠的组，折叠本身不是隐藏空组。
 */
data class GroupSnapshot(
    val groups: List<ShelfGroup>,
    val booksByGroup: Map<String, List<String>>,
    val collapsed: Set<String>,
)

/**
 * 分组状态机输入事件封闭集合。
 *
 * 视觉层只把用户操作翻译成这些事件；状态迁移规则全部收口在 [ShelfGroupHost]。
 */
sealed interface GroupEvent {

    /** 数据就绪：书架书列表 + 自定义分组定义；替换内部全量数据。 */
    data class DataReady(
        val books: List<ShelfBook>,
        val groups: List<ShelfGroup>,
    ) : GroupEvent

    /** 数据缺失：进入 Failed 态，携带可读原因。 */
    data class DataMissing(
        val reason: String,
    ) : GroupEvent

    /** 切换分组键位，按新键位重算分组。 */
    data class SwitchKind(
        val kind: GroupKind,
    ) : GroupEvent

    /** 折叠指定组；组不存在则不动作。 */
    data class Collapse(
        val id: String,
    ) : GroupEvent

    /** 展开指定组；未折叠时幂等不动作。 */
    data class Expand(
        val id: String,
    ) : GroupEvent

    /** 把书移入目标组；目标组不存在则不动作。 */
    data class MoveBook(
        val bookId: String,
        val targetGroupId: String,
    ) : GroupEvent

    /** 复位：回到「分类分组、无折叠」，已加载书籍保留。 */
    data object Reset : GroupEvent
}

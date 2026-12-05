package io.legado.app.core.host.settingsrows

/**
 * 设置行卡状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 枚举、快照与事件封闭集合，不引用其他 host 包（siblingFree）。
 *
 * 设计边界：本文件只描述「行是什么、事件是什么」，分组可见性、点击分派、折叠与
 * 状态收口全部在 [SettingsRowsHost]；渲染层只消费快照，不得自行拼装分组规则。
 */

/** 行类型六种分派：开关 / 三态 / 滑杆 / 选项 / 动作 / 分组标题。 */
enum class RowKind {

    SWITCH,
    TRI_STATE,
    SLIDER,
    CHOICE,
    ACTION,
    HEADER,
}

/**
 * 一条设置行（状态机输入记录）。
 *
 * @property id 行唯一标识；重复 id 只保留首条。
 * @property groupId 归属分组；空分组（只有 HEADER 或零行）自动隐藏。
 * @property title 主标题，参与搜索匹配。
 * @property subtitle 副标题，可空，同样参与搜索匹配。
 * @property kind 行类型，决定点击分派口径。
 * @property enabled 是否可点；false 时任何点击一律驳回且值不变。
 */
data class SettingRow(
    val id: String,
    val groupId: String,
    val title: String,
    val subtitle: String?,
    val kind: RowKind,
    val enabled: Boolean,
)

/**
 * 行卡只读快照（不可变，外部只读）。
 *
 * 口径：[groups] 为当前可见分组 id（按数据序）；[rows] 为当前可见行（折叠组的行
 * 不在其中，但行内值在 Host 内部完整保留）；[collapsed] 只存被显式折叠的组 id；
 * [query] 为当前搜索词，空串表示未过滤。
 */
data class RowsState(
    val groups: List<String>,
    val rows: List<SettingRow>,
    val collapsed: Set<String>,
    val query: String,
)

/** 事件封闭集合：上层把用户操作翻译成这些事件，迁移规则收口在 [SettingsRowsHost]。 */
sealed interface RowsEvent {

    /** 数据就绪：分组定义 + 全量行；替换内部全量数据。 */
    data class DataReady(
        val groups: List<String>,
        val rows: List<SettingRow>,
    ) : RowsEvent

    /** 数据缺失：进入 Failed 态，携带可读原因。 */
    data class DataMissing(
        val reason: String,
    ) : RowsEvent

    /** 按 title / subtitle 子串过滤，大小写不敏感；空串等同清空。 */
    data class Search(
        val q: String,
    ) : RowsEvent

    /** 清空搜索词，恢复全量可见。 */
    data object ClearSearch : RowsEvent

    /** 折叠指定组；组内行不可见，但各行值保留。 */
    data class Collapse(
        val groupId: String,
    ) : RowsEvent

    /** 展开指定组；未折叠时幂等不动作。 */
    data class Expand(
        val groupId: String,
    ) : RowsEvent

    /** 点击指定行；按行类型分派，HEADER 与禁用行驳回。 */
    data class Click(
        val rowId: String,
    ) : RowsEvent

    /** 复位：清空数据、搜索词、折叠与行值，回到 Empty。 */
    data object Reset : RowsEvent
}

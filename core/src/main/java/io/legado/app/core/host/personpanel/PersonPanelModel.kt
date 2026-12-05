package io.legado.app.core.host.personpanel

/**
 * 人物面板状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用 quoteshelf / annotlist 等其他 host 包（siblingFree）。
 */

/**
 * 人物条目。
 *
 * @property id 人物唯一标识。
 * @property name 正式名；同名分组只认这个字段。
 * @property aliases 别名表；别名不参与同名分组，重复别名只记一次。
 * @property firstChapter 首次出场章节下标；null 表示缺失，不参与排序计算。
 * @property lastChapter 末次出场章节下标；null 表示缺失；小于首章时钳成相等。
 * @property relations 直接相关人物的 id 列表。
 */
data class PersonRef(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val firstChapter: Int?,
    val lastChapter: Int?,
    val relations: List<String>,
)

/**
 * 人物快照（不可变，外部只读）。
 *
 * @property persons 当前关系过滤后可见的人物；原始全量保存在 Host 内部。
 * @property sameNameGroups 同名组：name → 组内 id 列表；组内按首章升序、null 排末，再按 id。
 * @property selectedId 当前选中人物 id；唯一，选不存在的 id 不动作。
 * @property relationFilter 关系过滤锚点人物 id；null 表示不过滤。
 */
data class PanelState(
    val persons: List<PersonRef>,
    val sameNameGroups: Map<String, List<String>>,
    val selectedId: String?,
    val relationFilter: String?,
)

/** 事件封闭集合：人物侧发动作，迁移规则收口在 [PersonPanelHost]。 */
sealed interface PanelEvent {

    /** 人物全量就绪（全量替换，先做别名去重、缺章登记与错序钳制）。 */
    data class DataReady(val list: List<PersonRef>) : PanelEvent

    /** 人物数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : PanelEvent

    /** 选中人物；目标 id 不存在不动作。 */
    data class Select(val id: String) : PanelEvent

    /** 按直接关系过滤：只显示与锚点人物有直接关系的人。 */
    data class FilterRelation(val personId: String) : PanelEvent

    /** 清除关系过滤，恢复原始全量列表。 */
    data object ClearFilter : PanelEvent

    /** 复位：清空人物、选中态与过滤条件。 */
    data object Reset : PanelEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规通过；[INVALID] 引用了不存在的人物 id；[DEGRADED] 有缺章或错序被钳制。
 */
enum class PanelMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有缺章或钳制；[Empty] 零人物或关系过滤零结果；
 * [Failed] 数据缺失，携带可读原因。
 */
enum class PanelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

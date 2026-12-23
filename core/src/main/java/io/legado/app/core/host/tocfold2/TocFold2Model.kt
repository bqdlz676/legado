package io.legado.app.core.host.tocfold2

/**
 * 目录层级折叠（第二批 · tocfold2）。纯 JVM 纯数据：只含整数、List、Set 与字符串，
 * 不持有任何 UI / 平台类型；本包独立声明标记与状态枚举，不引用其他 host 包。
 *
 * 口径：折叠集合只记录节点自身显式折叠态；父级折叠对子树的遮蔽是派生结果，
 * 折叠父节点不改写子节点标记，展开后子节点恢复各自原折叠态。
 */

/**
 * 目录行。
 *
 * @property id 行唯一标识。
 * @property title 展示标题。
 * @property level 层级，1 起；与父级不衔接时由 Host 归一化。
 * @property parentId 父行 id；空串表示根级（不用 null 兜底）。
 */
data class TocFold2Row(
    val id: String,
    val title: String,
    val level: Int,
    val parentId: String,
)

/**
 * 派生可见行。
 *
 * @property rowId 对应行 id。
 * @property title 展示标题。
 * @property level 归一化层级，1 起。
 * @property indent 0 起缩进级，等于 level - 1。
 */
data class Fold2VisibleRow(
    val rowId: String,
    val title: String,
    val level: Int,
    val indent: Int,
)

/** 折叠快照（不可变，外部只读）。 */
data class Fold2State(
    val rows: List<TocFold2Row>,
    val collapsed: Set<String>,
    val visibleRows: List<Fold2VisibleRow>,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocFold2Host]。 */
sealed interface Fold2Event {
    /** 目录数据就绪（全量替换）；nowMs 为入参时间戳，宿主不读系统时钟。 */
    data class DataReady(val rows: List<TocFold2Row>, val nowMs: Long) : Fold2Event

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, val nowMs: Long) : Fold2Event

    /** 切换某行折叠 / 展开；目标不存在不动作。 */
    data class Toggle(val id: String, val nowMs: Long) : Fold2Event

    /** 展开全部：清空折叠集合。 */
    data object ExpandAll : Fold2Event

    /** 折叠全部：仅折叠确有子节点的行。 */
    data object CollapseAll : Fold2Event

    /** 复位：清空行与折叠态，回 Empty。 */
    data object Reset : Fold2Event
}

/** 本包内收口标记。PLAIN 常规；INVALID 目标不存在；DEGRADED 数据被降级处置。 */
enum class Fold2Mark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：Ready 常规；Degraded 非法层级或成环；Empty 零行；Failed 数据缺失。 */
enum class Fold2Stage { Ready, Degraded, Empty, Failed }

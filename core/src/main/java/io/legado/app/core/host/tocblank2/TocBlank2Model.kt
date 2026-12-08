package io.legado.app.core.host.tocblank2

/**
 * 目录空态判定（第二批 · tocblank2）。纯 JVM 纯数据：只含整数、List、Set 与字符串，
 * 不持有任何 UI / 平台类型；本包独立声明标记与状态枚举，不引用其他 host 包。
 *
 * 口径：三种空态——目录为空、全折叠（非根行全被祖先折叠遮蔽）、层级非法（越界级数、
 * 父级引用断裂或成环）；每种空态收口为稳定文案键与建议键，由视觉侧做多语映射。
 */

/** 目录行：parentId 为空串表示根级（不用 null 兜底）。 */
data class Blank2Row(
    val id: String,
    val title: String,
    val level: Int,
    val parentId: String,
)

/**
 * 空态文案。
 *
 * @property copyKey 文案键；Ready 常规态为空串。
 * @property suggestion 建议键；Ready 常规态为空串。
 */
data class Blank2Presentation(
    val copyKey: String,
    val suggestion: String,
)

/** 空态快照（不可变，外部只读）。 */
data class Blank2State(
    val rows: List<Blank2Row>,
    val collapsed: Set<String>,
    val presentation: Blank2Presentation,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocBlank2Host]。 */
sealed interface Blank2Event {
    /** 目录数据就绪（全量替换）；collapsed 为当前折叠集合；nowMs 入参时间戳。 */
    data class DataReady(
        val rows: List<Blank2Row>,
        val collapsed: Set<String>,
        val nowMs: Long,
    ) : Blank2Event

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, val nowMs: Long) : Blank2Event

    /** 复位：清空行与折叠态，回 Empty。 */
    data object Reset : Blank2Event
}

/** 本包内收口标记。PLAIN 常规；INVALID 数据不可解释；DEGRADED 层级非法。 */
enum class Blank2Mark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：Ready / Degraded / Empty / Failed。 */
enum class Blank2Stage { Ready, Degraded, Empty, Failed }

package io.legado.app.core.host.tocmark2

/**
 * 当前章节定位标记（第二批 · tocmark2）。纯 JVM 纯数据：只含整数、List、Set 与字符串，
 * 不持有任何 UI / 平台类型；本包独立声明标记与状态枚举，不引用其他 host 包。
 *
 * 口径：给定当前章节索引，沿 parentId 上溯父链；链上任一祖先处于折叠态即需自动展开；
 * 展开父级后，焦点行在可见序列中的 0 起偏移由 Host 派生。
 */

/** 目录行：parentId 为空串表示根级（不用 null 兜底）。 */
data class Mark2Row(
    val id: String,
    val title: String,
    val level: Int,
    val parentId: String,
)

/**
 * 定位快照（不可变，外部只读）。
 *
 * @property focusIndex 当前章节在输入序中的下标；-1 表示尚无有效焦点。
 * @property chain 父链路径，根级到焦点父级（不含焦点自身）。
 * @property needExpand 父链上是否存在折叠祖先，需要自动展开。
 * @property offset 展开父级后焦点在可见序列中的 0 起偏移；无有效焦点为 -1。
 * @property collapsed 各行自身折叠态集合。
 */
data class Mark2State(
    val rows: List<Mark2Row>,
    val focusIndex: Int,
    val chain: List<String>,
    val needExpand: Boolean,
    val offset: Int,
    val collapsed: Set<String>,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocMark2Host]。 */
sealed interface Mark2Event {
    /** 目录数据就绪（全量替换）；nowMs 为入参时间戳，宿主不读系统时钟。 */
    data class DataReady(val rows: List<Mark2Row>, val nowMs: Long) : Mark2Event

    /** 把焦点移到指定下标；越界不动作。 */
    data class FocusAt(val index: Int, val nowMs: Long) : Mark2Event

    /** 切换某行折叠 / 展开；目标不存在不动作。 */
    data class ToggleExpand(val id: String, val nowMs: Long) : Mark2Event

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, val nowMs: Long) : Mark2Event

    /** 复位：清空行、焦点与折叠态，回 Empty。 */
    data object Reset : Mark2Event
}

/** 本包内收口标记。PLAIN 常规；INVALID 目标不存在或下标越界；DEGRADED 父链断裂。 */
enum class Mark2Mark { PLAIN, INVALID, DEGRADED }

/** 宿主四态：Ready / Degraded / Empty / Failed。 */
enum class Mark2Stage { Ready, Degraded, Empty, Failed }

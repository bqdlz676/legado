package io.legado.app.ui.main

/**
 * WB14 · 书架筛选与排序状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本文件只持有「筛选条件集 + 排序选择」的不可变快照与集中常量；事件入口与
 * 归约规则见 [io.legado.app.ui.main.ShelfFilterReducer]。core 侧 `core/shelf/ShelfState.kt`
 * 持有书目列表 / 生命周期 / 分组，`core/sort/ShelfSortPlanner.kt` 负责条目比较；本件不做
 * 书目过滤与比较，只登记用户勾选的条件与排序选择，接入层把快照交给 core 策略件落地。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，可在普通 JVM 单测内
 * 直接构造与断言。
 */

/**
 * 筛选条件维度：在册四类。同维度可多选（如勾选多个分组 / 多个阅读状态），重复同值幂等；
 * 全部条件的总条数受 [ShelfFilterState.MAX_ACTIVE_CONDITIONS] 约束，单项清除按维度摘出。
 */
enum class FilterDimension {

    /** 分组键条件：按书架分组 / 分类归属筛选。 */
    GROUP,

    /** 阅读状态条件：未读 / 在读 / 已读。 */
    READING_STATE,

    /** 关键字条件：书名 / 作者等文本关键字。 */
    KEYWORD,

    /** 时间范围条件：最近阅读或入库时间的起止区间。 */
    TIME_RANGE,
}

/**
 * 阅读状态口径：未读 / 在读 / 已读。
 *
 * 与卡片进度展示（`bookshelf.ShelfBookUi` 的未读 / 百分比文案）分层：本枚举只记筛选勾选，
 * 进度到状态的换算归接入层，本状态机不读进度数值。
 */
enum class ShelfReadingState {

    /** 未读：尚未起读。 */
    UNREAD,

    /** 在读：已起读但未读完。 */
    READING,

    /** 已读：读完收口。 */
    FINISHED,
}

/**
 * 时间范围边界：起点 / 终点毫秒时间戳；[sinceMs] 为 null 表示不设左界，[untilMs] 为 null
 * 表示不设右界。两侧皆空等于无条件，归约器按无条件收口，不落非法空区间。
 *
 * @property sinceMs 起点（含）时间戳毫秒；null 表示不设左界
 * @property untilMs 终点（含）时间戳毫秒；null 表示不设右界
 */
data class ShelfTimeRange(
    val sinceMs: Long?,
    val untilMs: Long?,
)

/**
 * 筛选条件（sealed，四类维度各一态）。
 *
 * 边界非法（时间倒置 / 分组键空白）不归约进条件集，由归约器落 [ShelfFilterState.Invalid]
 * 并携带原因码；空区间 / 空白关键字按无条件剔除；条件模型本身不抛异常、不返回 null。
 */
sealed class ShelfFilterCondition {

    /** 本条件所属维度；归约器按维度去重与单项清除。 */
    abstract val dimension: FilterDimension

    /** 分组键条件：按在册分组名归属筛选；[groupKey] 空白视为非法条件。 */
    data class GroupCondition(val groupKey: String) : ShelfFilterCondition() {
        override val dimension: FilterDimension get() = FilterDimension.GROUP
    }

    /** 阅读状态条件：勾选单一阅读状态；枚举类型编译期即排除空值。 */
    data class ReadingStateCondition(val state: ShelfReadingState) : ShelfFilterCondition() {
        override val dimension: FilterDimension get() = FilterDimension.READING_STATE
    }

    /** 关键字条件：[keyword] 空白按无条件处理（归约器剔除该维度，不记非法态）。 */
    data class KeywordCondition(val keyword: String) : ShelfFilterCondition() {
        override val dimension: FilterDimension get() = FilterDimension.KEYWORD
    }

    /** 时间范围条件：[range] 两侧皆空按无条件处理；起点晚于终点为非法区间。 */
    data class TimeRangeCondition(val range: ShelfTimeRange) : ShelfFilterCondition() {
        override val dimension: FilterDimension get() = FilterDimension.TIME_RANGE
    }
}

/**
 * 书架排序键（ui/main 层纯 JVM 镜像）。
 *
 * 键名与 core 侧 `core/sort/ShelfSortPlanner.kt` 的 `ShelfSortKey` 逐一对齐；本枚举是筛选
 * 排序状态机自用镜像，不反向 import core 类型，接入层做一次映射即可。条目比较规则归 core
 * 规划器，本件只登记用户选择。
 */
enum class ShelfFilterSortKey {

    /** 最近阅读时间：时间戳大者优先（默认降序）。 */
    LAST_READ,

    /** 加入时间：入库时间戳大者优先（默认降序）。 */
    ADDED_TIME,

    /** 书名：文本字典序小者优先（默认升序）。 */
    TITLE,

    /** 作者：文本字典序小者优先（默认升序）。 */
    AUTHOR,

    /** 阅读进度：进度高者优先（默认降序）。 */
    PROGRESS,

    /** 自定义手序：用户手工拖拽落位序号。 */
    MANUAL_ORDER,
    ;

    companion object {

        /** 解析枚举名；大小写敏感，未知名返回 null，由归约器走显式拒绝分支。 */
        fun fromName(name: String?): ShelfFilterSortKey? =
            values().firstOrNull { it.name == name }
    }
}

/**
 * 排序方向：升序 / 降序，单值互斥。
 *
 * 方向与排序键解耦：切换方向只换本枚举值，不改动条件集；禁散落字符串方向标记。
 */
enum class SortOrder {

    /** 升序：比较值小者在前。 */
    ASC,

    /** 降序：比较值大者在前。 */
    DESC,
}

/**
 * 条件非法原因码：每条非法分支显式登记，供宿主落日志与回退展示，禁 null 兜底。
 */
enum class FilterInvalidReason {

    /** 时间区间倒置：起点晚于终点。 */
    INVALID_TIME_RANGE,

    /** 分组键为空白，无法归属任何在册分组。 */
    BLANK_GROUP_KEY,
}

/**
 * 书架筛选与排序快照（sealed 五态）。
 *
 * 任何一态都携带当前条件集与排序选择：切条件 / 切排序不丢用户已选；边界态（无结果 /
 * 非法 / 失败）同样保留条件，便于改条件后直接回到已筛选态，不静默复位成默认值。
 */
sealed class ShelfFilterState {

    /** 当前生效条件集；未筛选态为空集，边界态保留拒绝前已生效条件。 */
    abstract val conditions: Set<ShelfFilterCondition>

    /** 当前排序键；条件变化与边界回退均不重置本选择。 */
    abstract val sortKey: ShelfFilterSortKey

    /** 当前排序方向；与排序键解耦，单值互斥。 */
    abstract val sortOrder: SortOrder

    /**
     * 未筛选：无在册条件。
     *
     * @param sortKey 当前排序键（保留用户已选，冷启取默认）
     * @param sortOrder 当前排序方向
     */
    data class Unfiltered(
        override val sortKey: ShelfFilterSortKey = ShelfFilterState.DEFAULT_SORT_KEY,
        override val sortOrder: SortOrder = ShelfFilterState.DEFAULT_SORT_ORDER,
    ) : ShelfFilterState() {
        override val conditions: Set<ShelfFilterCondition> = emptySet()
    }

    /**
     * 已筛选：条件集非空，等待 / 承接宿主检索结果。
     *
     * @param conditions 生效条件集（非空）
     * @param sortKey 当前排序键
     * @param sortOrder 当前排序方向
     */
    data class Filtered(
        override val conditions: Set<ShelfFilterCondition>,
        override val sortKey: ShelfFilterSortKey,
        override val sortOrder: SortOrder,
    ) : ShelfFilterState()

    /**
     * 无结果：当前条件集下宿主检索回空。
     *
     * 条件保留；用户改条件后归约回 [Filtered] / [Unfiltered]，不把无结果误记成条件非法。
     */
    data class NoResult(
        override val conditions: Set<ShelfFilterCondition>,
        override val sortKey: ShelfFilterSortKey,
        override val sortOrder: SortOrder,
    ) : ShelfFilterState()

    /**
     * 条件非法：提交的条件未通过校验，未写入条件集。
     *
     * @param reason 非法原因码
     * @param rejected 被拒绝的条件；可追溯是哪一条触发了非法分支
     * @param conditions 拒绝前已生效条件（原样保留）
     * @param sortKey 当前排序键
     * @param sortOrder 当前排序方向
     */
    data class Invalid(
        val reason: FilterInvalidReason,
        val rejected: ShelfFilterCondition?,
        override val conditions: Set<ShelfFilterCondition>,
        override val sortKey: ShelfFilterSortKey,
        override val sortOrder: SortOrder,
    ) : ShelfFilterState()

    /**
     * 失败：宿主检索 / 读取失败，可重试。
     *
     * @param reason 失败文案（非空），供宿主展示与落日志
     * @param conditions 失败前已生效条件（原样保留，重试不丢筛选）
     * @param sortKey 当前排序键
     * @param sortOrder 当前排序方向
     */
    data class Failed(
        val reason: String,
        override val conditions: Set<ShelfFilterCondition>,
        override val sortKey: ShelfFilterSortKey,
        override val sortOrder: SortOrder,
    ) : ShelfFilterState()

    companion object {

        /**
         * 在册条件数上限。
         *
         * 兜底取值：规格切片-10《书架页》（docs/落文-规格切片/切片-10-书架页.md 全文 23 行）
         * 未给筛选条数上限，切片目录 grep「筛选 / 条件数 / 过滤条件」亦无命中；取值 = 在册
         * 维度数 [FilterDimension] 四档（分组 / 阅读状态 / 关键字 / 时间范围），条件总条数
         * 封顶四档，超出归约器显式拒绝。
         */
        const val MAX_ACTIVE_CONDITIONS: Int = 4

        /** 默认排序键：最近阅读，口径对齐 core 规划器首键。 */
        val DEFAULT_SORT_KEY: ShelfFilterSortKey = ShelfFilterSortKey.LAST_READ

        /** 默认排序方向：最近阅读 / 加入时间类时间键默认降序（新者在前）。 */
        val DEFAULT_SORT_ORDER: SortOrder = SortOrder.DESC

        /** 初始态：未筛选、默认排序键与方向、空条件集。 */
        val Initial: ShelfFilterState = Unfiltered()
    }

    /** 按维度取已生效条件；无该维度条件返回 null。 */
    fun conditionOf(dimension: FilterDimension): ShelfFilterCondition? =
        conditions.firstOrNull { it.dimension == dimension }

    /** 当前生效条件条数；未筛选态为 0。 */
    val conditionCount: Int get() = conditions.size
}

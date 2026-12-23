package io.legado.app.core.host.searchresult

/**
 * 搜索结果分组与分页状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明自己的数据、事件、标记与三态枚举，不引用另外两个搜索包。
 */

/**
 * 单条命中。
 *
 * @property bookId 所属书籍标识。
 * @property chapterIndex 章节序号；负值视为非法命中丢弃。
 * @property offset 章节内偏移；负值视为非法命中丢弃。
 * @property snippet 命中摘要片段。
 */
data class Hit(
    val bookId: String,
    val chapterIndex: Int,
    val offset: Int,
    val snippet: String,
)

/**
 * 按书籍聚合的命中分组。
 *
 * @property bookId 所属书籍标识。
 * @property title 书籍标题；标题缺失时回退为 bookId。
 * @property hits 组内命中，按 (chapterIndex, offset) 升序。
 */
data class BookGroup(
    val bookId: String,
    val title: String,
    val hits: List<Hit>,
)

/**
 * 结果分页快照（不可变，外部只读）。
 *
 * @property groups 确定序分组：命中数降序，同数按 bookId 字典序。
 * @property expanded 显式展开的 bookId 集合；分组重算后保留已有项。
 * @property page 当前页码（从 0 起）。
 * @property pageSize 每页条数。
 * @property hasMore 是否还有下一页。
 */
data class ResultState(
    val groups: List<BookGroup>,
    val expanded: Set<String>,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean,
)

/** 结果链封闭事件集合：视觉侧发动作，收口规则落在 [SearchResultHost]。 */
sealed interface ResultEvent {

    /** 数据源给出命中清单与标题映射。 */
    data class DataReady(val hits: List<Hit>, val titles: Map<String, String>) : ResultEvent

    /** 数据源报缺 / 报错，携带原因码。 */
    data class DataMissing(val reason: String) : ResultEvent

    /** 展开指定书籍分组。 */
    data class Expand(val bookId: String) : ResultEvent

    /** 收起指定书籍分组。 */
    data class Collapse(val bookId: String) : ResultEvent

    /** 请求下一页；仅在 hasMore 时推进。 */
    data object NextPage : ResultEvent

    /** 清空结果，回到初始空态。 */
    data object Reset : ResultEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规；[REJECTED] 翻页到底被拒；[INVALID] 命中非法被丢弃；
 * [DEDUPED] 重复命中被去重；[FILLED] 结果被成功填充。
 */
enum class ResultMark {
    PLAIN,
    REJECTED,
    INVALID,
    DEDUPED,
    FILLED,
}

/** 宿主四态：[Ready] 就绪；[Degraded] 存在被丢弃的非法命中；[Empty] 零命中；[Failed] 数据源报错。 */
enum class ResultStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

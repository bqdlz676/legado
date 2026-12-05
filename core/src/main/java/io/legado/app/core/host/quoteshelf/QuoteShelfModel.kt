package io.legado.app.core.host.quoteshelf

/**
 * 书摘架状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用 annotlist / personpanel 等其他 host 包（siblingFree）。
 */

/**
 * 一条书摘。
 *
 * @property id 书摘唯一标识；同三键重复时以先到者为准。
 * @property bookId 所属书籍标识。
 * @property chapterIndex 所在章节全量下标。
 * @property offset 章内偏移。
 * @property text 摘录正文；空白串视为非法，拒收。
 * @property tag 归类标签；null 表示无标签，不参与标签过滤键。
 */
data class Quote(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val offset: Int,
    val text: String,
    val tag: String?,
)

/**
 * 书摘快照（不可变，外部只读）。
 *
 * @property quotes 当前筛选后可见的书摘；原始全量列表保存在 Host 内部，清筛选即恢复。
 * @property filterBook 书籍过滤键；null 表示不过滤。
 * @property filterTag 标签过滤键；null 表示不过滤，命中时大小写不敏感。
 */
data class QuoteState(
    val quotes: List<Quote>,
    val filterBook: String?,
    val filterTag: String?,
)

/** 事件封闭集合：采集 / 筛选侧发动作，迁移规则收口在 [QuoteShelfHost]。 */
sealed interface QuoteEvent {

    /** 书摘全量就绪（全量替换，先做三键去重与空白拒收）。 */
    data class DataReady(val list: List<Quote>) : QuoteEvent

    /** 书摘数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : QuoteEvent

    /** 追加一条书摘；三键重复或空白文本按 Host 口径处置。 */
    data class Add(val quote: Quote) : QuoteEvent

    /** 删除书摘；目标 id 不存在不动作。 */
    data class Remove(val id: String) : QuoteEvent

    /** 按书籍过滤；传 null 表示清除书籍过滤。 */
    data class FilterBook(val bookId: String?) : QuoteEvent

    /** 按标签过滤；传 null 表示清除标签过滤，命中大小写不敏感。 */
    data class FilterTag(val tag: String?) : QuoteEvent

    /** 同时清除书籍与标签过滤，恢复原始全量列表。 */
    data object ClearFilter : QuoteEvent

    /** 复位：清空书摘与过滤条件。 */
    data object Reset : QuoteEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规通过；[REJECTED] 空白文本被拒收；[INVALID] 目标不存在；
 * [DEGRADED] 有重复已合并或空文本已拒。
 */
enum class QuoteMark {
    PLAIN,
    REJECTED,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有重复已合并或空文本已拒；[Empty] 零书摘
 * 或筛选后零结果；[Failed] 数据缺失，携带可读原因。
 */
enum class QuoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

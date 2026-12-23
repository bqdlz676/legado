package io.legado.app.core.host.annotationsearch

/** 检索字段：批注正文 / 批注笔记 / 所属书名。 */
enum class SearchField {

    TEXT,
    NOTE,
    BOOK,
}

/**
 * 批注检索单行记录。
 *
 * @param id 批注唯一标识，稳定不变
 * @param bookTitle 所属书名，BOOK 字段检索命中此列
 * @param text 批注正文，TEXT 字段检索命中此列
 * @param note 批注笔记，NOTE 字段检索命中此列
 */
data class AnnoRow(
    val id: String,
    val bookTitle: String,
    val text: String,
    val note: String,
)

/**
 * 批注检索只读快照：当前字段、归一化关键词、命中行列表、命中条数。
 *
 * @param field 当前检索字段
 * @param keyword 归一化后的关键词（首尾去空白、连续空格折叠、大小写归一）
 * @param rows 命中行列表；无命中时为空列表
 * @param hits 命中条数，恒等于 [rows] 条数
 */
data class AnnoSearchState(
    val field: SearchField,
    val keyword: String,
    val rows: List<AnnoRow>,
    val hits: Int,
)

/**
 * 批注检索状态机输入事件封闭集合。
 *
 * 视觉层只把检索操作翻译成这些事件；匹配与排序规则全部收口在
 * [AnnotationSearchHost]，外部不得就地改快照。
 */
sealed interface AnnotationSearchEvent {

    /** 源批注数据就绪；替换内部全量数据。 */
    data class DataReady(
        val rows: List<AnnoRow>,
    ) : AnnotationSearchEvent

    /** 按关键词与字段检索；关键词归一化后为空则不过滤。 */
    data class Search(
        val keyword: String,
        val field: SearchField,
    ) : AnnotationSearchEvent

    /** 清空检索条件；回显全部源数据。 */
    data object Clear : AnnotationSearchEvent

    /** 复位：回到无源数据的初始态；累计统计不清零。 */
    data object Reset : AnnotationSearchEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；NORMALIZED 关键词被归一化。 */
enum class AnnotationSearchMark {

    OK,
    INVALID,
    REJECTED,
    NORMALIZED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class AnnotationSearchStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

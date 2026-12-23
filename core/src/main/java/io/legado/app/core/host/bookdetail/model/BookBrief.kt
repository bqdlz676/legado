package io.legado.app.core.host.bookdetail.model

/**
 * 书籍详情·概要快照（不可变，外部只读）。
 *
 * 为什么这样做：详情页头部只展示最核心的书目身份信息，收口成纯 JVM 纯数据，
 * 不持有任何 UI / 平台类型，也不引用同包其它三件以外的宿主包。
 * 适用条件：core 调度层；字数、章数缺失记 null，由展示层统一兜底占位。
 *
 * @property title 书名；null 或纯空白视为缺失。
 * @property author 作者；null 或纯空白视为缺失。
 * @property coverKey 封面键（取封面的本地 / 远端键名，不是文件路径）；null 视为无封面。
 * @property wordCount 总字数；null 视为缺失，<=0 也按缺失口径处理。
 * @property chapterCount 总章数；null 视为缺失，<=0 也按缺失口径处理。
 */
data class BookBrief(
    val title: String?,
    val author: String?,
    val coverKey: String?,
    val wordCount: Long?,
    val chapterCount: Int?,
)

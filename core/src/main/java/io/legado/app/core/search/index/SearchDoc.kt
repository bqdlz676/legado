package io.legado.app.core.search.index

/**
 * 一条可被全库检索的文档（纯数据载体，零平台依赖）。
 *
 * 〔字段口径〕
 * - [id]：文档全局唯一标识；倒排索引按它挂 postings，召回去重也以它为准。
 * - [bookId]：归属书籍标识；打分与结果分组时按书聚合，本件不解析它的内部结构。
 * - [chapterIndex]：章节序号，0 起始；同书内定位命中章节用，不参与分词。
 * - [text]：章节正文；分词、短语命中、片段截取与高亮全部取自这份原文。
 *
 * 〔边界〕本件只持有不可变数据，不做归一化、不做分词、不读 IO；空文本是合法状态，
 * 由索引层与结果层各自封闭处理，禁在此处抛异常或塞占位字符串。
 */
data class SearchDoc(
    val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val text: String,
)

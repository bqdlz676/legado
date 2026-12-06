package io.legado.app.core.readingtime.session

/**
 * 一次页面曝光事件的纯数据载体（会话切分输入）。
 *
 * 为什么把曝光页独立成类：会话切分、时长归集、效率估算三层都要复用「哪本书、哪一页、
 * 何时曝光」这组三元组；字段由入参传入，本类不读系统钟、不持有可变状态。
 *
 * @param pageId 页标识；会话内用于回溯命中的页码序列
 * @param bookId 书籍标识；换书即断会话，不允许两本书挤进同一段计时
 * @param seenAtMs 曝光时刻纪元毫秒（UTC epoch）；负值由切分引擎判脏留痕，不在构造层抛异常
 */
data class SessionPage(
    val pageId: String,
    val bookId: String,
    val seenAtMs: Long,
)

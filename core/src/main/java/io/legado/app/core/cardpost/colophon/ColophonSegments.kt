package io.legado.app.core.cardpost.colophon

/**
 * 落款 · 段角色与输入模型（不可变纯数据）。
 * 为什么分角色：书名 / 章节 / 日期三段在落款中顺序固定、缺项各自独立跳过；
 * 用角色枚举而非字符串裸拼，便于接线层按角色取样式（书名加粗、章节小字、日期灰字）。
 */

/** 落款段角色：顺序恒为 书名 → 章节 → 日期。 */
enum class ColophonRole {
    /** 书名段。 */
    BOOK,

    /** 章节段。 */
    CHAPTER,

    /** 日期段（由纪元毫秒戳反解，不由输入文本给定）。 */
    DATE,
}

/**
 * 落款输入（不可变；空白段由门面折叠后判缺项，不在此处 trim）。
 * @param bookTitle 书名；空白则整段跳过，不留空档。
 * @param chapterTitle 章节名；空白则整段跳过，不留空档。
 */
data class ColophonInput(
    val bookTitle: String,
    val chapterTitle: String,
)

/**
 * 落款成品段（不可变；已折叠空白）。
 * @param role 段角色。
 * @param text 段展示文本；日期段已格式化为「yyyy年M月d日」。
 */
data class ColophonSegment(
    val role: ColophonRole,
    val text: String,
)

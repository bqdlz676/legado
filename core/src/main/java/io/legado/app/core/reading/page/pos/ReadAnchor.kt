package io.legado.app.core.reading.page.pos

/**
 * 阅读页定位锚点：书 → 章 → 章内字符 → 页，四元组不可变纯数据。
 *
 * 〔字段口径〕
 * - [bookId] 正文身份键（书 / 版本唯一标识）；跨书比较先比它，避免两书同序位置被当成同位。
 * - [chapterIndex] 章节序号，0 起始。
 * - [charIndex] 章内字符偏移，0 起始半开口径 `[0, 章长]`：等于章长表示站在章末边界。
 * - [pageIndex] 章内页序号，0 起始。
 *
 * [isValid] 四字段齐备才成立：bookId 非空白、三个下标均非负；任一缺失 / 越界即非法。
 * 非法锚点不进比较排序、不入历史栈，统一回落 [Companion.invalid]，不抛异常。
 */
data class ReadAnchor(
    val bookId: String,
    val chapterIndex: Int,
    val charIndex: Int,
    val pageIndex: Int,
) {

    val isValid: Boolean
        get() = bookId.isNotBlank() && chapterIndex >= 0 && charIndex >= 0 && pageIndex >= 0

    companion object {
        /** 非法回落锚：四字段落无效值；任何解码 / 修复失败都回到此件。 */
        fun invalid(): ReadAnchor = ReadAnchor("", -1, -1, -1)
    }
}

package io.legado.app.core.cardpost.colophon

/**
 * 落款拼接门面 · 书名 · 章节 · 日期三段拼装（纯 JVM，零平台依赖）。
 *
 * 规则口径：
 * - 三段拼接：书名 → 章节 → 日期，固定顺序，段间用 [SEGMENT_SEPARATOR] 分隔。
 * - 缺项跳过：书名 / 章节空白折叠后整段剔除，不留空槽位、不留悬空分隔符；
 *   日期段由时间入参反解，恒在末尾。
 * - 日期不依 `java.time`：由 [nowMs] + [offsetSeconds] 交 [ColophonDate] 反解公历年月日。
 */
object ColophonBuilder {

    /** 段间分隔符：间隔号加双侧空格；缺项跳过时分隔符随段一起消失，不重复叠空。 */
    const val SEGMENT_SEPARATOR: String = " · "

    /**
     * 拼落款。
     * @param input 书名 / 章节输入（可空串 / 纯空白）。
     * @param nowMs 纪元毫秒戳（UTC 口径）；由上层注入，本件不读系统钟。
     * @param offsetSeconds 本地相对 UTC 偏移秒。
     * @return 两态互斥结果：已拼接 / 数据不足。
     */
    fun build(input: ColophonInput, nowMs: Long, offsetSeconds: Int): ColophonResult {
        // 日期先解：偏移非法则整段不落款，避免出「书名 · 章节」无日期的半成品。
        val decoded = ColophonDate.decode(nowMs, offsetSeconds)
        if (decoded is DateDecodeResult.Invalid) {
            return ColophonResult.InsufficientData(decoded.reason)
        }
        val parts = (decoded as DateDecodeResult.Decoded).parts

        val segments = ArrayList<ColophonSegment>(3)
        // 书名段：折叠空白后非空才入列；空白视同缺项跳过。
        val book = input.bookTitle.trim()
        if (book.isNotEmpty()) {
            segments.add(ColophonSegment(ColophonRole.BOOK, book))
        }
        // 章节段：口径同书名；缺章节不影响书名与日期落列。
        val chapter = input.chapterTitle.trim()
        if (chapter.isNotEmpty()) {
            segments.add(ColophonSegment(ColophonRole.CHAPTER, chapter))
        }
        // 日期段：恒为末段；格式为自然序「yyyy年M月d日」，不补零、不依本地化 API。
        segments.add(
            ColophonSegment(ColophonRole.DATE, formatDate(parts)),
        )

        val text = segments.joinToString(SEGMENT_SEPARATOR) { it.text }
        return ColophonResult.Composed(text, segments)
    }

    /** 公历年月日 → 落款日期文案；月 / 日按自然序直出，不做零填充。 */
    private fun formatDate(parts: ColophonDateParts): String =
        "${parts.year}年${parts.month}月${parts.day}日"
}

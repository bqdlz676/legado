package io.legado.app.help.config

data class ReaderInfoValues(
    val bookName: String = "",
    val chapterTitle: String = "",
    val time: String = "",
    val battery: Int = 0,
    val page: String = "",
    val totalPages: String = "",
    val readProgress: String = "",
    val chapter: String = "",
    val totalChapters: String = "",
    val remain: String = "",
)

sealed interface ReaderInfoPart {
    data class Text(val value: String) : ReaderInfoPart
    data class BatteryIcon(val level: Int, val showLevel: Boolean = false) : ReaderInfoPart
}

object ReaderInfoTemplate {
    const val BOOK_NAME = "{书名}"
    const val CHAPTER_TITLE = "{章节}"
    const val TIME = "{时间}"
    const val BATTERY = "{电量}"
    const val BATTERY_ICON = "{电量图标}"
    const val BATTERY_NUMBER_ICON = "{电量图标数值}"
    const val PAGE = "{页码}"
    const val TOTAL_PAGES = "{总页数}"
    const val READ_PROGRESS = "{阅读进度}"
    const val CHAPTER = "{章节序号}"
    const val TOTAL_CHAPTERS = "{章节总数}"
    const val REMAIN = "{剩余时长}"

    val placeholders = listOf(
        BOOK_NAME, CHAPTER_TITLE, TIME, BATTERY, BATTERY_ICON, BATTERY_NUMBER_ICON,
        PAGE, TOTAL_PAGES, READ_PROGRESS, CHAPTER, TOTAL_CHAPTERS,
        REMAIN,
    )

    /**
     * 剔空段后按分隔符拼接（W98 口径）：空白段不参与拼接，分隔符只在相邻两段都非空时
     * 插入；全部为空返回空串。纯函数，无 View / 状态依赖；各槽位拼接复用，不在调用点写 `if`。
     */
    fun joinNonBlank(parts: List<String>, sep: String): String =
        parts.filter { it.isNotBlank() }.joinToString(sep)

    /**
     * `{页码}/{总页数}` 段（W98）：单边空只出非空段（`3` 或 `12`），双空落空串；
     * 不残留邻接 `/`。
     */
    internal fun pagePair(page: String, totalPages: String): String =
        joinNonBlank(listOf(page, totalPages), "/")

    /**
     * `{章节序号}/{章节总数}` 段（W98）：总数未知（空串）或为 1（单章书）时整段省略；
     * 否则两段都非空才拼，单边空不残留邻接 `/`。
     */
    internal fun chapterPair(chapter: String, totalChapters: String): String =
        if (totalChapters.isBlank() || totalChapters == "1") ""
        else joinNonBlank(listOf(chapter, totalChapters), "/")

    /**
     * 模板解析后的内部片段：字面量 / 占位符真值 / 电量图标。
     *
     * 与 [ReaderInfoPart] 的区别：本模型保留「每个占位符各自成段」的边界，供渲染层按
     * 段做剔空与分隔符裁决；[ReaderInfoPart] 仍是对外合并后的文本 / 图标流。
     */
    internal sealed interface TemplateToken {
        /** 模板字面量片段（分隔符 / 前缀 / 后缀文字，原样保留）。 */
        data class Literal(val text: String) : TemplateToken

        /** 占位符真值段；[placeholder] 为命中的在册占位符常量，未知占位符为空串。 */
        data class Value(val placeholder: String, val text: String) : TemplateToken

        /** 电量图标段。 */
        data class Icon(val level: Int, val showLevel: Boolean) : TemplateToken
    }

    /**
     * 扫描模板串，产出有序片段流：字面量原样入流，在册占位符替换为真值，图标占位符入图标段。
     * 扫描规则（花括号配对 / 嵌套 / 邻接判定）与旧 `parse` 口径逐字一致，不吞字、不改写。
     */
    internal fun collectTokens(template: String, values: ReaderInfoValues): List<TemplateToken> {
        val tokens = mutableListOf<TemplateToken>()
        val literal = StringBuilder()
        // 电量原样透传：夹取/不可用落空由调用方各自收口（parse 夹 0..100，ink 层 -1 落空），
        // 避免内部夹取把 ink 层的「不可用 -1」哨兵污染成假 0%。
        val battery = values.battery
        var index = 0

        fun flushLiteral() {
            if (literal.isNotEmpty()) {
                tokens.add(TemplateToken.Literal(literal.toString()))
                literal.clear()
            }
        }

        fun addValue(placeholder: String, value: String) {
            flushLiteral()
            tokens.add(TemplateToken.Value(placeholder, value))
        }

        fun addIcon(showLevel: Boolean) {
            flushLiteral()
            tokens.add(TemplateToken.Icon(battery, showLevel))
        }

        while (index < template.length) {
            if (template[index] != '{') {
                literal.append(template[index])
                index++
                continue
            }

            var depth = 0
            var close = -1
            var containsNestedBraces = false
            var cursor = index
            while (cursor < template.length) {
                when (template[cursor]) {
                    '{' -> {
                        depth++
                        containsNestedBraces = containsNestedBraces || depth > 1
                    }

                    '}' -> {
                        depth--
                        if (depth == 0) {
                            close = cursor
                            break
                        }
                    }
                }
                cursor++
            }
            if (close < 0) {
                literal.append('{')
                index++
                continue
            }

            val token = template.substring(index, close + 1)
            val touchesOuterBrace =
                index > 0 && template[index - 1] == '{' ||
                    close + 1 < template.length && template[close + 1] == '}'
            when {
                containsNestedBraces || touchesOuterBrace -> literal.append(token)
                token == BOOK_NAME -> addValue(BOOK_NAME, values.bookName)
                token == CHAPTER_TITLE -> addValue(CHAPTER_TITLE, values.chapterTitle)
                token == TIME -> addValue(TIME, values.time)
                token == BATTERY -> addValue(BATTERY, "$battery%")
                token == BATTERY_ICON -> addIcon(showLevel = false)
                token == BATTERY_NUMBER_ICON -> addIcon(showLevel = true)
                token == PAGE -> addValue(PAGE, values.page)
                token == TOTAL_PAGES -> addValue(TOTAL_PAGES, values.totalPages)
                token == READ_PROGRESS -> addValue(READ_PROGRESS, values.readProgress)
                token == CHAPTER -> addValue(CHAPTER, values.chapter)
                token == TOTAL_CHAPTERS -> addValue(TOTAL_CHAPTERS, values.totalChapters)
                token == REMAIN -> addValue(REMAIN, values.remain)
                else -> literal.append(token)
            }
            index = close + 1
        }
        flushLiteral()
        return tokens
    }

    fun parse(template: String, values: ReaderInfoValues): List<ReaderInfoPart> {
        val parts = mutableListOf<ReaderInfoPart>()
        var pending = StringBuilder()
        collectTokens(template, values.copy(battery = values.battery.coerceIn(0, 100))).forEach { token ->
            when (token) {
                is TemplateToken.Literal -> pending.append(token.text)
                is TemplateToken.Value -> pending.append(token.text)
                is TemplateToken.Icon -> {
                    if (pending.isNotEmpty()) {
                        parts.add(ReaderInfoPart.Text(pending.toString()))
                        pending = StringBuilder()
                    }
                    parts.add(ReaderInfoPart.BatteryIcon(token.level, token.showLevel))
                }
            }
        }
        if (pending.isNotEmpty()) {
            parts.add(ReaderInfoPart.Text(pending.toString()))
        }
        return parts
    }

    fun fromLegacy(tip: Int): String = when (tip) {
        ReadTipConfig.chapterTitle -> CHAPTER_TITLE
        ReadTipConfig.time -> TIME
        ReadTipConfig.battery -> BATTERY_ICON
        ReadTipConfig.batteryPercentage -> BATTERY
        ReadTipConfig.page -> "$PAGE/$TOTAL_PAGES"
        ReadTipConfig.totalProgress -> READ_PROGRESS
        ReadTipConfig.pageAndTotal -> "$PAGE/$TOTAL_PAGES  $READ_PROGRESS"
        ReadTipConfig.bookName -> BOOK_NAME
        ReadTipConfig.timeBattery -> "$TIME  $BATTERY_ICON"
        ReadTipConfig.timeBatteryPercentage -> "$TIME $BATTERY"
        ReadTipConfig.totalProgress1 -> "$CHAPTER/$TOTAL_CHAPTERS"
        else -> ""
    }
}

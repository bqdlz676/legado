package io.legado.app.core.text.layout.noteref

/**
 * 注号计数策略。
 *
 * 为什么分三档：古籍整理本有全书通排号、章内另起号、页脚本页另起号三种排法，
 * 上层排注区时必须按同一策略取号，正文注号与注区编号才能一一对上。
 */
enum class NumberingMode {
    /** 全书连续递增，跨章跨页不回卷。 */
    CONTINUOUS_BOOK,

    /** 章内重置：进入新章从 1 重新计数。 */
    RESET_CHAPTER,

    /** 页内重置：进入新页从 1 重新计数。 */
    RESET_PAGE,
}

/**
 * 注号展示样式。本层只成串，不决定字号、上标位置与书眉版式。
 */
enum class NoteMarkStyle {
    /** 圈码 ①②③…⑳；超出圈码字表回落〔n〕并标 fallback。 */
    CIRCLED,

    /** 方括号 〔1〕。 */
    SQUARE_BRACKET,

    /** 全角括号配中文数字 （一）（二）。 */
    FULLWIDTH_PAREN,

    /** 星号；第 n 个注叠 n 颗星，叠星上限由上层裁决。 */
    ASTERISK,

    /** 无号：出空串，注条只靠锚定位，不在正文留可见标记。 */
    NONE,
}

/**
 * 格式化后的注号。
 *
 * @property mark 展示串；[NoteMarkStyle.NONE] 时为空串。
 * @property fallback 本次是否离开了原定字表（圈码超范围 / 中文数字越界降级阿拉伯数字）；
 *   为 true 时上层须按回落样式与正文书眉样式对齐，不能默认原样式字形可用。
 */
data class FormattedMark(val mark: String, val fallback: Boolean)

/**
 * 注号编号与成串内核：纯函数，不持有解析顺序状态；计数器另由 [NoteNumberer] 承担。
 */
object NoteNumbering {

    /** 圈码字表覆盖 1–20（① U+2460 … ⑳ U+2473）；Unicode 圈码另有 21–35 段，
     *  本层按古籍排版常用口径只认前 20，超出即回落，避免字体缺字渲染成豆腐块。 */
    const val CIRCLED_LIMIT: Int = 20

    private val CIRCLED_CHARS: List<Char> =
        (1..CIRCLED_LIMIT).map { '①' + (it - 1) }

    /**
     * 把第 [n] 号注格式化为展示串。
     *
     * @param n 注号，1 起正整数；非法值不抛，按回落口径出空串并标 fallback。
     * @param style 展示样式。
     */
    fun format(n: Int, style: NoteMarkStyle): FormattedMark {
        if (n < 1) return FormattedMark("", fallback = true)
        return when (style) {
            NoteMarkStyle.CIRCLED -> formatCircled(n)
            NoteMarkStyle.SQUARE_BRACKET -> FormattedMark("〔$n〕", fallback = false)
            NoteMarkStyle.FULLWIDTH_PAREN -> formatFullwidthParen(n)
            NoteMarkStyle.ASTERISK -> FormattedMark("*".repeat(n), fallback = false)
            NoteMarkStyle.NONE -> FormattedMark("", fallback = false)
        }
    }

    private fun formatCircled(n: Int): FormattedMark =
        if (n in 1..CIRCLED_LIMIT) {
            FormattedMark(CIRCLED_CHARS[n - 1].toString(), fallback = false)
        } else {
            // 圈码超范围：回落方括号是兜底字形，必须标 fallback 供上层统计与排版对齐。
            FormattedMark("〔$n〕", fallback = true)
        }

    private fun formatFullwidthParen(n: Int): FormattedMark {
        val numeral = cjkNumeral(n)
        val degraded = n > 9999
        return FormattedMark("（$numeral）", fallback = degraded)
    }

    /** 1–9999 转中文数字；越界降级阿拉伯数字并由调用方标 fallback。 */
    private fun cjkNumeral(n: Int): String {
        if (n < 10) return DIGITS[n].toString()
        if (n < 100) {
            val tens = n / 10
            val ones = n % 10
            return buildString {
                if (tens != 1) append(DIGITS[tens])
                append('十')
                if (ones != 0) append(DIGITS[ones])
            }
        }
        if (n < 1000) {
            val hundreds = n / 100
            val rest = n % 100
            return buildString {
                append(DIGITS[hundreds]); append('百')
                when {
                    rest == 0 -> Unit
                    rest < 10 -> { append('零'); append(DIGITS[rest]) }
                    else -> append(twoDigit(rest))
                }
            }
        }
        if (n < 10000) {
            val thousands = n / 1000
            val rest = n % 1000
            return buildString {
                append(DIGITS[thousands]); append('千')
                if (rest == 0) return@buildString
                if (rest < 100) append('零')
                append(cjkNumeral(rest))
            }
        }
        return n.toString()
    }

    private fun twoDigit(n: Int): String {
        val tens = n / 10
        val ones = n % 10
        return buildString {
            if (tens != 1) append(DIGITS[tens])
            append('十')
            if (ones != 0) append(DIGITS[ones])
        }
    }

    private val DIGITS = "零一二三四五六七八九"
}

/**
 * 按 [mode] 顺序取号的有状态计数器。
 *
 * 为什么有状态：编号必须与解析进注的先后一致；回卷点由章节/页上下文键判定，
 * 上层每解析到一个注锚就调一次 [next]，不得自行加减号。
 *
 * @param mode 计数策略；同一本书内中途不换策略，换策略须重建计数器并重排注区。
 */
class NoteNumberer(val mode: NumberingMode) {

    private var bookCounter = 0
    private var chapterCounter = 0
    private var pageCounter = 0
    private var lastChapter = -1
    private var lastPage = -1

    /**
     * 取下一个注号。
     *
     * @param chapterIndex 当前正文所在章序（0 起）。
     * @param pageOrdinal 当前正文所在页序（全书连续页序）。
     */
    fun next(chapterIndex: Int, pageOrdinal: Int): Int = when (mode) {
        NumberingMode.CONTINUOUS_BOOK -> {
            bookCounter += 1
            bookCounter
        }
        NumberingMode.RESET_CHAPTER -> {
            if (chapterIndex != lastChapter) {
                lastChapter = chapterIndex
                chapterCounter = 0
            }
            chapterCounter += 1
            chapterCounter
        }
        NumberingMode.RESET_PAGE -> {
            if (pageOrdinal != lastPage) {
                lastPage = pageOrdinal
                pageCounter = 0
            }
            pageCounter += 1
            pageCounter
        }
    }
}

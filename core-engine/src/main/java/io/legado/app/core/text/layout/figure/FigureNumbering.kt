package io.legado.app.core.text.layout.figure

/** 图号编排口径：按章重置（章内 图一、图二）或全书连续。 */
enum class NumberingMode { RESET_BY_CHAPTER, CONTINUOUS_BOOK }

/** 图号制式：图一 / 图 1 / 图版一。 */
enum class NumberStyle { FIGURE_CN, FIGURE_ARABIC, PLATE_CN }

/**
 * 图序编号器：章内或全书计数，按制式成标。
 *
 * 为什么编号与落版分开：编号只依赖章序与计数，不依赖几何；分页器重排图块时
 * 不得改动已发图号，故编号在内容流上先于分页裁决一次取定。
 *
 * @param mode 重置口径，注入。
 * @param style 默认制式，注入；[format] 可单条另给制式覆盖。
 */
class FigureNumbering(
    private val mode: NumberingMode,
    private val style: NumberStyle,
) {
    private var chapter: String? = null
    private var counter: Int = 0

    /**
     * 取下一个图号（章内或全书序号）。
     *
     * 按章重置时进入新章归零；全书连续时只累加。chapterId 相等判定用原值，
     * 不在此处做空白归一化，缺章号由上层兜底。
     */
    fun next(chapterId: String): Int {
        if (mode == NumberingMode.RESET_BY_CHAPTER && chapter != chapterId) {
            chapter = chapterId
            counter = 0
        }
        counter += 1
        return counter
    }

    /** 取下一个图号并按默认制式成标。 */
    fun label(chapterId: String): String = format(next(chapterId), style)

    /**
     * 按制式把序号成标：图一 / 图 1 / 图版一。
     *
     * 超范围序号（非正）不抛：前缀照出，序号回落阿拉伯数字；
     * 中文数字仅内置到九十九，再大回落阿拉伯，避免编目断层。
     */
    fun format(n: Int, style: NumberStyle): String {
        if (n <= 0) {
            return when (style) {
                NumberStyle.FIGURE_CN -> "图"
                NumberStyle.FIGURE_ARABIC -> "图 $n"
                NumberStyle.PLATE_CN -> "图版"
            }
        }
        return when (style) {
            NumberStyle.FIGURE_CN -> "图${toChinese(n)}"
            NumberStyle.FIGURE_ARABIC -> "图 $n"
            NumberStyle.PLATE_CN -> "图版${toChinese(n)}"
        }
    }

    /** 1–99 转中文序数；越界回落阿拉伯数字串。 */
    private fun toChinese(n: Int): String {
        if (n !in 1..99) return n.toString()
        val digits = "零一二三四五六七八九"
        if (n < 10) return digits[n].toString()
        if (n < 20) return "十" + if (n % 10 == 0) "" else digits[n % 10]
        val tens = n / 10
        val ones = n % 10
        return digits[tens] + "十" + if (ones == 0) "" else digits[ones]
    }
}

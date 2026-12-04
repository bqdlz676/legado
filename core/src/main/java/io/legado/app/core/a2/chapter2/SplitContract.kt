package io.legado.app.core.a2.chapter2

/**
 * 标题样式：识别层给出的候选章归属类别。
 *
 * 为什么分枚举而不是自由字符串：样式决定归并与排版时的章型取舍，自由字符串
 * 一旦出现「卷」「部」「楔子」多种写法，下游要到处写分支匹配；枚举收口后，
 * 新增样式只需在本层加一项。
 */
enum class TitleStyle {
    /** 正文章：第 X 章 / 第 X 回，参与正文阅读流。 */
    CHAPTER,

    /** 卷/部：下属若干正文章，本身不承载正文。 */
    VOLUME,

    /** 序/楔子/尾声：前后附篇，长度口径可与正文章不同。 */
    PROLOGUE,

    /** 样式无法识别：归并决策退化为只看章长与顺序。 */
    UNKNOWN,
}

/**
 * 原始候选章：解析层从正文摘出的标题与长度，尚未做契约归并。
 *
 * @param declaredNumber 标题里解析出的章号；null 记缺章号，走顺延口径
 * @param title 标题原文
 * @param length 正文字数；负数视为脏数据，归并时按太短处理
 * @param style 标题样式
 */
data class RawChapter(
    val declaredNumber: Int?,
    val title: String,
    val length: Int,
    val style: TitleStyle,
)

/**
 * 契约归并后的章。
 *
 * @param ordinal 顺延后的顺序号：缺章号不影响它，一律按出现次序排
 * @param declaredNumber 原标题章号；null 记缺章号
 * @param title 标题原文
 * @param length 章长；被并入的前章长度已累加，短章保留原长度留痕
 * @param style 标题样式
 * @param tooShort 章长低于下限
 * @param unnumbered 缺章号
 * @param mergedInto 并入的前章 ordinal；null 表示独立成章
 */
data class ContractChapter(
    val ordinal: Int,
    val declaredNumber: Int?,
    val title: String,
    val length: Int,
    val style: TitleStyle,
    val tooShort: Boolean,
    val unnumbered: Boolean,
    val mergedInto: Int?,
)

/**
 * 分章契约归并结果。
 *
 * @param chapters 归并后章序列；被并入的短章仍保留在序列里以便对账留痕
 * @param minChapterLength 本次归并采用的章长下限
 * @param continuityBroken 章号连续性校验未过：已给章号出现重复或倒退
 */
data class SplitOutcome(
    val chapters: List<ContractChapter>,
    val minChapterLength: Int,
    val continuityBroken: Boolean,
)

/**
 * 分章契约：章长下限归并 + 缺章号顺延 + 章号连续性校验。
 *
 * 为什么契约层只做归并与标记，不做文本切分：切出来的候选章来自解析层，
 * 本层只对「候选是否合格、要不要并前章」下结论，输入换源（本地文件 / 网络源）
 * 时契约口径不用重写。
 */
object SplitContract {

    /** 默认最小章长：一段可读正文的经验下限，低于此值多为标题误判或残篇。 */
    const val DEFAULT_MIN_CHAPTER_LENGTH: Int = 200

    /**
     * 按契约归并候选章。
     *
     * @param raw 候选章序列
     * @param minChapterLength 最小章长；<=0 视为下限未就绪，不做太短归并
     */
    fun split(raw: List<RawChapter>, minChapterLength: Int = DEFAULT_MIN_CHAPTER_LENGTH): SplitOutcome {
        val continuityBroken = detectBreak(raw)
        val effectiveMin = if (minChapterLength > 0) minChapterLength else 0

        val chapters = mutableListOf<ContractChapter>()
        var previousOrdinal: Int? = null

        for (entry in raw) {
            val tooShort = effectiveMin > 0 && entry.length < effectiveMin
            val unnumbered = entry.declaredNumber == null
            val ordinal = chapters.size

            if (tooShort && previousOrdinal != null) {
                // 并入前章：前章长度累加，短章自身保留并标 mergedInto；
                // 留痕是为了对账时能反查「哪些章被并掉了」，而不是从序列里消失。
                val predecessor = chapters[previousOrdinal]
                chapters[previousOrdinal] = predecessor.copy(length = predecessor.length + entry.length)
                chapters.add(
                    ContractChapter(
                        ordinal = ordinal,
                        declaredNumber = entry.declaredNumber,
                        title = entry.title,
                        length = entry.length,
                        style = entry.style,
                        tooShort = true,
                        unnumbered = unnumbered,
                        mergedInto = previousOrdinal,
                    ),
                )
            } else {
                chapters.add(
                    ContractChapter(
                        ordinal = ordinal,
                        declaredNumber = entry.declaredNumber,
                        title = entry.title,
                        length = entry.length,
                        style = entry.style,
                        tooShort = tooShort,
                        unnumbered = unnumbered,
                        mergedInto = null,
                    ),
                )
                previousOrdinal = ordinal
            }
        }

        return SplitOutcome(
            chapters = chapters,
            minChapterLength = effectiveMin,
            continuityBroken = continuityBroken,
        )
    }

    /** 章号连续性：已给章号必须严格递增；重复或倒退即判断档。 */
    private fun detectBreak(raw: List<RawChapter>): Boolean {
        var previous: Int? = null
        for (entry in raw) {
            val number = entry.declaredNumber ?: continue
            if (previous != null && number <= previous) return true
            previous = number
        }
        return false
    }
}

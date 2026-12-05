package io.legado.app.core.a2.bib2

/**
 * 著录归一辅助件：责任者角色后缀剥离、文献类型别名归一、多责任者切分、年与页码抽提。
 *
 * 为什么归一独立成件：著录串来自不同数据源（手工录入、导入文件、馆藏导出），
 * 同一槽位写法不一；规则集中一处，解析件只负责结构切分，避免口径在各处漂移。
 */
object BibNormalize2 {

    /** 责任者角色后缀，长词优先匹配，避免“编著”被先剥成“著”。 */
    private val ROLE_SUFFIXES = listOf("编著", "主编", "译注", "校注", "选编", "编译", "编", "著", "译", "撰", "注", "辑", "等")

    /** 文献类型中文别名 → GB/T 字母码。 */
    private val DOCTYPE_ALIASES = mapOf(
        "专著" to "M", "图书" to "M", "单行本" to "M",
        "期刊" to "J", "杂志" to "J",
        "报纸" to "N",
        "论文集" to "C", "文集" to "C", "会议录" to "C",
        "学位论文" to "D", "博士论文" to "D", "硕士论文" to "D",
        "报告" to "R", "标准" to "S", "专利" to "P",
    )

    /** 剥离责任者末尾角色后缀；括号外文注记一并留待解析件，不在此删名。 */
    fun stripRole(author: String): String {
        var name = author.trim()
        for (role in ROLE_SUFFIXES) {
            if (name.endsWith(role)) {
                name = name.removeSuffix(role).trim()
                break
            }
        }
        return name
    }

    /** 文献类型别名归一：单字母原样大写；中文别名字典回查；未知名返回 null。 */
    fun normalizeDocType(token: String): String? {
        val t = token.trim()
        if (t.isEmpty()) return null
        if (t.length == 1 && t[0].isLetter()) return t.uppercase()
        return DOCTYPE_ALIASES[t]
    }

    /** 多责任者切分：分号 / 逗号分隔，逐项去空白、剥角色后缀、去空名。 */
    fun splitAuthors(raw: String): List<String> {
        return raw.split(';', '；', '，', ',')
            .map { stripRole(it) }
            .filter { it.isNotEmpty() }
    }

    /** 抽提四位出版年：19xx / 20xx；未命中返回 null。 */
    fun extractYear(text: String): String? {
        val match = Regex("(19|20)\\d{2}").find(text)
        return match?.value
    }

    /** 抽提页码段：数字起，可接连字符 / 波浪号与第二段数字；未命中返回 null。 */
    fun extractPages(text: String): String? {
        val match = Regex("\\d+(?:[-–—~～]\\d+)?").find(text)
        return match?.value
    }
}

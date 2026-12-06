package io.legado.app.core.source.clean

/**
 * 正文纯文本清洗器（纯字符串处理，纯 JVM）。
 *
 * 〔为什么不实现 HTML 解析器〕本层面向的是「书源已摘出的正文片段」做去噪，不需要 DOM
 * 树、不处理样式表与脚本、不纠错嵌套标签；用正则做标签剔除与换行归并即可覆盖常见
 * `<p>` / `<div>` / `<span>` / `<br>` 残留。真正的页面解析归执行层接线的 HTML 引擎，
 * 本件只接收已经落进字符串的内容，避免在 core 里再养一套解析器造成双份维护。
 *
 * 〔清洗顺序，逐条不可调换〕
 * 1. `<br>` / `<br/>` / `<br />`（大小写不敏感）先变换行，保住段落边界；
 * 2. 再剔除其余 `<...>` 标签；
 * 3. 逐行把全角空格 U+3000 与连续空白（空格、制表符）折成单个半角空格并去行首尾；
 * 4. 内部连续空行折叠为一行，最后去掉首尾空行。
 *
 * 〔边界口径〕HTML 实体（`&nbsp;` / `&amp;` 等）不做解码，原样保留——实体解码需要
 * 实体表，归执行层；标签不成对、`<` 出现在正文文本里等病态输入按正则口径粗滤，不报错。
 * 不读时钟、不打日志、不联网、不改入参。
 */
object TextCleaner {

    /** `<br>` 换行标签：允许斜杠与内部空白，大小写不敏感。 */
    private val BR_TAG: Regex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    /** 其余 HTML 标签：尖括号内不含 `>` 的一段；不区分自闭合与配对。 */
    private val HTML_TAG: Regex = Regex("""<[^>]*>""")

    /** 行内连续空白：半角空格、制表符、全角空格 U+3000。 */
    private val RUNNING_SPACE: Regex = Regex("[ \\t\u3000]+")

    /**
     * 清洗一段正文。
     *
     * @param raw 原始正文；可为空串，空串原样返回空串
     * @return 去标签、归并空白、保段落换行后的纯文本
     */
    fun clean(raw: String): String {
        val withLines = BR_TAG.replace(raw, "\n")
        val stripped = HTML_TAG.replace(withLines, "")
        val lines = stripped.split("\n").map { line ->
            RUNNING_SPACE.replace(line, " ").trim()
        }
        val collapsed = collapseInternalBlanks(lines)
        return collapsed.dropWhile { it.isEmpty() }
            .dropLastWhile { it.isEmpty() }
            .joinToString("\n")
    }

    /** 内部连续空行折叠为一行；首尾空行留给 [clean] 统一剥离。 */
    private fun collapseInternalBlanks(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        for (line in lines) {
            if (line.isEmpty() && out.lastOrNull()?.isEmpty() == true) continue
            out.add(line)
        }
        return out
    }
}

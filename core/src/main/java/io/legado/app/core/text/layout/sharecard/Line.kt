package io.legado.app.core.text.layout.sharecard

/**
 * 正文逐字折行结果快照（不可变；上层渲染层逐行消费，拿不到折行过程可变状态）。
 *
 * @param lines 折出的各行文本，按阅读顺序自上而下；非法输入为空表。
 * @param lineCount 行数，与 [lines] 长度一致。
 * @param invalid 版心宽或字号非正，折行不成立；调用方不得把空行当「零字一行」落版。
 * @param punctLead 出现行首禁则标点：该标点被提前一行贴在上一行末尾（上一行可溢出一字宽）。
 * @param widow 末行只剩一个字；孤字行视觉上掉线，上层宜并回上行或补字。
 */
data class LineBreakResult(
    val lines: List<String>,
    val lineCount: Int,
    val invalid: Boolean,
    val punctLead: Boolean,
    val widow: Boolean,
)

/**
 * 逐字折行纯算法：一字身宽按一个字号计，按版心宽整数容量切行；不按词折、不量字形宽。
 *
 * 避头尾口径：行首禁则标点（句末 / 句中停顿 / 闭括号 / 省略破折号）不许顶在一行开头；
 * 若换行点落在这类标点前，把它提前一行并入上行末尾，标 [LineBreakResult.punctLead]。
 * 末行仅一字标 [LineBreakResult.widow]。
 */
object Line {

    /** 行首禁则标点集合：闭括号与各类停顿符号；开引号不在其列（可以起行）。 */
    internal val NO_LEAD_CHARS: Set<Char> = setOf(
        '。', '！', '？', '；', '，', '、', '：',
        '”', '’', '）', '】', '》', '…', '—', '·',
    )

    /**
     * 折行入口。
     *
     * @param text 待折正文；空串折出空表。
     * @param availWidth 版心宽（坐标单位，与字号同口径）；≤0 标 [LineBreakResult.invalid] 返空。
     * @param sizePx 正文字号（一字身宽）；≤0 同样无法算容量，按非法返空。
     */
    fun lines(text: String, availWidth: Int, sizePx: Int): LineBreakResult {
        if (availWidth <= 0 || sizePx <= 0) {
            return LineBreakResult(emptyList(), 0, invalid = true, punctLead = false, widow = false)
        }
        val capacity = availWidth / sizePx
        if (capacity <= 0) {
            return LineBreakResult(emptyList(), 0, invalid = true, punctLead = false, widow = false)
        }

        val out = mutableListOf<String>()
        var current = StringBuilder()
        var punctLead = false

        for (ch in text) {
            if (current.length < capacity) {
                current.append(ch)
            } else if (ch in NO_LEAD_CHARS) {
                // 标点提前一行：宁可上行溢出一字宽，也不让它成为行首第一个字符。
                current.append(ch)
                punctLead = true
            } else {
                out += current.toString()
                current = StringBuilder().append(ch)
            }
        }
        if (current.isNotEmpty()) out += current.toString()

        // 孤字行只在有多行时才成立；单行一字不标 widow（卡片本身就一句话）。
        val widow = out.size >= 2 && out.last().length == 1
        return LineBreakResult(out, out.size, invalid = false, punctLead = punctLead, widow = widow)
    }
}

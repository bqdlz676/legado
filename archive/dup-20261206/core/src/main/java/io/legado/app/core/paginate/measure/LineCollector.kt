package io.legado.app.core.paginate.measure

/**
 * 贪心断行收集器：按注入度量与版心宽度把文本流切成行，带中文标点避头 / 避尾规则。
 *
 * 为什么标点要避头：竖排横排共通的中文排版惯例——句读闭标点（。，、；：？！」）》…）
 * 孤零零落在次行行首会割裂阅读节奏、破坏版面观感，因此撞上断点时回挂上一行行尾
 * （悬边排出），而不是推到次行开头；开引号 / 开括号（「『（《）相反，不能留在行尾
 * 与被括文字分离，故随下一字符移到次行行首。
 *
 * 〔口径〕贪心策略：能放下就继续累加，超宽才断；单字本身超宽强制独占一行，不死循环；
 * [feed] 可多次调用，新文本续接当前未完成行；[lines] 返回已完成行加当前残留行的快照，
 * 不就地改动入参。纯 JVM，不读 IO / 时钟 / 随机。
 */
class LineCollector(
    private val metrics: CharMetrics,
    private val maxWidth: Float,
) {

    private val measure = TextMeasure(metrics)

    /** 已完成的行；[current] 是尚未断出的残留行。 */
    private val finished = mutableListOf<String>()
    private val current = StringBuilder()

    /**
     * 追加一段文本流，按版心宽度贪心断行。
     *
     * @return 断行后的当前全量行快照（与 [lines] 同口径），空文本返回既有行表
     */
    fun feed(text: String): List<String> {
        for (ch in text) {
            appendChar(ch)
        }
        return lines()
    }

    /** 返回全部行快照：已完成行 + 当前残留行；空残留不计入。 */
    fun lines(): List<String> {
        val out = finished.toMutableList()
        if (current.isNotEmpty()) {
            out += current.toString()
        }
        return out
    }

    /** 逐字符入列：放下即留；超宽先撤下字符，按标点规则择断点。 */
    private fun appendChar(ch: Char) {
        current.append(ch)
        if (measure.widthOf(current.toString()) <= maxWidth) {
            return
        }
        current.deleteCharAt(current.lastIndex)

        // 单字超宽：强制独占一行，避免空行死循环（极端窄版心兜底）。
        if (current.isEmpty()) {
            current.append(ch)
            finishLine()
            return
        }

        when {
            // 避头：闭标点回挂上一行行尾悬边，不在次行行首出现。
            ch in NO_START -> {
                current.append(ch)
                finishLine()
            }
            // 避尾：行尾开标点随下一字符移到次行行首，不与被括文字分离。
            current[current.lastIndex] in NO_END -> {
                val opener = current[current.lastIndex]
                current.deleteCharAt(current.lastIndex)
                finishLine()
                current.append(opener)
                current.append(ch)
            }
            // 普通断点：当前行收尾，字符落次行行首。
            else -> {
                finishLine()
                current.append(ch)
            }
        }
    }

    /** 收尾当前行并清空缓冲区；行内容原样保留，不做首尾空白修剪。 */
    private fun finishLine() {
        finished += current.toString()
        current.clear()
    }

    private companion object {
        /** 避头集：禁行首的句读 / 闭标点；命中则回挂上一行行尾。 */
        private val NO_START = setOf(
            '。', '，', '、', '；', '：', '？', '！',
            '”', '’', '」', '』', '）', '》', '〉', '…', '—', '·',
            '.', ',', '!', '?', ';', ':',
        )

        /** 避尾集：禁行尾的开引号 / 开括号；命中则移到次行行首。 */
        private val NO_END = setOf('“', '‘', '「', '『', '（', '《', '〈')
    }
}

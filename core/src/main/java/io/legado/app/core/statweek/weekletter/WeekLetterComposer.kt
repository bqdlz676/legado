package io.legado.app.core.statweek.weekletter

/**
 * 周报文本行拼装纯函数内核：草稿按值文本同值合并，标签并列成句；超长行按行宽截断并留痕。
 *
 * 为什么是纯对象：不读系统时钟、不做本地化查表；行宽上限由入参给定，同一份草稿两次拼装
 * 结果完全一致，离线可重放、测试可固定断言。
 */
object WeekLetterComposer {

    /** 行宽下限：至少留 3 个原文字符加省略号，避免截断后只剩标点。 */
    const val MIN_LINE_CHARS: Int = 4

    /** 行宽上限：周报一行不宜超过 200 字，超出按长文排版另走分页。 */
    const val MAX_LINE_CHARS: Int = 200

    /** 标签空白时的兜底名；不允许出现空标签行。 */
    const val FALLBACK_LABEL: String = "未命名"

    /** 留痕原因：整句超长，已按行宽截断并加省略号。 */
    const val REASON_TRUNCATED: String = "行超长已截断留痕"

    /** 留痕原因：行宽上限越界，已钳到合法区间。 */
    const val REASON_LIMIT_CLAMPED: String = "行宽上限越界已钳制"

    /**
     * 拼装结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 返回 null：空草稿、拼装成功各自是显式分支；
     * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface LetterOutcome {

        /** 空草稿态：输入列表为空，不产出任何文本行。 */
        data object NoDrafts : LetterOutcome

        /** 拼装成功态：文本行序列 + 整段正文 + 截断 / 钳制留痕。 */
        data class Composed(
            val lines: List<LetterLine>,
            val bodyText: String,
            val traces: List<LetterTrace>,
        ) : LetterOutcome
    }

    /**
     * 拼装周报正文。
     *
     * 规则：同值文本的草稿并入一行，标签按首次出现顺序并列、重复标签去重；行宽上限越界先
     * 钳制；超长行保留前缀加省略号，原文进留痕；空白标签兜底为「未命名」。
     *
     * @param drafts 待拼装草稿；空列表返回 [LetterOutcome.NoDrafts]
     * @param title 周报标题；空白则不写标题行
     * @param maxLineChars 单行字符上限；越界钳到 4–200 并留痕
     */
    fun compose(
        drafts: List<LetterDraft>,
        title: String = "",
        maxLineChars: Int = 60,
    ): LetterOutcome {
        val traces = mutableListOf<LetterTrace>()

        // 行宽先钳制：越界上限会让截断长度失真，先收进合法区间再切句。
        val limit = maxLineChars.coerceIn(MIN_LINE_CHARS, MAX_LINE_CHARS)
        if (limit != maxLineChars) {
            traces += LetterTrace(maxLineChars.toString(), limit.toString(), REASON_LIMIT_CLAMPED)
        }

        if (drafts.isEmpty()) {
            return LetterOutcome.NoDrafts
        }

        // 按值文本归组：LinkedHashMap 保留首次出现位置，合并行不插队到列表最前。
        val groups = LinkedHashMap<String, MutableList<String>>()
        for (draft in drafts) {
            val label = draft.label.trim().ifBlank { FALLBACK_LABEL }
            // 值文本先归一再归组：首尾空格不应把同值文案拆成两行。
            val value = draft.valueText.trim()
            val list = groups.getOrPut(value) { mutableListOf() }
            if (label !in list) {
                list += label
            }
        }

        val lines = groups.map { (value, labels) ->
            val raw = labels.joinToString("、") + "：" + value
            val text = truncate(raw, limit, traces)
            LetterLine(text = text, mergedCount = labels.size, sourceLabels = labels)
        }

        val bodyParts = mutableListOf<String>()
        if (title.isNotBlank()) {
            // 标题与正文同一行宽口径，超长同样截断留痕，避免标题顶破排版。
            bodyParts += truncate(title.trim(), limit, traces)
        }
        bodyParts += lines.map { it.text }
        val bodyText = bodyParts.joinToString("\n")
        return LetterOutcome.Composed(lines, bodyText, traces)
    }

    /** 超长行截断：省略号占一位，保留 `limit - 1` 个原文字符；原文与截断文本都进留痕。 */
    private fun truncate(raw: String, limit: Int, traces: MutableList<LetterTrace>): String {
        if (raw.length <= limit) return raw
        val kept = raw.substring(0, limit - 1) + "…"
        traces += LetterTrace(raw, kept, REASON_TRUNCATED)
        return kept
    }
}

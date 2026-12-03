package io.legado.app.core.compute

/**
 * 竖排标点压缩策略（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：句读悬挂、括注收窄、连续标点合并、行首避头 / 行尾避尾都是给定文本与行宽
 * 约束后的排版规则判定，不触碰平台 `Paint` / `View`、不读皮肤与字号谱系；字形墨色、列宽、
 * 字距整层后置，本件只出「每个字符占多少格、是否压缩、是否悬挂、是否无法安放」的决策数据。
 *
 * 〔口径〕单位为栅格格（一字身 = 1 格），不做 px / dp 换算；决策序列与原文逐字对齐，
 * 不允许静默丢字符：无法合法落格的字符走 [CharDecision.Rejected] 并带非空原因，由上层
 * 回排流程显式消费。所有阈值集中在本对象常量区，KDoc 写明依据。
 */
object VerticalPunctuationPolicy {

    /**
     * 普通字符占格数。
     *
     * 依据：CJK 等宽竖排一字一格；汉字、西文混排字符在本内核都按整格预算，窄体西文收窄
     * 归接线层度量端口处理，本件不读字形宽度。
     */
    const val NORMAL_GRID_CELLS: Float = 1f

    /**
     * 括注压缩后实占格数（开 / 闭括号、引号、书名号）。
     *
     * 依据：传统竖排括号与引号形制纵向收窄，字身不满格；按半格预算留出括注内边距，
     * 避免括号把相邻字挤成不等距。
     */
    const val BRACKET_COMPRESSED_CELLS: Float = 0.5f

    /**
     * 连续标点合并后，第二个起每个标点实占格数。
     *
     * 依据：叠用句读（如「！！？？」）在竖排中叠占同一纵列、半格错排；若各占整格，
     * 叠用标点会把行宽撑出近一倍，故从第二个起压到半格。
     */
    const val MERGED_PUNCT_CELLS: Float = 0.5f

    /**
     * 悬挂标点在行内累计占格数。
     *
     * 依据：行满后的句读可溢出到行框外侧（突き出し / 釣り込み），不再占用行内字身格；
     * 记 0 格，行宽累积不包含悬挂标点，避免悬挂把下一行撑折。
     */
    const val SUSPENDED_INLINE_CELLS: Float = 0f

    /**
     * 连续标点合并上限：超过此长度的标点串按非法标点串收 [CharDecision.Rejected]。
     *
     * 依据：正常行文叠用句读至多两到三个；一串四个以上连续标点多为残篇、乱码或断句失败，
     * 上层应先分句 / 清洗再排版，本内核不静默裁尾、不把多出的标点吞掉。
     */
    const val MAX_CONSECUTIVE_PUNCT: Int = 4

    /** 句读悬挂集：行满后可溢出到行框外侧的句读标点。 */
    private val HANGING_PUNCT: Set<Char> = setOf('。', '！', '？', '、', '；', '：', '，', '…', '—')

    /** 行首避头集：不得出现在一行开头的闭侧标点（闭括号、闭引号、句读、间隔号）。 */
    private val HEAD_FORBIDDEN_PUNCT: Set<Char> = setOf(
        '。', '！', '？', '、', '；', '：', '，', '）', '」', '』', '】', '》', '〉',
        '”', '’', '…', '—', '·',
    )

    /** 行尾避尾集：不得出现在一行末尾的开侧标点（开括号、开引号、书名号起首）。 */
    private val OPEN_BRACKETS: Set<Char> = setOf('（', '「', '『', '【', '《', '〈', '“', '‘')

    /** 闭括号 / 闭引号集：与开括号配对，同按半格压缩。 */
    private val CLOSE_BRACKETS: Set<Char> = setOf('）', '」', '』', '】', '》', '〉', '”', '’')

    /** 标点角色（内部分类用，不对外暴露；上层只消费 sealed 决策）。 */
    private enum class PunctRole {
        /** 普通字符（汉字 / 西文 / 空白等整格落位）。 */
        Normal,

        /** 可悬挂句读。 */
        Hangable,

        /** 开括号 / 开引号（避尾 + 半格压缩）。 */
        OpenBracket,

        /** 闭括号 / 闭引号（避头 + 半格压缩）。 */
        CloseBracket,

        /** 其余标点（避头但不可悬挂）。 */
        OtherPunct,
    }

    /**
     * 对一段文本逐字出竖排标点决策。
     *
     * @param text 待排版文本；空串返回空决策序列，不抛异常、不兜底。
     * @param lineCapacityCells 单行栅格容量（格）；非正数属非法行宽，全部字符收
     *   [CharDecision.Rejected]，不按 0 宽静默兜底。
     * @return 与原文逐字对齐的决策序列 + 折行下标表；被拒绝的字符仍占一个决策位，原因非空。
     */
    fun plan(text: CharSequence, lineCapacityCells: Int): PunctuationPlan {
        // 非法行宽边界：容量 ≤ 0 时任何字符都无法落格，逐字收 Rejected，不静默丢字符。
        if (lineCapacityCells <= 0) {
            val rejected = text.mapIndexed { index, ch ->
                CharDecision.Rejected(
                    index = index,
                    char = ch,
                    reason = "非法行宽：行容量 $lineCapacityCells 格（≤ 0），字符无法落格，须上层回传有效行宽",
                )
            }
            return PunctuationPlan(rejected, emptyList())
        }

        if (text.isEmpty()) {
            return PunctuationPlan(emptyList(), emptyList())
        }

        val decisions = mutableListOf<CharDecision>()
        val lineBreakIndices = mutableListOf<Int>()
        var lineUsedCells = 0f
        var punctRun = 0

        for (index in text.indices) {
            val ch = text[index]
            val role = roleOf(ch)
            punctRun = if (role == PunctRole.Normal) 0 else punctRun + 1

            // 超长标点串：超出合并上限的标点逐字收 Rejected，保留决策位不裁尾。
            if (punctRun > MAX_CONSECUTIVE_PUNCT) {
                decisions += CharDecision.Rejected(
                    index = index,
                    char = ch,
                    reason = "超长标点串：连续第 $punctRun 个标点，超过上限 $MAX_CONSECUTIVE_PUNCT 个，须上层分句清洗后再排",
                )
                continue
            }

            when (role) {
                PunctRole.Normal -> {
                    if (lineUsedCells + NORMAL_GRID_CELLS > lineCapacityCells) {
                        lineBreakIndices += index
                        lineUsedCells = 0f
                    }
                    decisions += CharDecision.Placed(index = index, char = ch, gridCells = NORMAL_GRID_CELLS)
                    lineUsedCells += NORMAL_GRID_CELLS
                }

                PunctRole.OpenBracket -> {
                    val cells = BRACKET_COMPRESSED_CELLS
                    // 行尾避尾：开括号落位后占满行尾且后面仍有字符，属避尾禁则；
                    // 交上层随下行回排，本内核不擅自把括号折到下行（折行决策归分页层）。
                    if (lineUsedCells > 0f &&
                        lineUsedCells + cells >= lineCapacityCells &&
                        index < text.length - 1
                    ) {
                        decisions += CharDecision.Rejected(
                            index = index,
                            char = ch,
                            reason = "行尾避尾：开括号不得居行尾，须随下行回排",
                        )
                        continue
                    }
                    if (lineUsedCells + cells > lineCapacityCells) {
                        lineBreakIndices += index
                        lineUsedCells = 0f
                    }
                    decisions += CharDecision.Compressed(
                        index = index,
                        char = ch,
                        gridCells = cells,
                        savedCells = NORMAL_GRID_CELLS - cells,
                        reason = "括注压缩：竖排开括号收窄占半格",
                    )
                    lineUsedCells += cells
                }

                PunctRole.CloseBracket -> {
                    val cells = BRACKET_COMPRESSED_CELLS
                    // 行首避头：闭括号落在新行行首属避头禁则；无法在本内核内回退上行，
                    // 收 Rejected 交上层把闭括号随上行拉回。
                    if (lineUsedCells == 0f) {
                        decisions += CharDecision.Rejected(
                            index = index,
                            char = ch,
                            reason = "行首避头：闭括号不得居行首，须随上行回排",
                        )
                        continue
                    }
                    // 闭括号放不下时也不折行：折到下行即成行首避头；留在上行尾按压缩位排。
                    decisions += CharDecision.Compressed(
                        index = index,
                        char = ch,
                        gridCells = cells,
                        savedCells = NORMAL_GRID_CELLS - cells,
                        reason = "括注压缩：竖排闭括号收窄占半格",
                    )
                    lineUsedCells += cells
                }

                PunctRole.Hangable, PunctRole.OtherPunct -> {
                    val overflowsLine = lineUsedCells + NORMAL_GRID_CELLS > lineCapacityCells
                    if (overflowsLine && role == PunctRole.Hangable) {
                        // 句读悬挂：行满后句读溢出到行框外侧，行内不占格，不触发折行。
                        decisions += CharDecision.Suspended(
                            index = index,
                            char = ch,
                            inlineCells = SUSPENDED_INLINE_CELLS,
                            reason = "句读悬挂：行满后句读溢出到行框外侧，行内不占格",
                        )
                        continue
                    }
                    if (overflowsLine) {
                        lineBreakIndices += index
                        lineUsedCells = 0f
                        // 折行后落行首且属避头标点：禁则违反，收 Rejected 交上层回排。
                        if (ch in HEAD_FORBIDDEN_PUNCT) {
                            decisions += CharDecision.Rejected(
                                index = index,
                                char = ch,
                                reason = "行首避头：句读标点不得居行首，须随上行回排",
                            )
                            continue
                        }
                    }
                    val merged = punctRun > 1
                    val cells = if (merged) MERGED_PUNCT_CELLS else NORMAL_GRID_CELLS
                    if (merged) {
                        decisions += CharDecision.Compressed(
                            index = index,
                            char = ch,
                            gridCells = cells,
                            savedCells = NORMAL_GRID_CELLS - cells,
                            reason = "连续标点合并：第 $punctRun 个标点叠占同一纵列，半格错排",
                        )
                    } else {
                        decisions += CharDecision.Placed(index = index, char = ch, gridCells = cells)
                    }
                    lineUsedCells += cells
                }
            }
        }

        return PunctuationPlan(decisions, lineBreakIndices)
    }

    /** 字符角色分类：只查本地常量表，不做字符集扫描、不读平台 API。 */
    private fun roleOf(ch: Char): PunctRole = when {
        ch in OPEN_BRACKETS -> PunctRole.OpenBracket
        ch in CLOSE_BRACKETS -> PunctRole.CloseBracket
        ch in HANGING_PUNCT -> PunctRole.Hangable
        ch.isWhitespace() -> PunctRole.Normal
        ch in HEAD_FORBIDDEN_PUNCT -> PunctRole.OtherPunct
        else -> PunctRole.Normal
    }
}

/**
 * 竖排标点排版计划（不可变）。
 *
 * @param decisions 与原文逐字对齐的决策序列；被拒绝的字符仍保留决策位，不静默丢弃。
 * @param lineBreakIndices 折行发生处的字符下标（该字符落到新行）；悬挂 / 避禁则字符不计入折行。
 */
data class PunctuationPlan(
    val decisions: List<CharDecision>,
    val lineBreakIndices: List<Int>,
)

/**
 * 单字符排版决策（sealed 结果；每个分支携带定位信息，供分页 / 渲染层逐字消费）。
 *
 * 视觉样式不在本件：悬挂偏移、括注内边距、叠用错排距离由后置皮肤层按决策类型取值。
 */
sealed class CharDecision {

    /** 原文下标（逐字对齐，禁重排时跳号）。 */
    abstract val index: Int

    /** 被决策的原字符（回源核对用，不做字符改写）。 */
    abstract val char: Char

    /** 决策原因短句；普通落位无原因，留 null。 */
    open val reason: String? = null

    /** 普通落位：占整格，不压缩、不悬挂。 */
    data class Placed(
        override val index: Int,
        override val char: Char,
        val gridCells: Float,
    ) : CharDecision()

    /** 压缩落位：括注收窄或连续标点合并；[savedCells] 为相对整格省下的格数。 */
    data class Compressed(
        override val index: Int,
        override val char: Char,
        val gridCells: Float,
        val savedCells: Float,
        override val reason: String,
    ) : CharDecision()

    /** 悬挂落位：句读溢出到行框外侧；[inlineCells] 为行内累计占格（悬挂记 0 格）。 */
    data class Suspended(
        override val index: Int,
        override val char: Char,
        val inlineCells: Float,
        override val reason: String,
    ) : CharDecision()

    /** 无法合法落格：行宽非法 / 避头 / 避尾 / 超长标点串；[reason] 非空，上层必须显式回排。 */
    data class Rejected(
        override val index: Int,
        override val char: Char,
        override val reason: String,
    ) : CharDecision()
}

package io.legado.app.core.select

import kotlin.ranges.IntRange

/**
 * 〔为什么需要本文件〕阅读页长按选词的词界判定内核：给定一段正文与长按落点下标，
 * 算出应选中的词区间；再支持向左 / 向右逐词扩选与整句扩选。本件只算下标，不绘制、
 * 不接手势计时、不读皮肤字号、不引排版引擎。纯 JVM、确定性规则：同输入两次结果一致，
 * 不 import Android；视觉高亮、气泡菜单、注音归后置接线层消费本件结论。
 *
 * 〔词界口径〕连续汉字成词；连续字母数字成词；标点与空白不成词，落点在其上时取最近
 * 词并在 [WordPickResult.Selected.trace] 留痕。中文与英文数字相遇处互为边界。
 *
 * 〔下标口径〕所有下标 0 起、与原文逐字对齐；区间为排他上界 [start, endExclusive)。
 * 选区边界不得切开 Unicode 代理对：落点 / 扩选边界若跨高、低代理，自动对齐到码点边界。
 *
 * 〔边界口径〕空正文走 [WordPickResult.EmptyText]；位置 <0 或 >长度走
 * [WordPickResult.OutOfRangeClamped]（先钳位到最近端点再选词，不抛异常）；正文全为
 * 标点 / 空白走 [WordPickResult.NoSelectableWord]；扩选方向无法识别或当前选区非法走
 * [WordPickResult.IllegalDirection]。禁 `null` 兜底、禁静默降级、禁空白态。
 */
object WordBoundaryPicker {

    /**
     * 整句收束界符：命中其一即句子结束。整句扩选时句末标点随句一并纳入选区。
     * 依据：古文与白话文共用的句读收束符号；右引号「」随引语闭合一并断句。
     */
    private val SENTENCE_END_CHARS: Set<Char> = setOf('。', '！', '？', '；', '」')

    /**
     * 长按落词主入口：落点命中词取该词；落在标点 / 空白上取最近词并留痕；越界先钳位
     * 再选词，全程不抛异常。
     *
     * @param text 待判定正文；空串返回 [WordPickResult.EmptyText]。
     * @param position 长按落点下标（0 起）；越界返回 [WordPickResult.OutOfRangeClamped]。
     * @return 五态互斥封闭结果；可选词态携带选区下标与决策留痕。
     */
    fun pickWord(text: String, position: Int): WordPickResult {
        // 空正文闸：连字符都没有，信号整体缺失，不补默认选区。
        if (text.isEmpty()) {
            return WordPickResult.EmptyText("正文为空：无字符可选词，须上层回传段落正文")
        }
        val words = buildWords(text)
        // 无可选词闸：字符全为标点 / 空白，没有可选中的正文，本件不凭空补词。
        if (words.isEmpty()) {
            return WordPickResult.NoSelectableWord(
                "正文全为标点 / 空白：无可选词，须上层回传含正文的段落",
            )
        }
        // 越界闸：位置 <0 或 >长度，先钳到最近端点再走最近词判定；钳位事实写入留痕。
        if (position < 0 || position > text.length) {
            val clamped = position.coerceIn(0, text.lastIndex)
            val located = locateNearest(text, words, clamped)
            return WordPickResult.OutOfRangeClamped(
                anchor = clamped,
                start = alignedStart(text, located.word.start),
                endExclusive = alignedEnd(text, located.word.endExclusive),
                trace = located.trace + "落点越界（$position），已钳位到下标 $clamped",
            )
        }
        val located = locateNearest(text, words, position)
        return WordPickResult.Selected(
            start = alignedStart(text, located.word.start),
            endExclusive = alignedEnd(text, located.word.endExclusive),
            anchor = position,
            trace = located.trace,
        )
    }

    /**
     * 扩选入口（枚举方向）：在当前选区基础上向左 / 向右扩一格词，或扩到整句；已到端点
     * 时保持原选区不越界，并在留痕里登记「端点未扩」。
     *
     * @param text 待判定正文。
     * @param selection 当前选区 [start, endExclusive) 口径；非法区间落 [WordPickResult.IllegalDirection]。
     * @param direction 扩选方向：逐词向左 / 逐词向右 / 整句。
     */
    fun expand(text: String, selection: IntRange, direction: ExpandDirection): WordPickResult {
        if (text.isEmpty()) {
            return WordPickResult.EmptyText("正文为空：无字符可扩选，须上层回传段落正文")
        }
        // 选区合法性闸：起点越界、上界越界或起点在上界之后，属非法输入，不猜默认选区。
        if (selection.first < 0 || selection.last >= text.length || selection.first > selection.last) {
            return WordPickResult.IllegalDirection(
                "当前选区非法（${selection.first}..${selection.last}）：越界或起点不早于终点，" +
                    "须上层回传有效选区",
            )
        }
        val words = buildWords(text)
        if (words.isEmpty()) {
            return WordPickResult.NoSelectableWord(
                "正文全为标点 / 空白：无可选词可扩，须上层回传含正文的段落",
            )
        }
        val endExclusive = selection.last + 1
        return when (direction) {
            ExpandDirection.LEFT_WORD -> expandOneWord(text, words, selection.first, endExclusive, toLeft = true)
            ExpandDirection.RIGHT_WORD -> expandOneWord(text, words, selection.first, endExclusive, toLeft = false)
            ExpandDirection.SENTENCE -> expandSentence(text, selection.first)
        }
    }

    /**
     * 扩选入口（方向名）：方向名字符串映射到枚举；无法识别时落 [WordPickResult.IllegalDirection]，
     * 禁抛异常。为什么保留字符串入口：手势 / 配置层常以配置项下发方向名，映射收口在本件。
     *
     * @param directionName 方向名：LEFT_WORD / left / 向左，RIGHT_WORD / right / 向右，SENTENCE / 整句；其余非法。
     */
    fun expand(text: String, selection: IntRange, directionName: String?): WordPickResult {
        val direction = resolveDirection(directionName)
            ?: return WordPickResult.IllegalDirection(
                "扩选方向非法：无法识别的方向名「$directionName」，仅支持向左 / 向右 / 整句",
            )
        return expand(text, selection, direction)
    }

    // ---- 内部实现 ----

    /** 字符类别：汉字 / 字母数字 / 空白 / 标点。类别判定集中此处，分支内不散落字符规则。 */
    private enum class CharKind { HANZI, ALNUM, SPACE, PUNCT }

    /** 词类别：供上层区分汉字词与英文数字词；同类连续段成词。 */
    private enum class WordKind { HANZI, ALNUM }

    /** 单个词（不可变；下标对齐原文，endExclusive 为排他上界）。 */
    private data class Word(
        val start: Int,
        val endExclusive: Int,
        val kind: WordKind,
    )

    /** 就近落词结果：命中词 + 是否落在词外（标点 / 空白）+ 决策留痕。 */
    private data class Located(
        val word: Word,
        val onBoundary: Boolean,
        val trace: List<String>,
    )

    /** CJK 统一表意文字判定：只认基本汉字块；标点 / 空白 / 拉丁字母不计入汉字词。 */
    private fun isHanzi(ch: Char): Boolean = ch.code in 0x4E00..0x9FFF

    /** 字符分类：汉字独立成类；其余字母数字成拉丁词类；空白与标点另成两类。 */
    private fun classify(ch: Char): CharKind = when {
        isHanzi(ch) -> CharKind.HANZI
        ch.isLetterOrDigit() -> CharKind.ALNUM
        ch.isWhitespace() -> CharKind.SPACE
        else -> CharKind.PUNCT
    }

    /** 扫描正文构建词表：同类连续段成词；汉字段与字母数字段相遇处互为边界。 */
    private fun buildWords(text: String): List<Word> {
        val words = mutableListOf<Word>()
        var index = 0
        val length = text.length
        while (index < length) {
            val kind = classify(text[index])
            if (kind == CharKind.HANZI || kind == CharKind.ALNUM) {
                var next = index + 1
                while (next < length && classify(text[next]) == kind) next++
                val wordKind = if (kind == CharKind.HANZI) WordKind.HANZI else WordKind.ALNUM
                words += Word(index, next, wordKind)
                index = next
            } else {
                index++
            }
        }
        return words
    }

    /**
     * 就近落词：先找包含落点的词；未命中再在左右邻词间按距离取近者，并列时取右侧词
     * （长按落点偏右半侧是常见手势偏差，取右侧更贴合手指位置）。落在词外时留痕。
     */
    private fun locateNearest(text: String, words: List<Word>, position: Int): Located {
        words.firstOrNull { position in it.start until it.endExclusive }?.let { hit ->
            return Located(hit, onBoundary = false, trace = emptyList())
        }
        val left = words.lastOrNull { it.endExclusive <= position }
        val right = words.firstOrNull { it.start >= position }
        val leftDistance = if (left == null) Int.MAX_VALUE else position - left.endExclusive
        val rightDistance = if (right == null) Int.MAX_VALUE else right.start - position
        // 上游已闸 words 非空，故左右至少其一非空；else 分支仅在右侧兜底，断言非空。
        val chosen: Word = when {
            right != null && (left == null || rightDistance <= leftDistance) -> right
            left != null -> left
            else -> right!!
        }
        // 入参 words 非空（调用前已闸），左 / 右至少有一非空，chosen 必可解析。
        val resolved: Word = chosen!!
        val surface = classify(text[position])
        val reason = "落点位于${if (surface == CharKind.SPACE) "空白" else "标点"}（下标 $position），" +
            "已取最近词「${text.substring(resolved.start, resolved.endExclusive)}」"
        return Located(resolved, onBoundary = true, trace = listOf(reason))
    }

    /**
     * 逐词扩选：向左找上一词（其上界 ≤ 当前起点），向右找下一词（其起点 ≥ 当前上界）；
     * 无邻词时保持原选区，留痕登记端点未扩，绝不越界。
     */
    private fun expandOneWord(
        text: String,
        words: List<Word>,
        start: Int,
        endExclusive: Int,
        toLeft: Boolean,
    ): WordPickResult {
        if (toLeft) {
            val previous = words.lastOrNull { it.endExclusive <= start }
            if (previous == null) {
                return WordPickResult.Selected(
                    start = alignedStart(text, start),
                    endExclusive = alignedEnd(text, endExclusive),
                    anchor = start,
                    trace = listOf("左侧已到正文端点，不再向左扩选"),
                )
            }
            return WordPickResult.Selected(
                start = alignedStart(text, previous.start),
                endExclusive = alignedEnd(text, endExclusive),
                anchor = start,
                trace = listOf("向左扩一格词：纳入「${text.substring(previous.start, previous.endExclusive)}」"),
            )
        }
        val next = words.firstOrNull { it.start >= endExclusive }
        if (next == null) {
            return WordPickResult.Selected(
                start = alignedStart(text, start),
                endExclusive = alignedEnd(text, endExclusive),
                anchor = endExclusive - 1,
                trace = listOf("右侧已到正文端点，不再向右扩选"),
            )
        }
        return WordPickResult.Selected(
            start = alignedStart(text, start),
            endExclusive = alignedEnd(text, next.endExclusive),
            anchor = endExclusive - 1,
            trace = listOf("向右扩一格词：纳入「${text.substring(next.start, next.endExclusive)}」"),
        )
    }

    /**
     * 整句扩选：从锚点向左找上一个整句收束界符，其后为句首；向右找首个收束界符，
     * 该标点随句纳入选区（排他上界 = 标点下标 +1）。首尾无界符时收到正文端点。
     */
    private fun expandSentence(text: String, anchor: Int): WordPickResult {
        var sentenceStart = 0
        for (index in anchor - 1 downTo 0) {
            if (text[index] in SENTENCE_END_CHARS) {
                sentenceStart = index + 1
                break
            }
        }
        var sentenceEndExclusive = text.length
        for (index in anchor until text.length) {
            if (text[index] in SENTENCE_END_CHARS) {
                sentenceEndExclusive = index + 1
                break
            }
        }
        return WordPickResult.Selected(
            start = alignedStart(text, sentenceStart),
            endExclusive = alignedEnd(text, sentenceEndExclusive),
            anchor = anchor,
            trace = listOf("整句扩选：句首 $sentenceStart，句末上界 $sentenceEndExclusive（收束符随句纳入）"),
        )
    }

    /** 方向名到枚举的映射；未收录返回 null，交由上层落 [WordPickResult.IllegalDirection]。 */
    private fun resolveDirection(name: String?): ExpandDirection? = when (name) {
        "LEFT_WORD", "left", "LEFT", "向左" -> ExpandDirection.LEFT_WORD
        "RIGHT_WORD", "right", "RIGHT", "向右" -> ExpandDirection.RIGHT_WORD
        "SENTENCE", "sentence", "整句" -> ExpandDirection.SENTENCE
        else -> null
    }

    /** 起点码点对齐：若起点落在低代理上（前一位为高代理），右移一位避免切开代理对。 */
    private fun alignedStart(text: String, index: Int): Int {
        if (index in 1..text.lastIndex && text[index].isLowSurrogate() &&
            text[index - 1].isHighSurrogate()
        ) {
            return index + 1
        }
        return index
    }

    /** 上界码点对齐：若上界落在高、低代理之间，右移一位把低代理纳入选区，不切半个字符。 */
    private fun alignedEnd(text: String, index: Int): Int {
        if (index in 1..text.lastIndex && text[index - 1].isHighSurrogate() &&
            text[index].isLowSurrogate()
        ) {
            return index + 1
        }
        return index
    }
}

/**
 * 扩选方向：逐词向左 / 逐词向右 / 整句。枚举收口方向集合，新增方向只改本表与映射表。
 */
enum class ExpandDirection { LEFT_WORD, RIGHT_WORD, SENTENCE }

/**
 * 选词 / 扩选封闭结果：可选中、无正文、越界钳位、无可选词、方向非法 五态互斥，禁 `null`。
 *
 * 视觉样式不在本件：高亮墨色、选区手柄、气泡菜单由后置皮肤 / 接线层按结果类型取值。
 */
sealed class WordPickResult {

    /**
     * 可选中：词区间已算出。
     * @param start 选区起点（0 起，对齐码点边界）。
     * @param endExclusive 选区排他上界（对齐码点边界）。
     * @param anchor 原始落点 / 扩选锚点下标。
     * @param trace 决策留痕：命中词、落点在标点空白、端点未扩、整句边界等，逐条可核对。
     */
    data class Selected(
        val start: Int,
        val endExclusive: Int,
        val anchor: Int,
        val trace: List<String>,
    ) : WordPickResult()

    /**
     * 无正文：正文为空串；上层须先回传段落正文，本件不猜默认选区。
     * @param reason 原因与处置方向（中文短句，可直接核对）。
     */
    data class EmptyText(val reason: String) : WordPickResult()

    /**
     * 越界钳位：落点 <0 或 >长度；已钳到最近端点并完成就近选词，钳位事实写入 [trace]。
     * @param anchor 钳位后的落点下标。
     * @param start 钳位后选区起点。
     * @param endExclusive 钳位后选区排他上界。
     * @param trace 钳位与就近选词留痕。
     */
    data class OutOfRangeClamped(
        val anchor: Int,
        val start: Int,
        val endExclusive: Int,
        val trace: List<String>,
    ) : WordPickResult()

    /**
     * 无可选词：字符全为标点 / 空白；上层须回传含正文的段落，本件不凭空补词。
     * @param reason 原因与处置方向（中文短句，可直接核对）。
     */
    data class NoSelectableWord(val reason: String) : WordPickResult()

    /**
     * 方向非法：方向名无法识别，或当前选区越界 / 起点不早于终点；禁抛异常、禁静默降级。
     * @param reason 非法原因与处置方向（中文短句，可直接核对）。
     */
    data class IllegalDirection(val reason: String) : WordPickResult()
}

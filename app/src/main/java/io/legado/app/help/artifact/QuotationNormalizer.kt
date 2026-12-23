package io.legado.app.help.artifact

/**
 * 古籍引文标点与省略号规范纯 JVM 归一器（A 段写码期纯新增，只落本文件与对应单测）。
 *
 * ## 职责边界（与 W64 出处判定、W98 异体归一的分工）
 *
 * - W64 [QuotationProvenance] / `ProvenanceChecker` 解决「引文在哪一层出处命中」，
 *   比对前自行剥标点定位实义字；W98 [GlyphVariantsNormalizer] 解决「异体 / 繁体 /
 *   通假字形归正」。那两件只读参考，本层不反向改既有件。
 * - 本层**只标本点符号**：引号开合体统一、省略号异体统一、破折号异体统一、省略号两端
 *   冗余标点折叠、首尾空白与多余换行压缩、跨行行尾连字符还原；**不改任何实义字**，不做
 *   繁简 / 异体 / 通假归字，不剥除书名号《》〈〉，不判出处层级。
 * - 夹注（括号内文字）整体保护：括号内的引号 / 省略号 / 空白一律原样保留，不扫描、不改动。
 *
 * ## 归一顺序（前置分支拦截后置，顺序即优先级）
 *
 * 1. 文本为空 / 纯空白 → [QuotationNormalizeResult.InsufficientData]；
 * 2. 括号不配对 → InsufficientData（夹注边界损坏，不替原文猜括号边界）；
 * 3. 引号不配对 → InsufficientData（开合数量不等，不替原文补 / 删引号）；
 * 4. 逐位扫描归一；改动处数超 [MAX_EDITS] → [QuotationNormalizeResult.PartiallyNormalized]，
 *    已归一段与未归原文一并保留，不继续刷改动清单；
 * 5. 零改动 → [QuotationNormalizeResult.Unchanged]；全部安全归一 →
 *    [QuotationNormalizeResult.Normalized]。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，不联网，不读外部数据文件，无可变外部状态。
 */
object QuotationNormalizer {

    /**
     * 单条引文允许登记的最大改动处数。
     * 为什么是 24 处：一条短引文的排印杂样（混用引号 / 省略号 / 破折号 / 多余空白）正常
     * 以个位数计；超过本上界说明文本可能是拼接损坏或批量脏数据，继续逐条替换会把原文
     * 改得失真，故停在边界并以 PartiallyNormalized 并列交代，不静默裁长清单。
     */
    const val MAX_EDITS: Int = 24

    /** 规范双引号开体；所有直角 / 弯体 / ASCII 双引号开体归一到此。 */
    const val CANONICAL_OPEN_DOUBLE: Char = '“'

    /** 规范双引号闭体；所有直角 / 弯体 / ASCII 双引号闭体归一到此。 */
    const val CANONICAL_CLOSE_DOUBLE: Char = '”'

    /** 规范省略号（六点，两个 U+2026）；单 / 双省略号、英文三点 / 六点一律归到此。 */
    const val CANONICAL_ELLIPSIS: String = "……"

    /** 规范破折号（双 em dash）；两个及以上连字符归一到此，单连字符归单 em dash。 */
    const val CANONICAL_DASH_PAIR: String = "——"

    /** 规范单 em dash；单个破折号异体归一到此。 */
    const val CANONICAL_DASH_SINGLE: Char = '—'

    /** 引号改动途径枚举；途径决定上层是否展示「引号统一」等标记。 */
    enum class EditReason(val label: String) {
        /** 引号开合体统一：直角「」『』、弯体“”、ASCII " 归一到规范双引号。 */
        QUOTE_UNIFY("引号统一"),

        /** 省略号统一：单 / 双 U+2026、英文三点 / 六点归一到六点省略号。 */
        ELLIPSIS_UNIFY("省略号统一"),

        /** 破折号统一：en dash / 横线 / 连字符串归一到 em dash / 双 em dash。 */
        DASH_UNIFY("破折号统一"),

        /** 省略号两端冗余标点折叠：与省略号相邻的句读标点不再并列堆叠。 */
        PUNCT_FOLD("省略号两端标点折叠"),

        /** 首尾空白与多余换行压缩：首尾剥除，内部多余空白 / 换行压成单空格或单换行。 */
        WHITESPACE_COMPRESS("空白与换行压缩"),

        /** 跨行行尾连字符还原：行尾连字符随换行一并去除，前后文接回。 */
        LINE_HYPHEN_JOIN("跨行连字符还原"),
    }

    /**
     * 单处改动记录：对齐到原始串下标，便于上层回源核对「改了哪里、为什么改」。
     *
     * @param position   原始串内起点下标（含）；不变式：`0 <= position <= raw.length`。
     * @param original   归一前的原片段（被替换 / 被折叠 / 被剥除的原文）。
     * @param normalized 归一后的片段；折叠 / 剥除时为空串。
     * @param reason     改动途径，见 [EditReason]。
     */
    data class QuotationEdit(
        val position: Int,
        val original: String,
        val normalized: String,
        val reason: EditReason,
    )

    /**
     * 归一结论四态封闭接口；禁 null、禁默认值兜底、禁静默降级。
     */
    sealed interface QuotationNormalizeResult {

        /**
         * 全部片段安全归一：[text] 为归一后串，[edits] 按原始位置升序列出每处改动与理由。
         */
        data class Normalized(
            val text: String,
            val edits: List<QuotationEdit>,
        ) : QuotationNormalizeResult

        /**
         * 部分归一：扫描中途触及 [MAX_EDITS] 上界，或存在无法安全判定的片段；
         * [text] 保留已归一段 + 未归原文，[edits] 为上界内已登记改动，[reason] 交代停在哪。
         */
        data class PartiallyNormalized(
            val text: String,
            val edits: List<QuotationEdit>,
            val reason: String,
        ) : QuotationNormalizeResult

        /** 原文已合规范式：零改动；[text] 原样带回，[reason] 说明无需改动的口径。 */
        data class Unchanged(
            val text: String,
            val reason: String,
        ) : QuotationNormalizeResult

        /** 数据 / 结构不足：空文本、括号不配对、引号不配对等；[reason] 非空，带定位口径。 */
        data class InsufficientData(val reason: String) : QuotationNormalizeResult
    }

    // ---- 字符分类常量（集中一处，改口径只改这里并回读 KDoc 依据）----

    /** 引号开体集合；闭体见 [CLOSE_QUOTE_CHARS]。ASCII `"` 走开合交替，不在此集内计数。 */
    private val OPEN_QUOTE_CHARS = setOf('「', '『', '“', '‘')

    /** 引号闭体集合。 */
    private val CLOSE_QUOTE_CHARS = setOf('」', '』', '”', '’')

    /** 括号配对表：开体 → 闭体；夹注边界判定与保护区间构造共用此表。 */
    private val BRACKET_PAIRS: Map<Char, Char> = mapOf(
        '（' to '）', '(' to ')', '【' to '】',
    )

    /** 可折叠到省略号相邻侧的句读标点；与省略号并列属排印堆叠，只留省略号。 */
    private val FOLD_AROUND_ELLIPSIS = setOf('，', '。', '、', '；', '：', ',', '.', ';', ':')

    /** 破折号异体集合；行尾连字符另由跨行规则处理，不并入本集合。 */
    private val DASH_CHARS = setOf('—', '–', '―', '─', '－')

    /** 空白字符集合：半角空格、制表、回车换行、全角空格。 */
    private val WHITESPACE_CHARS = setOf(' ', '\t', '\n', '\r', '\u3000')

    /** 跨行连字符集合：半角 / 全角连字符；仅在其后随换行时按行尾连字符还原。 */
    private val LINE_HYPHEN_CHARS = setOf('-', '－')

    /**
     * 归一入口：按 [QuotationNormalizeResult] 四态返回结论。
     *
     * @param raw 原始引文串；空 / 纯空白、括号不配对、引号不配对走 InsufficientData 显式分支。
     */
    fun normalize(raw: String): QuotationNormalizeResult {
        // 边界一：空文本无字符可规范；纯空白与空串同属无内容，不造空白态结果。
        if (raw.isBlank()) {
            return QuotationNormalizeResult.InsufficientData("引文为空或纯空白，无可规范标点的内容")
        }

        // 边界二：括号不配对。夹注边界损坏时继续扫描会把括号外文字误当夹注保护，故先整串拒绝。
        val bracketMismatch = bracketMismatchReason(raw)
        if (bracketMismatch != null) {
            return QuotationNormalizeResult.InsufficientData(bracketMismatch)
        }

        // 边界三：引号不配对。开合数量不等说明引号边界损坏，不替原文补 / 删引号。
        val quoteMismatch = quoteMismatchReason(raw)
        if (quoteMismatch != null) {
            return QuotationNormalizeResult.InsufficientData(quoteMismatch)
        }

        val protectedRanges = protectedBracketRanges(raw)
        val scanner = Scanner(raw, protectedRanges)
        val outcome = scanner.scan()

        return when {
            outcome.capHit -> QuotationNormalizeResult.PartiallyNormalized(
                text = outcome.builder.toString(),
                edits = outcome.edits,
                reason = "改动处数 ${outcome.edits.size} 达到上界 $MAX_EDITS，停止继续替换；剩余片段原样保留",
            )
            outcome.edits.isEmpty() -> QuotationNormalizeResult.Unchanged(
                text = outcome.builder.toString(),
                reason = "引号、省略号、破折号、空白与夹注边界均已合规范式，无需改动",
            )
            else -> QuotationNormalizeResult.Normalized(
                text = outcome.builder.toString(),
                edits = outcome.edits,
            )
        }
    }

    /**
     * 括号配对校验：栈式配平，闭体与栈顶开体不符或收尾有未闭合开体即返回原因；配平返回 null。
     * 抽为 internal 纯函数便于单测直接打中配对口径。
     */
    internal fun bracketMismatchReason(raw: String): String? {
        val stack = mutableListOf<Char>()
        raw.forEach { ch ->
            if (ch in BRACKET_PAIRS.keys) {
                stack.add(ch)
            } else if (ch in BRACKET_PAIRS.values) {
                val open = stack.removeLastOrNull()
                val expected = open?.let { BRACKET_PAIRS[it] }
                if (open == null || expected != ch) {
                    return "括号不配对：闭体 $ch 无对应开体"
                }
            }
        }
        if (stack.isNotEmpty()) {
            return "括号不配对：开体 ${stack.last()} 未闭合"
        }
        return null
    }

    /**
     * 引号配对校验：弯体 / 直角开合计数相等，ASCII `"` 数量为偶数；不等即返回原因，配平返回 null。
     */
    internal fun quoteMismatchReason(raw: String): String? {
        var open = 0
        var close = 0
        var asciiDouble = 0
        raw.forEach { ch ->
            when (ch) {
                in OPEN_QUOTE_CHARS -> open += 1
                in CLOSE_QUOTE_CHARS -> close += 1
                '"' -> asciiDouble += 1
            }
        }
        if (open != close) {
            return "引号不配对：开体 $open 个与闭体 $close 个数量不等"
        }
        if (asciiDouble % 2 != 0) {
            return "引号不配对：ASCII 双引号 $asciiDouble 个为奇数，无法交替开合"
        }
        return null
    }

    /**
     * 夹注保护区间：配平括号的内段（含括号本体）整体返回，扫描器在区间内逐字原样复制。
     * 前置配对校验已通过，此处栈式配对必然闭合。
     */
    private fun protectedBracketRanges(raw: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        val stack = mutableListOf<Pair<Char, Int>>()
        raw.forEachIndexed { index, ch ->
            if (ch in BRACKET_PAIRS.keys) {
                stack.add(ch to index)
            } else if (ch in BRACKET_PAIRS.values) {
                val (open, openIndex) = stack.removeLastOrNull() ?: return@forEachIndexed
                if (BRACKET_PAIRS[open] == ch) {
                    ranges.add(IntRange(openIndex, index))
                }
            }
        }
        return ranges
    }

    /** 扫描中间结果：组装串、改动清单、上界命中标记分桶收集，收口按四态落结论。 */
    private class Outcome(
        val builder: StringBuilder = StringBuilder(),
        val edits: MutableList<QuotationEdit> = mutableListOf(),
        var capHit: Boolean = false,
    )

    /**
     * 逐位扫描器；持有原始串与保护区间快照，无 IO、无可变外部状态，两次调用结果一致。
     * 扫描顺序固定从左到右，改动清单按原始位置自然升序，保证确定性。
     */
    private class Scanner(
        private val raw: String,
        private val protectedRanges: List<IntRange>,
    ) {
        private val outcome = Outcome()
        private var index = 0
        private var asciiQuoteOpen = false

        /** 上次写入输出串的字符在原始串中的起点下标；省略号前标点折叠回源定位用。 */
        private var lastRawPos = -1

        /** 输出串当前结尾是否为省略号；省略号后标点折叠据此判定。 */
        private var trailingEllipsis = false

        fun scan(): Outcome {
            while (index < raw.length) {
                if (outcome.capHit) break
                when {
                    inProtectedRange(index) -> appendProtected()
                    isWhitespaceRun(index) -> compressWhitespace()
                    isLineHyphenBreak(index) -> joinLineHyphen()
                    isEllipsisRun(index) -> unifyEllipsis()
                    isDashRun(index) -> unifyDash()
                    raw[index] == '"' -> unifyAsciiDoubleQuote()
                    raw[index] in OPEN_QUOTE_CHARS -> appendCanonicalQuote(index, open = true)
                    raw[index] in CLOSE_QUOTE_CHARS -> appendCanonicalQuote(index, open = false)
                    else -> appendOrdinary(raw[index], index)
                }
            }
            // 上界命中后剩余原文原样接回，保证结论串可回读，不丢尾段。
            if (outcome.capHit && index < raw.length) {
                outcome.builder.append(raw.substring(index))
            }
            return outcome
        }

        // ---- 区间与字符分类 ----

        /** 下标是否落在某个夹注保护区间内。 */
        private fun inProtectedRange(i: Int): Boolean =
            protectedRanges.any { i in it }

        /** 从 i 起是否为空白段。 */
        private fun isWhitespaceRun(i: Int): Boolean = raw[i] in WHITESPACE_CHARS

        /** 从 i 起是否为「行尾连字符 + 换行」跨行片段。 */
        private fun isLineHyphenBreak(i: Int): Boolean {
            if (raw[i] !in LINE_HYPHEN_CHARS) return false
            var j = i + 1
            while (j < raw.length && raw[j] == ' ') j += 1
            return j < raw.length && raw[j] == '\n'
        }

        /** 从 i 起是否为省略号段：U+2026 同字符连段，或 ASCII 点 ≥3 连段。 */
        private fun isEllipsisRun(i: Int): Boolean {
            if (raw[i] == '…') return true
            if (raw[i] == '.') {
                var j = i
                while (j < raw.length && raw[j] == '.') j += 1
                return j - i >= 3
            }
            return false
        }

        /** 从 i 起是否为破折号异体连段。 */
        private fun isDashRun(i: Int): Boolean = raw[i] in DASH_CHARS

        // ---- 各归一动作 ----

        /** 夹注保护段：括号本体与内文逐字原样复制，不登记改动。 */
        private fun appendProtected() {
            val range = protectedRanges.first { index in it }
            outcome.builder.append(raw.substring(range.first, range.last + 1))
            lastRawPos = range.first
            trailingEllipsis = false
            index = range.last + 1
        }

        /** 空白段压缩：首尾剥除，内部含换行压单换行，否则压单空格。 */
        private fun compressWhitespace() {
            val start = index
            while (index < raw.length && raw[index] in WHITESPACE_CHARS) index += 1
            val run = raw.substring(start, index)
            val leading = outcome.builder.isEmpty()
            val trailing = index == raw.length
            when {
                leading || trailing -> recordEdit(start, run, "", EditReason.WHITESPACE_COMPRESS)
                else -> {
                    val collapsed = if (run.contains('\n')) "\n" else " "
                    appendOutput(collapsed, start)
                    if (run.length > collapsed.length) {
                        recordEdit(start, run, collapsed, EditReason.WHITESPACE_COMPRESS)
                    }
                }
            }
        }

        /** 跨行行尾连字符还原：连字符及其后换行 / 行首空白一并剥除，前后文接回。 */
        private fun joinLineHyphen() {
            val start = index
            // 连字符本体
            index += 1
            // 连字符后到换行前的空格
            while (index < raw.length && raw[index] == ' ') index += 1
            // 换行及其后行首空白
            if (index < raw.length && raw[index] == '\n') index += 1
            while (index < raw.length && raw[index] in WHITESPACE_CHARS) index += 1
            val removed = raw.substring(start, index)
            recordEdit(start, removed, "", EditReason.LINE_HYPHEN_JOIN)
            trailingEllipsis = false
        }

        /** 省略号异体归一到六点；归一前先折叠紧邻的前置句读标点。 */
        private fun unifyEllipsis() {
            foldPreEllipsisPunct()
            val start = index
            if (raw[index] == '…') {
                while (index < raw.length && raw[index] == '…') index += 1
            } else {
                while (index < raw.length && raw[index] == '.') index += 1
            }
            val original = raw.substring(start, index)
            appendOutput(CANONICAL_ELLIPSIS, start)
            trailingEllipsis = true
            if (original != CANONICAL_ELLIPSIS) {
                recordEdit(start, original, CANONICAL_ELLIPSIS, EditReason.ELLIPSIS_UNIFY)
            }
            // 省略号后紧邻的句读标点折叠：跳过并登记，不写入输出串。
            foldPostEllipsisPunct()
        }

        /** 破折号连段归一：≥2 个归双 em dash，单个归单 em dash。 */
        private fun unifyDash() {
            val start = index
            while (index < raw.length && raw[index] in DASH_CHARS) index += 1
            val original = raw.substring(start, index)
            val normalized = if (original.length >= 2) CANONICAL_DASH_PAIR else CANONICAL_DASH_SINGLE.toString()
            appendOutput(normalized, start)
            trailingEllipsis = false
            if (original != normalized) {
                recordEdit(start, original, normalized, EditReason.DASH_UNIFY)
            }
        }

        /** ASCII 双引号按开合交替归一到规范双引号。 */
        private fun unifyAsciiDoubleQuote() {
            val open = !asciiQuoteOpen
            asciiQuoteOpen = open
            appendCanonicalQuote(index, open)
        }

        /** 弯体 / 直角引号归一到规范双引号；闭体与开体映射方向固定。 */
        private fun appendCanonicalQuote(i: Int, open: Boolean) {
            val canonical = if (open) CANONICAL_OPEN_DOUBLE else CANONICAL_CLOSE_DOUBLE
            val original = raw[i].toString()
            appendOutput(canonical.toString(), i)
            trailingEllipsis = false
            if (original != canonical.toString()) {
                recordEdit(i, original, canonical.toString(), EditReason.QUOTE_UNIFY)
            }
            index += 1
        }

        /** 普通字符原样写入；书名号《》〈〉等不在任何归一集合内，天然保留。 */
        private fun appendOrdinary(ch: Char, i: Int) {
            // 省略号后紧邻句读标点折叠：命中即跳过登记，不写入。
            if (trailingEllipsis && ch in FOLD_AROUND_ELLIPSIS) {
                recordEdit(i, ch.toString(), "", EditReason.PUNCT_FOLD)
                index += 1
                return
            }
            appendOutput(ch.toString(), i)
            trailingEllipsis = false
            index += 1
        }

        // ---- 折叠与登记辅助 ----

        /** 省略号前置标点折叠：输出串尾字符为句读标点时弹出并登记。 */
        private fun foldPreEllipsisPunct() {
            if (!trailingEllipsis && outcome.builder.isNotEmpty()) {
                val last = outcome.builder.last()
                if (last in FOLD_AROUND_ELLIPSIS && lastRawPos >= 0) {
                    outcome.builder.deleteCharAt(outcome.builder.length - 1)
                    recordEdit(lastRawPos, last.toString(), "", EditReason.PUNCT_FOLD)
                }
            }
        }

        /** 省略号后置标点折叠：向后吞掉紧邻句读标点与空白之间的句读标点。 */
        private fun foldPostEllipsisPunct() {
            while (index < raw.length && raw[index] in FOLD_AROUND_ELLIPSIS) {
                recordEdit(index, raw[index].toString(), "", EditReason.PUNCT_FOLD)
                index += 1
            }
        }

        /** 写入输出串并回写最近原始下标；上界检查在登记改动处统一做。 */
        private fun appendOutput(text: String, rawPos: Int) {
            outcome.builder.append(text)
            lastRawPos = rawPos
        }

        /**
         * 登记一处改动；先查上界：已满则置 capHit 并回退本次动作，不再追加改动记录。
         * 回退方式：上界检查放在登记前，调用方在 recordEdit 前已完成写入时，由扫描循环
         * 收口统一把剩余原文接回；已写入的上界内片段保留在结论串中。
         */
        private fun recordEdit(position: Int, original: String, normalized: String, reason: EditReason) {
            if (outcome.edits.size >= MAX_EDITS) {
                outcome.capHit = true
                return
            }
            outcome.edits.add(QuotationEdit(position, original, normalized, reason))
        }
    }
}

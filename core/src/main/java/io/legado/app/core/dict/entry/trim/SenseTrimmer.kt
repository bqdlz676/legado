package io.legado.app.core.dict.entry.trim

/**
 * 释义裁剪纯 JVM 内核：超长释义按句界截断并挂省略号；首义项默认完整保留；
 * 裁剪字数上限由入参可调；每条剔除 / 截断留痕、可回源原始下标。
 *
 * 〔裁剪口径〕
 * 1. 字数上限 [maxChars]：≤0 回落 [DEFAULT_MAX_CHARS]，低于 [MIN_MAX_CHARS] 抬到下限；
 *    上限集中入参，调用方可按字典 / 场景调，不改本件常量；
 * 2. 句界截断：超上限时在限额内找最后一个句读符号（。！？；!?; 换行），保留到该句读为止；
 *    限额内无句读则按字数硬切；两种截断末尾都挂 [ELLIPSIS]，截断点进留痕；
 * 3. 首义项完整：首条存活释义默认不做句界 / 硬截断，整段保留，置 [Trace.firstIntact]；
 *    上游显式关闭 [keepFirstIntact] 时首条同样走裁剪口径；
 * 4. 空白剔除：归一后为空的条目不占位，逐条理入留痕；存活次序保持原始次序，本件不重排。
 *
 * 〔边界〕空列表、全空白、`null` 文本、上限越界、无句读长句均有显式口径，
 * 不留空白态与崩溃路径。纯函数、不可变；不联网、不读时钟、不持可变状态，可并发调用。
 */
object SenseTrimmer {

    /** 默认单条释义字数上限；[maxChars] ≤0 时回落到本值。集中一处，改口径只改这里。 */
    const val DEFAULT_MAX_CHARS: Int = 120

    /** 单条释义字数硬下限；[maxChars] 低于本值抬到本值，防止限额小到截不出整词。 */
    const val MIN_MAX_CHARS: Int = 16

    /** 截断省略号；中文释义场景用双字省略号，与正文风格一致。 */
    const val ELLIPSIS: String = "……"

    /** 句读符号集合：句界截断只认这些字符，英文句读一并纳入，兼容混排释义。 */
    private val ENDERS = setOf('。', '！', '？', '；', '!', '?', ';', '\n')

    /**
     * 裁剪入口：原始义项序列 → sealed 结论。
     *
     * @param items 上游落成的原始释义；[TrimItem.originalIndex] 为回源下标
     * @param maxChars 单条字数上限；≤0 取 [DEFAULT_MAX_CHARS]，低于 [MIN_MAX_CHARS] 抬下限
     * @param keepFirstIntact `true`（默认）首条存活释义完整保留；`false` 首条同样参与裁剪
     * @return [TrimOutcome.Trimmed] 或 [TrimOutcome.Empty]
     */
    fun trim(
        items: List<TrimItem>,
        maxChars: Int = DEFAULT_MAX_CHARS,
        keepFirstIntact: Boolean = true,
    ): TrimOutcome {
        if (items.isEmpty()) {
            // 空输入直接落空态：给原因，不返空 list 让上层猜展示。
            return TrimOutcome.Empty(
                reason = "输入释义列表为空，无释义可裁",
                droppedBlanks = emptyList(),
            )
        }

        // 空白剔除：逐条归一，归一后为空的条目不占位，逐条理入留痕。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<TrimItem>()
        for (item in items) {
            val normalized = normalizeText(item.text)
            if (normalized.isEmpty()) {
                blanks += BlankDropped(originalIndex = item.originalIndex, rawText = item.text)
            } else {
                alive += item.copy(text = normalized)
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空态照样带回完整空白留痕，便于上游核对脏数据。
            return TrimOutcome.Empty(
                reason = "全部释义归一后为空白，已逐条剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        val limit = clampMaxChars(maxChars)
        val marks = mutableListOf<TruncatedMark>()
        var firstIntact = false

        val senses = alive.mapIndexed { index, item ->
            // 首义项完整口径：首条且开关开启 → 整段保留，不找句读、不挂省略号。
            val isFirst = index == 0
            if (isFirst && keepFirstIntact) {
                firstIntact = true
                return@mapIndexed TrimmedSense(
                    originalIndex = item.originalIndex,
                    text = item.text!!,
                    truncated = false,
                    cutAt = 0,
                )
            }
            clipOne(item, limit, marks)
        }

        return TrimOutcome.Trimmed(
            senses = senses,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                truncated = marks.toList(),
                firstIntact = firstIntact,
            ),
        )
    }

    /** 裁单条：未超上限原样返回；超上限先找句界，无句界再硬切；截断点进留痕。 */
    private fun clipOne(
        item: TrimItem,
        limit: Int,
        marks: MutableList<TruncatedMark>,
    ): TrimmedSense {
        val text = item.text!!
        if (text.length <= limit) {
            return TrimmedSense(item.originalIndex, text, truncated = false, cutAt = 0)
        }
        val ender = lastEnder(text, limit)
        val (kept, cutAt, reason) = if (ender >= 0) {
            // 句界：保留到句读符号为止，语义不断在词中。
            Triple(text.substring(0, ender + 1), ender + 1, "sentenceBoundary")
        } else {
            // 硬切：限额内无句读，按字数截断，避免长句无限超栏。
            Triple(text.substring(0, limit), limit, "hardCut")
        }
        marks += TruncatedMark(
            originalIndex = item.originalIndex,
            cutAt = cutAt,
            reason = reason,
        )
        return TrimmedSense(
            originalIndex = item.originalIndex,
            text = kept + ELLIPSIS,
            truncated = true,
            cutAt = cutAt,
        )
    }

    /** 在 [0, limit) 区间内找最后一个句读符号下标；无则返 -1。 */
    private fun lastEnder(text: String, limit: Int): Int {
        var idx = -1
        val bound = minOf(limit, text.length)
        for (i in 0 until bound) {
            if (text[i] in ENDERS) idx = i
        }
        return idx
    }

    /** 上限钳制：≤0 回落默认值，低于硬下限抬下限；保证限额永远在确定区间内。 */
    private fun clampMaxChars(maxChars: Int): Int = when {
        maxChars <= 0 -> DEFAULT_MAX_CHARS
        maxChars < MIN_MAX_CHARS -> MIN_MAX_CHARS
        else -> maxChars
    }

    /** 文本归一：首尾空白裁掉、内部连续空白压成单个空格；`null` 按空串处理。 */
    private fun normalizeText(raw: String?): String {
        if (raw == null) return ""
        return raw.trim().replace(Regex("\\s+"), " ")
    }
}

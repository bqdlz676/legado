package io.legado.app.core.dict

/**
 * 音标字符串归一与音节切分纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：上游字典件给出的注音书写格式不统一——外层常被括号 / 斜杠包裹，音节之间
 * 混用空格、圆点、连字符，主重音符号附在音节前；本件把原始音标串转为三态结论：切出多
 * 音节、无分隔单音节、或整串拒绝（带原因），供展示层与读音索引稳定消费。
 *
 * 〔口径〕
 * 1. 空串 / 纯空白 → [PhoneticResult.Rejected]，不猜默认读音；
 * 2. trim 后长度超 [PhoneticLimits.MAX_PHONETIC_LENGTH] → 整串拒绝，不截断；
 * 3. 左右括号数量不配对 → 整串拒绝；配对后剥去单层同对外层包裹括号；
 * 4. 分隔符落在首尾、或两个分隔符相邻 → 整串拒绝，不吞出空音节；
 * 5. 切出音节数为 0 → 拒绝；超过 [PhoneticLimits.MAX_SYLLABLES] → 拒绝；
 * 6. 主重音符号必须附着在非空音节上，悬空或序号越界 → 拒绝；符号本身保留在音节文本内；
 * 7. 单音节进 [PhoneticResult.Single]，多音节进 [PhoneticResult.Split]；音节顺序即
 *    输入顺序，两次调用同一输入结论逐字段一致（幂等），不依赖 hash 序。
 *
 * 〔分工边界〕本件只做音标串括号与分隔符归一、音节切分、重音定位与越界拒绝；词性过滤在
 * [DictPosFilter]，例句抽取在 [DictExampleExtractor]，批次分片在 [DictSharder]；
 * 本件不引用其内部符号，不查表、不接查词链路与 ui 展示层。
 *
 * 纯函数、确定性：不联网、不读时钟、不持有可变状态，可并发调用。
 */
object PhoneticSplitter {

    /**
     * 切分入口：把一条原始音标串转为 [PhoneticResult] 三态结论。
     *
     * @param phonetic 原始音标串；`null` 以外的空串 / 纯空白走拒绝态
     * @return 三态之一：[PhoneticResult.Split] / [PhoneticResult.Single] /
     *         [PhoneticResult.Rejected]
     */
    fun split(phonetic: String): PhoneticResult {
        val events = mutableListOf<PhoneticEvent>(PhoneticEvent.Submitted(rawLength = phonetic.length))

        // 闸一：空串 / 纯空白。不猜默认读音，整串拒绝并带原因。
        val trimmed = phonetic.trim()
        if (trimmed.isEmpty()) {
            return reject(
                kind = PhoneticOffense.Kind.EMPTY,
                fragment = phonetic,
                reason = "音标为空：未提供任何可切分的注音字符",
            )
        }

        // 闸二：整串超长。不静默截断，交上游核对是否误灌整段释义。
        if (trimmed.length > PhoneticLimits.MAX_PHONETIC_LENGTH) {
            return reject(
                kind = PhoneticOffense.Kind.TOO_LONG,
                fragment = trimmed.take(PhoneticLimits.MAX_PHONETIC_LENGTH + 1),
                reason = "音标长度 ${trimmed.length} 超过上限 ${PhoneticLimits.MAX_PHONETIC_LENGTH}",
            )
        }

        // 闸三：括号配对校验。任一对左右数量不一致即整串拒绝；自映射括号（斜杠）须为偶数个。
        val bracketMismatch = PhoneticLimits.BRACKETS.entries.firstOrNull { (open, close) ->
            val openCount = trimmed.count { it == open }
            val closeCount = trimmed.count { it == close }
            if (open == close) openCount % 2 != 0 else openCount != closeCount
        }
        if (bracketMismatch != null) {
            val open = bracketMismatch.key
            val close = bracketMismatch.value
            return reject(
                kind = PhoneticOffense.Kind.UNBALANCED_PARENS,
                fragment = trimmed,
                reason = "括号不配对：「$open」${trimmed.count { it == open }} 个 vs " +
                    "「$close」${trimmed.count { it == close }} 个",
            )
        }

        // 剥单层同对外层括号；剥后仍为空则按空串拒绝。
        val inner = stripOuterBrackets(trimmed, events)
        if (inner.isEmpty()) {
            return reject(
                kind = PhoneticOffense.Kind.EMPTY,
                fragment = trimmed,
                reason = "剥去外层括号后音标为空",
            )
        }

        // 闸四：分隔符落在首尾，切不出首 / 尾音节。
        if (inner.first() in PhoneticLimits.DELIMITERS || inner.last() in PhoneticLimits.DELIMITERS) {
            return reject(
                kind = PhoneticOffense.Kind.DELIMITER_AT_EDGE,
                fragment = inner,
                reason = "分隔符出现在音标首尾：首字符「${inner.first()}」、" +
                    "尾字符「${inner.last()}」",
            )
        }

        // 闸五：连续分隔符，两个分隔符之间没有音节。
        val consecutive = consecutiveDelimiter(inner)
        if (consecutive != null) {
            return reject(
                kind = PhoneticOffense.Kind.CONSECUTIVE_DELIMITERS,
                fragment = inner,
                reason = "相邻分隔符「${consecutive.first()}」「${consecutive.second()}」之间无音节",
            )
        }

        // 按分隔符切分；段内顺带去首尾空白（段间空格本身已是分隔符）。
        val segments = splitSegments(inner)

        // 闸六：零音节兜底（正常被首尾 / 连续闸拦住，此处只守不变量）。
        if (segments.isEmpty()) {
            return reject(
                kind = PhoneticOffense.Kind.ZERO_SYLLABLES,
                fragment = inner,
                reason = "归一后音节数为 0",
            )
        }

        // 闸七：音节数超上限。不合并尾音节，整串拒绝并回报实际音节数。
        if (segments.size > PhoneticLimits.MAX_SYLLABLES) {
            return reject(
                kind = PhoneticOffense.Kind.TOO_MANY_SYLLABLES,
                fragment = inner,
                reason = "音节数 ${segments.size} 超过上限 ${PhoneticLimits.MAX_SYLLABLES}",
            )
        }

        // 闸八：主重音定位。重音必须附着在非空音节上；序号越界同样拒绝。
        val stress = locateStress(segments) ?: return reject(
            kind = PhoneticOffense.Kind.STRESS_OUT_OF_RANGE,
            fragment = inner,
            reason = "主重音符号悬空：未附着在任何非空音节上",
        )
        if (stress.index >= segments.size) {
            return reject(
                kind = PhoneticOffense.Kind.STRESS_OUT_OF_RANGE,
                fragment = inner,
                reason = "重音序号 ${stress.index} 越界：音节数 ${segments.size}",
            )
        }

        val normalized = segments.joinToString(separator = " ")
        events += PhoneticEvent.Normalized(normalized = normalized)

        // 单音节态：整串即唯一音节，不硬切成空清单。
        if (segments.size == 1) {
            events += PhoneticEvent.SingleSyllable(whole = segments.first())
            if (stress.index >= 0) {
                events += PhoneticEvent.StressMarked(index = stress.index)
            }
            val record = PhoneticRecord(
                original = phonetic,
                normalized = normalized,
                syllableCount = 1,
                stressIndex = stress.index.takeIf { it >= 0 },
            )
            return PhoneticResult.Single(
                record = record,
                whole = segments.first(),
                events = events.toList(),
            )
        }

        // 已切分态：顺序即输入顺序，稳定排列，不依赖 hash 序。
        events += PhoneticEvent.SplitApplied(syllableCount = segments.size)
        if (stress.index >= 0) {
            events += PhoneticEvent.StressMarked(index = stress.index)
        }
        val stressOrNull = stress.index.takeIf { it >= 0 }
        val record = PhoneticRecord(
            original = phonetic,
            normalized = normalized,
            syllableCount = segments.size,
            stressIndex = stressOrNull,
        )
        return PhoneticResult.Split(
            record = record,
            syllables = segments,
            stressIndex = stressOrNull,
            events = events.toList(),
        )
    }

    /** 剥去单层同对外层括号；不成对或首尾不匹配则原样返回。 */
    private fun stripOuterBrackets(text: String, events: MutableList<PhoneticEvent>): String {
        val open = text.first()
        val close = PhoneticLimits.BRACKETS[open] ?: return text
        if (text.last() != close) return text
        events += PhoneticEvent.OuterBracketsStripped(open = open, close = close)
        return text.substring(1, text.length - 1).trim()
    }

    /** 返回第一对相邻分隔符；无连续分隔符返回 `null`。 */
    private fun consecutiveDelimiter(text: String): Pair<Char, Char>? {
        for (index in 0 until text.length - 1) {
            val current = text[index]
            val next = text[index + 1]
            if (current in PhoneticLimits.DELIMITERS && next in PhoneticLimits.DELIMITERS) {
                return current to next
            }
        }
        return null
    }

    /** 按分隔符集切分；各段去首尾空白，保留段内重音与音标符号。 */
    private fun splitSegments(text: String): List<String> {
        val segments = mutableListOf<String>()
        val builder = StringBuilder()
        for (char in text) {
            if (char in PhoneticLimits.DELIMITERS) {
                segments += builder.toString().trim()
                builder.clear()
            } else {
                builder.append(char)
            }
        }
        segments += builder.toString().trim()
        return segments.filter { it.isNotEmpty() }
    }

    /**
     * 定位主重音：返回附着音节的 0 基序号；重音落在去符号后为空的段上视为悬空，返回 `null`。
     * 多个主重音时取首现序号，其余符号仍保留在各自段文本内。
     */
    private fun locateStress(segments: List<String>): StressHit? {
        segments.forEachIndexed { index, segment ->
            if (PhoneticLimits.PRIMARY_STRESS in segment) {
                val bare = segment
                    .replace(PhoneticLimits.PRIMARY_STRESS.toString(), "")
                    .replace(PhoneticLimits.SECONDARY_STRESS.toString(), "")
                    .trim()
                if (bare.isEmpty()) return null
                return StressHit(index)
            }
        }
        return StressHit(-1)
    }

    /** 重音定位结果：`index < 0` 表示无主重音。 */
    private data class StressHit(val index: Int)

    /** 统一构造拒绝态：类别、片段、原因一并带齐，禁静默；事件清单不上拒绝态。 */
    private fun reject(
        kind: PhoneticOffense.Kind,
        fragment: String?,
        reason: String,
    ): PhoneticResult.Rejected {
        val offense = PhoneticOffense(kind = kind, offendingFragment = fragment, reason = reason)
        return PhoneticResult.Rejected(
            reason = reason,
            offenses = listOf(offense),
        )
    }
}

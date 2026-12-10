package io.legado.app.core.a2.morph2

/**
 * 词形归一内核：去叠字 → 去语气尾 → 简繁与异体归一 → 词形键生成。
 *
 * 为什么表只收一小撮常用字：全量简繁 / 异体对照属数据资产，应由上层数据包挂接；
 * core 层零外部依赖，只保留口径演示所需条目，表外字符原样透传并打 unmapped 标记，
 * 不让未知字静默挤进归一结果。
 *
 * 顺序口径：先折叠字再剥语气尾，避免尾字被叠字折叠后误判语气词；简繁异体归一在最后，
 * 保证语气尾剥离针对的是原字位。
 */
object MorphNormalizer2 {

    /** 繁体 → 简体精简表（仅演示口径，全量表由上层挂接）。 */
    private val TRAD_TO_SIMP: Map<Char, Char> = mapOf(
        '後' to '后', '裡' to '里', '說' to '说', '話' to '话', '國' to '国',
        '學' to '学', '書' to '书', '見' to '见', '馬' to '马', '魚' to '鱼',
        '龍' to '龙', '門' to '门', '車' to '车', '東' to '东', '長' to '长',
        '時' to '时', '過' to '过', '還' to '还', '對' to '对', '從' to '从',
        '個' to '个', '來' to '来', '為' to '为', '無' to '无', '與' to '与',
    )

    /** 异体字 → 正体精简表。 */
    private val VARIANT_TO_STD: Map<Char, Char> = mapOf(
        '衆' to '众', '羣' to '群', '牀' to '床', '牆' to '墙', '號' to '号',
        '聲' to '声', '跡' to '迹', '埜' to '野', '峯' to '峰', '裏' to '里',
    )

    /** 句尾语气词集合；只从串尾剥离，串中同形字不动。 */
    private val MODAL_PARTICLES: Set<Char> = setOf(
        '吗', '呢', '吧', '啊', '呀', '哦', '啦', '嘞', '嘛', '哇',
        '噢', '喔', '呗', '喽', '哎', '唉',
    )

    /**
     * 归一入口。
     *
     * @param text 原词形
     * @param maxKeyLen 词形键长度上限；负数视为非法输入
     * @return 归一回执；空白输入或负上限返 [MorphMark2.INVALID]
     */
    fun normalize(text: String, maxKeyLen: Int = 32): MorphOutcome {
        if (text.isBlank() || maxKeyLen < 0) {
            return MorphOutcome("", "", MorphMark2.INVALID, false, false, false, emptyList())
        }

        val redup = collapseRedup(text.trim())
        val suffix = stripTrailingParticle(redup.text)
        val converted = convertChars(suffix.text)

        var key = converted.text.lowercase().filter { it.isLetterOrDigit() || isCjk(it) }
        var clamped = false
        if (key.length > maxKeyLen) {
            key = key.substring(0, maxKeyLen)
            clamped = true
        }

        val mark = when {
            clamped -> MorphMark2.CLAMPED
            converted.unmapped.isNotEmpty() -> MorphMark2.ASSUMED
            else -> MorphMark2.PLAIN
        }
        return MorphOutcome(
            lemma = converted.text,
            key = key,
            mark = mark,
            redupCollapsed = redup.collapsed,
            suffixStripped = suffix.collapsed,
            converted = converted.hit,
            unmapped = converted.unmapped,
        )
    }

    /** 只取词形键；等价于 [normalize] 的 key 位，供上层建索引直调。 */
    fun lemmaKey(text: String, maxKeyLen: Int = 32): String = normalize(text, maxKeyLen).key

    /** 相邻同字折叠为一字（AA / AABB 同口径）；返回折叠后串与是否发生折叠。 */
    private fun collapseRedup(input: String): Reduction {
        val out = StringBuilder()
        var collapsed = false
        for (ch in input) {
            if (out.isNotEmpty() && out[out.length - 1] == ch && isCjk(ch)) {
                collapsed = true
                continue
            }
            out.append(ch)
        }
        return Reduction(out.toString(), collapsed)
    }

    /** 从串尾连续剥离语气词；串中语气词保留。 */
    private fun stripTrailingParticle(input: String): Reduction {
        var end = input.length
        var stripped = false
        while (end > 0 && input[end - 1] in MODAL_PARTICLES) {
            end--
            stripped = true
        }
        return Reduction(input.substring(0, end), stripped)
    }

    /** 逐字简繁 / 异体归一；字母数字汉字原样保留，其余符号记入 unmapped。 */
    private fun convertChars(input: String): Conversion {
        val out = StringBuilder()
        val unmapped = mutableListOf<Char>()
        var hit = false
        for (ch in input) {
            val mapped = TRAD_TO_SIMP[ch] ?: VARIANT_TO_STD[ch]
            when {
                mapped != null -> { out.append(mapped); hit = true }
                isLetterDigitOrCjk(ch) -> out.append(ch)
                else -> { out.append(ch); unmapped.add(ch) }
            }
        }
        return Conversion(out.toString(), hit, unmapped)
    }

    private fun isCjk(ch: Char): Boolean = ch in '\u4e00'..'\u9fff'

    private fun isLetterDigitOrCjk(ch: Char): Boolean = ch.isLetterOrDigit() || isCjk(ch)

    private data class Reduction(val text: String, val collapsed: Boolean)

    private data class Conversion(val text: String, val hit: Boolean, val unmapped: List<Char>)
}

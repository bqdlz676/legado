package io.legado.app.core.lang

/**
 * 数字与单位归一纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale`、不读
 * 配置 / 时钟 / 网络 / 资源文件；同输入两次调用逐字段一致，结论按扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕逐码点扫描整段文本，把三类数字写法归为阿拉伯整数：
 * ① 中文数量词：个位数字 零〇一二两三四五六七八九（含大写壹…玖）与十 / 百 / 千 / 万 / 亿
 * 进位组合逐级求和；② 全角数字 ０-９ 转半角数值；③ 罗马数字 I / V / X / L / C / D / M
 * （含 IV、IX 等合法减位写法）转阿拉伯整数。尾随单位按封闭别名表归到 [UnitKey] 标准键；
 * 未识别单位原样保留，不剥离、不换算。
 *
 * 〔六类边界，全部落 sealed 分支，禁 `null` / 默认值兜底 / 静默降级〕
 * 1. 输入为空 → [NumberUnitRejectReason.EMPTY_INPUT]；
 * 2. 输入超长（> [NumberUnitLimits.MAX_INPUT_LENGTH]）→ [NumberUnitRejectReason.OVERLONG]；
 * 3. 非数字文本透传：未命中字符原样追加并计入 [NumberUnitState.Normalized.preservedCount]；
 * 4. 中文数量词组合非法（如「一万亿亿」倍率字相邻）→ [NumberUnitRejectReason.ILLEGAL_NUMERAL]；
 * 5. 罗马数字超范围（> [NumberUnitLimits.ROMAN_MAX]）→ [NumberUnitRejectReason.ROMAN_OUT_OF_RANGE]；
 * 6. 单位未识别 → 片段落 [UnitResolution.Unrecognized] 确定序分支，不猜单位键。
 *
 * 〔规格锚点〕输入长度上限锚 [TextNormalizer.kt:59] 的 2_000_000；数值上限与罗马上限规格
 * 无条文，属兜底口径，理由见 [NumberUnitLimits.MAX_VALUE] / [NumberUnitLimits.ROMAN_MAX]。
 *
 * 〔分工口径〕本件只做数字与单位归一：不管标点全半宽（归 [PunctWidthNormalizer]）、不管空白
 * 折叠（归 [TextNormalizer]）、不管繁简异体字形（归 [VariantGlyphNormalizer]）、不管拉丁连字
 * 折叠（归 [LigatureFoldMapper]）；章节序号层级识别归 `core/compute/ChapterNumbering.kt`，
 * 气泡数量 + 单位跨度识别归 `core/bubble/QuantityRecognizer.kt`。
 */
object NumberUnitNormalizer {

    // ---- 集中阈值：魔法数只在此处出现一次，调用方与测试都回源这里 ----

    /** 个位数字符 → 十进制值：「两」按口语二归 2，「零 / 〇」归 0；大写壹…玖同值收录。 */
    private val CN_DIGIT: Map<Char, Int> = mapOf(
        '零' to 0, '〇' to 0,
        '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5,
        '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        '壹' to 1, '贰' to 2, '叁' to 3, '肆' to 4, '伍' to 5,
        '陆' to 6, '柒' to 7, '捌' to 8, '玖' to 9,
    )

    /** 中文进位数位档位：十 / 百 / 千 / 万 / 亿 及对应大写写法。 */
    private enum class ChinesePlace { UNIT, TEN, HUNDRED, THOUSAND, TEN_THOUSAND, HUNDRED_MILLION }

    /** 进位字符 → 数位档位与倍率；与个位表分开，扫描时按上一字令牌类型判结构非法。 */
    private val CN_MULTIPLIER: Map<Char, Pair<ChinesePlace, Long>> = mapOf(
        '十' to (ChinesePlace.TEN to 10L),
        '拾' to (ChinesePlace.TEN to 10L),
        '百' to (ChinesePlace.HUNDRED to 100L),
        '佰' to (ChinesePlace.HUNDRED to 100L),
        '千' to (ChinesePlace.THOUSAND to 1_000L),
        '仟' to (ChinesePlace.THOUSAND to 1_000L),
        '万' to (ChinesePlace.TEN_THOUSAND to 10_000L),
        '萬' to (ChinesePlace.TEN_THOUSAND to 10_000L),
        '亿' to (ChinesePlace.HUNDRED_MILLION to 100_000_000L),
        '億' to (ChinesePlace.HUNDRED_MILLION to 100_000_000L),
    )

    /** 罗马数字字符位值；减位写法由解析器按后值大于前值处理，合法减位对见 [LEGAL_SUBTRACTIVE]。 */
    private val ROMAN_DIGITS: Map<Char, Int> = mapOf(
        'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1_000,
    )

    /** 合法减位对：小值在大值左侧只允许这六组；其余「小前大」组合判罗马写法非法。 */
    private val LEGAL_SUBTRACTIVE: Set<String> = setOf("IV", "IX", "XL", "XC", "CD", "CM")

    /** 单位别名条目：后缀 → 标准单位键与标准写法；匹配按后缀长度降序最长命中。 */
    private data class UnitAlias(val suffix: String, val key: UnitKey, val canonical: String)

    /** 封闭单位别名表：新增单位只改本表一处；表外后缀落 [UnitResolution.Unrecognized]。 */
    private val UNIT_ALIASES: List<UnitAlias> = listOf(
        UnitAlias("千米", UnitKey.KILOMETER, "公里"),
        UnitAlias("公里", UnitKey.KILOMETER, "公里"),
        UnitAlias("千克", UnitKey.KILOGRAM, "公斤"),
        UnitAlias("公斤", UnitKey.KILOGRAM, "公斤"),
        UnitAlias("厘米", UnitKey.CENTIMETER, "厘米"),
        UnitAlias("cm", UnitKey.CENTIMETER, "厘米"),
        UnitAlias("米", UnitKey.METER, "米"),
        UnitAlias("%", UnitKey.PERCENT, "%"),
        UnitAlias("％", UnitKey.PERCENT, "%"),
    )

    /**
     * 归一主入口：纯函数；扫描整段文本，把命中的数字片段替换为阿拉伯数字，单位原字与其余
     * 文本原样保留。
     *
     * @param raw 待归一原文；空串落 [NumberUnitRejectReason.EMPTY_INPUT]，超上限落
     *   [NumberUnitRejectReason.OVERLONG]；任一片段组合非法落
     *   [NumberUnitRejectReason.ILLEGAL_NUMERAL]，数值超上限落
     *   [NumberUnitRejectReason.VALUE_EXCEEDED]，罗马写法非法落
     *   [NumberUnitRejectReason.ROMAN_MALFORMED]，罗马超范围落
     *   [NumberUnitRejectReason.ROMAN_OUT_OF_RANGE]；无数字命中落 [NumberUnitState.NoMatch]。
     */
    fun normalize(raw: String): NumberUnitState {
        val events = mutableListOf<NumberUnitEvent>()

        if (raw.isEmpty()) {
            val detail = "文本为空，无可归一对象，拒绝归一"
            events.add(NumberUnitEvent.Rejected(NumberUnitRejectReason.EMPTY_INPUT, detail))
            return NumberUnitState.Rejected(raw, NumberUnitRejectReason.EMPTY_INPUT, detail, events.toList())
        }
        if (raw.length > NumberUnitLimits.MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 ${NumberUnitLimits.MAX_INPUT_LENGTH}，拒绝归一"
            events.add(NumberUnitEvent.Rejected(NumberUnitRejectReason.OVERLONG, detail))
            return NumberUnitState.Rejected(raw, NumberUnitRejectReason.OVERLONG, detail, events.toList())
        }

        val fragments = mutableListOf<NumberUnitFragment>()
        val out = StringBuilder(raw.length)
        var preservedCount = 0
        var index = 0

        while (index < raw.length) {
            when (val hit = recognize(raw, index)) {
                is ScanMiss -> {
                    out.append(raw[index])
                    preservedCount++
                    index++
                }
                is ScanReject -> {
                    events.add(NumberUnitEvent.Rejected(hit.reason, hit.detail))
                    return NumberUnitState.Rejected(raw, hit.reason, hit.detail, events.toList())
                }
                is ScanHit -> {
                    val fragment = hit.fragment
                    fragments.add(fragment)
                    val revised = fragment.value.toString()
                    events.add(NumberUnitEvent.Normalized(fragment, revised))
                    out.append(revised)
                    if (fragment.unit is UnitResolution.Resolved ||
                        (fragment.unit as UnitResolution.Unrecognized).raw.isNotEmpty()
                    ) {
                        out.append(unitRaw(fragment.unit))
                    }
                    index = fragment.endExclusive
                }
            }
        }

        if (fragments.isEmpty()) {
            return NumberUnitState.NoMatch(out.toString(), preservedCount, events.toList())
        }
        return NumberUnitState.Normalized(
            text = out.toString(),
            fragments = fragments.toList(),
            normalizedCount = fragments.size,
            preservedCount = preservedCount,
            events = events.toList(),
        )
    }

    /** 取单位原字：已识别取 [UnitResolution.Resolved.raw]，未识别取其候选原字；无候选为空串。 */
    private fun unitRaw(unit: UnitResolution): String = when (unit) {
        is UnitResolution.Resolved -> unit.raw
        is UnitResolution.Unrecognized -> unit.raw
    }

    /** 起点识别结果封闭集：未命中 / 命中片段 / 拒绝；与对外三态一一承接。 */
    private sealed interface ScanOutcome

    /** 未命中：当前字符不属于任何本件支持的数字写法，原样透传。 */
    private data object ScanMiss : ScanOutcome

    /** 命中片段：[fragment] 为记录；成品替换串由片段值生成。 */
    private data class ScanHit(val fragment: NumberUnitFragment) : ScanOutcome

    /** 拒绝：[reason] 为枚举原因，[detail] 为人话说明。 */
    private data class ScanReject(val reason: NumberUnitRejectReason, val detail: String) : ScanOutcome

    /** 在 [start] 处尝试识别数字片段；识别顺序固定：中文数量词 → 罗马数字 → 阿拉伯数字。 */
    private fun recognize(raw: String, start: Int): ScanOutcome {
        val ch = raw[start]
        if (ch in CN_DIGIT || ch in CN_MULTIPLIER) {
            return recognizeChinese(raw, start)
        }
        if (ch in ROMAN_DIGITS) {
            return recognizeRoman(raw, start)
        }
        if (isArabicDigit(ch)) {
            return recognizeArabic(raw, start)
        }
        return ScanMiss
    }

    /** 中文数量词片段：连续个位 / 进位字吃到首个非数字字符，进位求和后挂尾随单位。 */
    private fun recognizeChinese(raw: String, start: Int): ScanOutcome {
        var end = start
        while (end < raw.length) {
            // 进位字若起头一个已登记单位别名（如「千米」之「千」），归入单位而非倍率。
            if (raw[end] in CN_MULTIPLIER && aliasSuffixAt(raw, end) != null) break
            if (raw[end] in CN_DIGIT || raw[end] in CN_MULTIPLIER) end++ else break
        }
        val parsed = parseChinese(raw, start, end)
        return when (parsed) {
            is ChineseParse.Illegal -> ScanReject(
                NumberUnitRejectReason.ILLEGAL_NUMERAL,
                "片段「${raw.substring(start, end)}」组合非法（${parsed.reason}），拒绝归一",
            )
            is ChineseParse.OutOfRange -> ScanReject(
                NumberUnitRejectReason.VALUE_EXCEEDED,
                "片段「${raw.substring(start, end)}」求值 ${parsed.value} 达到或超过 " +
                    "${NumberUnitLimits.MAX_VALUE}，超出承诺量级，拒绝归一",
            )
            is ChineseParse.Ok -> attachUnit(
                raw = raw, start = start, endExclusive = end,
                original = raw.substring(start, end), value = parsed.value,
                kind = NumberUnitKind.CHINESE_NUMERAL,
            )
        }
    }

    /**
     * 中文片段进位求和（内部口径，供同包单测直达）：个 / 十 / 百 / 千 段内累加，万段并入
     * 万位，亿位把当前累计并入亿位；倍率字相邻判结构非法；位值超上限判出界。
     */
    internal fun parseChinese(raw: String, start: Int, end: Int): ChineseParse {
        var total = 0L
        var section = 0L
        var digit = 0L
        var prevMultiplier = false
        var prevPlace: ChinesePlace? = null

        for (i in start until end) {
            val ch = raw[i]
            val digitValue = CN_DIGIT[ch]
            if (digitValue != null) {
                digit = digitValue.toLong()
                prevMultiplier = false
                continue
            }
            val mult = CN_MULTIPLIER[ch]
                ?: return ChineseParse.Illegal("非数字字符误入片段")
            // 「万 → 亿」是合法的万亿进位衔接；其余倍率字相邻仍判结构非法。
            if (prevMultiplier &&
                !(prevPlace == ChinesePlace.TEN_THOUSAND && mult.first == ChinesePlace.HUNDRED_MILLION)
            ) {
                return ChineseParse.Illegal("倍率字相邻「${raw.substring(start, end)}」")
            }
            val cur = if (digit > 0) digit else 1L
            when (mult.first) {
                ChinesePlace.TEN, ChinesePlace.HUNDRED, ChinesePlace.THOUSAND -> {
                    section += cur * mult.second
                }
                ChinesePlace.TEN_THOUSAND -> {
                    section = (section + digit) * mult.second
                }
                ChinesePlace.HUNDRED_MILLION -> {
                    total += (section + digit) * mult.second
                    section = 0
                }
                ChinesePlace.UNIT -> Unit
            }
            digit = 0
            prevMultiplier = true
            prevPlace = mult.first
        }

        val value = total + section + digit
        if (value > NumberUnitLimits.MAX_VALUE) {
            return ChineseParse.OutOfRange(value)
        }
        return ChineseParse.Ok(value)
    }

    /** 中文片段解析结果封闭集：成功 / 结构非法 / 超上限；与对外拒绝态一一承接。 */
    internal sealed interface ChineseParse {

        /** 解析成功：[value] 为求和值。 */
        data class Ok(val value: Long) : ChineseParse

        /** 结构非法：[reason] 为人话说明，落 [NumberUnitRejectReason.ILLEGAL_NUMERAL]。 */
        data class Illegal(val reason: String) : ChineseParse

        /** 超上限：[value] 为未截断的求和原值，落 [NumberUnitRejectReason.VALUE_EXCEEDED]。 */
        data class OutOfRange(val value: Long) : ChineseParse
    }

    /** 罗马数字片段：连续罗马字且长度 ≥2，两侧不紧邻其余拉丁字母；合法减位对之外的小前大判非法。 */
    private fun recognizeRoman(raw: String, start: Int): ScanOutcome {
        if (start > 0 && isAsciiLetter(raw[start - 1])) return ScanMiss
        var end = start
        while (end < raw.length && raw[end] in ROMAN_DIGITS) end++
        if (end - start < 2) return ScanMiss
        val text = raw.substring(start, end)
        val value = parseRoman(text)
            ?: return ScanReject(
                NumberUnitRejectReason.ROMAN_MALFORMED,
                "罗马写法「$text」非法（非合法减位对或字集外字符），不按序号解读",
            )
        if (value > NumberUnitLimits.ROMAN_MAX) {
            return ScanReject(
                NumberUnitRejectReason.ROMAN_OUT_OF_RANGE,
                "罗马片段「$text」求值 $value 超过上限 ${NumberUnitLimits.ROMAN_MAX}，超出经典罗马记法",
            )
        }
        return attachUnit(
            raw = raw, start = start, endExclusive = end,
            original = text, value = value.toLong(), kind = NumberUnitKind.ROMAN_NUMERAL,
        )
    }

    /** 罗马串求值：合法减位对按「后值 − 前值」，其余按累加；非法形态返回 null。 */
    internal fun parseRoman(text: String): Int? {
        var total = 0
        var i = 0
        while (i < text.length) {
            val current = ROMAN_DIGITS[text[i]] ?: return null
            if (i + 1 < text.length) {
                val next = ROMAN_DIGITS[text[i + 1]] ?: return null
                if (next > current) {
                    val pair = text.substring(i, i + 2)
                    if (pair !in LEGAL_SUBTRACTIVE) return null
                    total += next - current
                    i += 2
                    continue
                }
            }
            total += current
            i++
        }
        return total
    }

    /** 阿拉伯数字片段：半角 / 全角数字连续串；求值超上限落数值超范围拒绝。 */
    private fun recognizeArabic(raw: String, start: Int): ScanOutcome {
        var end = start
        while (end < raw.length && isArabicDigit(raw[end])) end++
        var value = 0L
        for (i in start until end) {
            value = value * 10 + decodeArabicDigit(raw[i])
            if (value > NumberUnitLimits.MAX_VALUE) {
                return ScanReject(
                    NumberUnitRejectReason.VALUE_EXCEEDED,
                    "阿拉伯片段「${raw.substring(start, end)}」求值超过上限 " +
                        "${NumberUnitLimits.MAX_VALUE}，拒绝归一",
                )
            }
        }
        val kind = if (raw[start].code in 0xFF10..0xFF19) {
            NumberUnitKind.ARABIC_FULLWIDTH
        } else {
            NumberUnitKind.ARABIC_HALFWIDTH
        }
        return attachUnit(
            raw = raw, start = start, endExclusive = end,
            original = raw.substring(start, end), value = value, kind = kind,
        )
    }

    /** 是否为半角或全角阿拉伯数字字符。 */
    private fun isArabicDigit(ch: Char): Boolean = ch in '0'..'9' || ch in '０'..'９'

    /** 单个数字字符转 0..9；半角 / 全角同值，全角偏移 0xFEE0。 */
    private fun decodeArabicDigit(ch: Char): Int = when {
        ch in '0'..'9' -> ch - '0'
        else -> ch - '０'
    }

    /** ASCII 拉丁字母：罗马片段两侧边界判定用，避免把英文词内字母误判成罗马序号。 */
    private fun isAsciiLetter(ch: Char): Boolean = ch.code in 0x41..0x5A || ch.code in 0x61..0x7A

    /** 在 [at] 处最长命中单位别名后缀；未命中返回 null。 */
    private fun aliasSuffixAt(raw: String, at: Int): UnitAlias? = UNIT_ALIASES
        .sortedByDescending { it.suffix.length }
        .firstOrNull { raw.startsWith(it.suffix, at) }

    /** 挂尾随单位：别名表最长命中落 [UnitResolution.Resolved]；否则收集尾随候选落未识别。 */
    private fun attachUnit(
        raw: String,
        start: Int,
        endExclusive: Int,
        original: String,
        value: Long,
        kind: NumberUnitKind,
    ): ScanHit {
        val alias = aliasSuffixAt(raw, endExclusive)
        val resolution: UnitResolution
        var unitEnd = endExclusive
        if (alias != null) {
            resolution = UnitResolution.Resolved(alias.key, alias.canonical, alias.suffix)
            unitEnd = endExclusive + alias.suffix.length
        } else {
            val candidate = trailingUnitCandidate(raw, endExclusive)
            resolution = UnitResolution.Unrecognized(candidate)
            unitEnd = endExclusive + candidate.length
        }
        val fragment = NumberUnitFragment(
            original = original,
            value = value,
            kind = kind,
            unit = resolution,
            startIndex = start,
            endExclusive = unitEnd,
        )
        return ScanHit(fragment)
    }

    /** 尾随单位候选：数字后连续的汉字或 ASCII 字母串；符号类后缀由别名表直接匹配，不进候选。
     *  候选吃到下一个中文数字位即止，避免把后续片段的数词吞进未识别单位。 */
    private fun trailingUnitCandidate(raw: String, at: Int): String {
        var end = at
        while (end < raw.length && (isHan(raw[end]) || isAsciiLetter(raw[end]))) {
            if (raw[end] in CN_DIGIT) break
            end++
        }
        return raw.substring(at, end)
    }

    /** 汉字块：CJK 统一表意文字、扩展 A、兼容表意文字（BMP 主用面）。 */
    private fun isHan(ch: Char): Boolean = when (ch.code) {
        in 0x3400..0x4DBF -> true
        in 0x4E00..0x9FFF -> true
        in 0xF900..0xFAFF -> true
        else -> false
    }
}

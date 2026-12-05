package io.legado.app.core.lang

/**
 * 中文数字归一纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale`、不读
 * 配置 / 时钟 / 网络 / 资源文件；同输入两次调用逐字段一致，结论按扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕把文本中的中文数字（含十 / 百 / 千 / 万进位）逐级进位求和转换为阿拉伯数字：
 * 个位数字 零〇一二两三四五六七八九 与两套大写数字 壹贰叁肆伍陆柒捌玖 均支持；进位字
 * 十拾 / 百佰 / 千仟 / 万萬 按位求和；单字「十」按 10 计；量词与原文其余部分原样保留，
 * 不剥离、不替换、不做单位换算。
 *
 * 〔规格锚点〕支持位数与文本上限在 `docs/落文-规格切片/`、`docs/规格-功能与交互底层-统一.md`
 * 中均无条文命中（已实读 grep「中文数字 / 阿拉伯 / 位数 / 万 / 亿 / 数字归一」），属兜底口径：
 * 文本上限沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
 * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
 * 与正文清洗同一 stage、同量级；支持位数 [MAX_SUPPORTED_DIGITS] 取 5（万级以内，0–99999），
 * 理由：派单口径明确「含十 / 百 / 千 / 万进位」，未承诺亿级；达到十万即超档交上层扩档。
 *
 * 〔分工口径〕数量 + 单位跨度识别与封闭单位表归 `core/bubble/QuantityRecognizer.kt`；
 * 空白 / 空行 / 叠字标点折叠归 [TextNormalizer]；标点全半角归 [PunctWidthNormalizer]；
 * 本件只做中文数字 → 阿拉伯数字的片段归一，不改空白、不改标点宽度、不挂单位表。
 */
object NumeralNormalizer {

    // ---- 集中阈值：魔法数只在此处出现一次，调用方与测试都回源这里 ----

    /** 文本上限：输入字符数超过此值显式拒绝，不截断继续归一（兜底口径，回源 TextNormalizer.kt:59）。 */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /** 支持位数上限：归一个位值达到或超过 10 的此数次方即拒绝；5 即万级以内（0–99999）。 */
    const val MAX_SUPPORTED_DIGITS: Int = 5

    /** 超出支持位数的钳制阈值：位值 ≥ 此值落 [NumeralRejectReason.PLACE_EXCEEDED]。 */
    private val SUPPORTED_LIMIT: Long = 10L.pow(MAX_SUPPORTED_DIGITS)

    /** 个位数字符 → 十进制值：「两」按口语二归 2，「零 / 〇」归 0；大写壹…玖同值收录。 */
    private val CN_DIGIT: Map<Char, Int> = mapOf(
        '零' to 0, '〇' to 0,
        '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5,
        '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        '壹' to 1, '贰' to 2, '叁' to 3, '肆' to 4, '伍' to 5,
        '陆' to 6, '柒' to 7, '捌' to 8, '玖' to 9,
    )

    /** 进位数位档位：十 / 百 / 千 / 万 及对应大写拾 / 佰 / 仟 / 萬。 */
    private data class Multiplier(val place: NumeralPlace, val factor: Long)

    /** 进位字符 → 数位档位与倍率；与个位表分开，扫描时按上一字令牌类型判结构非法。 */
    private val CN_MULTIPLIER: Map<Char, Multiplier> = mapOf(
        '十' to Multiplier(NumeralPlace.TEN, 10),
        '拾' to Multiplier(NumeralPlace.TEN, 10),
        '百' to Multiplier(NumeralPlace.HUNDRED, 100),
        '佰' to Multiplier(NumeralPlace.HUNDRED, 100),
        '千' to Multiplier(NumeralPlace.THOUSAND, 1_000),
        '仟' to Multiplier(NumeralPlace.THOUSAND, 1_000),
        '万' to Multiplier(NumeralPlace.TEN_THOUSAND, 10_000),
        '萬' to Multiplier(NumeralPlace.TEN_THOUSAND, 10_000),
    )

    /**
     * 归一主入口：纯函数；扫描整段文本，把命中的中文数字片段替换为阿拉伯数字，
     * 量词与其余文本原样保留。
     *
     * @param raw 待归一原文；空串落 [NumeralRejectReason.EMPTY_INPUT]，超上限落
     *   [NumeralRejectReason.OVERLONG]；任一片段结构非法落 [NumeralRejectReason.ILLEGAL_STRUCTURE]，
     *   位值超档落 [NumeralRejectReason.PLACE_EXCEEDED]；无中文数字落
     *   [NumeralState.NoConversion]。
     */
    fun normalize(raw: String): NumeralState {
        val events = mutableListOf<NumeralEvent>()

        if (raw.isEmpty()) {
            val detail = "文本为空，无可归一对象，拒绝归一"
            events.add(NumeralEvent.Rejected(NumeralRejectReason.EMPTY_INPUT, detail))
            return NumeralState.Rejected(raw, NumeralRejectReason.EMPTY_INPUT, detail, events.toList())
        }
        if (raw.length > MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 $MAX_INPUT_LENGTH，拒绝归一"
            events.add(NumeralEvent.Rejected(NumeralRejectReason.OVERLONG, detail))
            return NumeralState.Rejected(raw, NumeralRejectReason.OVERLONG, detail, events.toList())
        }

        val fragments = mutableListOf<NumeralFragment>()
        val out = StringBuilder(raw.length)
        var index = 0

        while (index < raw.length) {
            val ch = raw[index]
            if (!isNumeralChar(ch)) {
                out.append(ch)
                index++
                continue
            }

            val end = runEnd(raw, index)
            val parsed = parseRun(raw, index, end)

            when (parsed) {
                is RunResult.Illegal -> {
                    val detail = "片段「${raw.substring(index, end)}」结构非法（${parsed.reason}），拒绝归一"
                    events.add(NumeralEvent.Rejected(NumeralRejectReason.ILLEGAL_STRUCTURE, detail))
                    return NumeralState.Rejected(
                        raw, NumeralRejectReason.ILLEGAL_STRUCTURE, detail, events.toList(),
                    )
                }
                is RunResult.OutOfRange -> {
                    val detail = "片段「${raw.substring(index, end)}」归一值 ${parsed.value} 达到或超过 " +
                        "$SUPPORTED_LIMIT（$MAX_SUPPORTED_DIGITS 位），超出支持位数，拒绝归一"
                    events.add(NumeralEvent.Rejected(NumeralRejectReason.PLACE_EXCEEDED, detail))
                    return NumeralState.Rejected(
                        raw, NumeralRejectReason.PLACE_EXCEEDED, detail, events.toList(),
                    )
                }
                is RunResult.Ok -> {
                    val quantifier = trailingQuantifier(raw, end)
                    val fragment = NumeralFragment(
                        original = raw.substring(index, end),
                        value = parsed.value,
                        quantifier = quantifier,
                        startIndex = index,
                        endExclusive = end,
                        place = parsed.place,
                    )
                    val revised = parsed.value.toString()
                    fragments.add(fragment)
                    events.add(NumeralEvent.Converted(fragment, revised))
                    out.append(revised)
                    index = end
                }
            }
        }

        if (fragments.isEmpty()) {
            return NumeralState.NoConversion(out.toString(), events.toList())
        }

        val maxPlace = fragments.maxBy { it.place.ordinal }.place
        return NumeralState.Converted(
            text = out.toString(),
            fragments = fragments.toList(),
            convertedCount = fragments.size,
            maxPlace = maxPlace,
            events = events.toList(),
        )
    }

    /** 是否为本件支持的中文数字字符（个位数字或进位字）；阿拉伯数字与其余字符不算。 */
    internal fun isNumeralChar(ch: Char): Boolean = ch in CN_DIGIT || ch in CN_MULTIPLIER

    /** 中文数字片段末位下标（不含）：从 [start] 起连续的数字 / 进位字吃到首个非数字字符。 */
    private fun runEnd(raw: String, start: Int): Int {
        var end = start
        while (end < raw.length && isNumeralChar(raw[end])) end++
        return end
    }

    /**
     * 片段进位求和（内部口径，供同包单测直达）：按十百千万逐级进位；单字「十」按 10；
     * 进位字相邻判结构非法；位值超档判出界。
     */
    internal fun parseRun(raw: String, start: Int, end: Int): RunResult {
        var total = 0L
        var section = 0L
        var digit = 0L
        var prevMultiplierPlace: NumeralPlace? = null
        var place = NumeralPlace.UNIT

        for (i in start until end) {
            val ch = raw[i]
            val digitValue = CN_DIGIT[ch]
            if (digitValue != null) {
                digit = digitValue.toLong()
                prevMultiplierPlace = null
                continue
            }
            val mult = CN_MULTIPLIER[ch]
                ?: return RunResult.Illegal("非数字字符误入片段")
            // 相邻进位字仅允许档位向上进位（如「十→万」）；同级或降级相邻判结构非法。
            prevMultiplierPlace?.let { prev ->
                if (mult.place.ordinal <= prev.ordinal) {
                    return RunResult.Illegal("进位字相邻「${raw.substring(start, end)}」")
                }
            }
            val cur = if (digit > 0) digit else 1L
            when (mult.place) {
                NumeralPlace.TEN, NumeralPlace.HUNDRED, NumeralPlace.THOUSAND -> {
                    section += cur * mult.factor
                }
                NumeralPlace.TEN_THOUSAND -> {
                    // 万位进位：并入低区段与紧邻个位；不在此默认补 1（低区段已含「十」等进位）。
                    total += (section + digit) * mult.factor
                    section = 0
                }
                NumeralPlace.UNIT -> Unit
            }
            if (mult.place.ordinal > place.ordinal) place = mult.place
            digit = 0
            prevMultiplierPlace = mult.place
        }

        val value = total + section + digit
        if (value >= SUPPORTED_LIMIT || value > Int.MAX_VALUE) {
            return RunResult.OutOfRange(value)
        }
        return RunResult.Ok(value.toInt(), place)
    }

    /** 片段后紧邻量词：仅当下一字符是汉字且不在数字字符集内时记为单字量词，否则为空串。 */
    private fun trailingQuantifier(raw: String, end: Int): String {
        if (end >= raw.length) return ""
        val ch = raw[end]
        if (isNumeralChar(ch) || !isHan(ch)) return ""
        return ch.toString()
    }

    /** 汉字块：CJK 统一表意文字、扩展 A、兼容表意文字（BMP 主用面）。 */
    private fun isHan(ch: Char): Boolean = when (ch.code) {
        in 0x3400..0x4DBF -> true
        in 0x4E00..0x9FFF -> true
        in 0xF900..0xFAFF -> true
        else -> false
    }

    /** 片段解析结果封闭集：成功 / 结构非法 / 超出支持位数；与对外三态一一承接。 */
    internal sealed interface RunResult {

        /** 解析成功：[value] 为求和值，[place] 为最高数位。 */
        data class Ok(val value: Int, val place: NumeralPlace) : RunResult

        /** 结构非法：[reason] 为人话说明，落 [NumeralRejectReason.ILLEGAL_STRUCTURE]。 */
        data class Illegal(val reason: String) : RunResult

        /** 超出支持位数：[value] 为未截断的求和原值，落 [NumeralRejectReason.PLACE_EXCEEDED]。 */
        data class OutOfRange(val value: Long) : RunResult
    }

    /** Long 乘方：仅用于本件阈值 10^n，n 固定为小整数，不引入数学库。 */
    private fun Long.pow(n: Int): Long {
        var result = 1L
        repeat(n) { result *= this }
        return result
    }
}

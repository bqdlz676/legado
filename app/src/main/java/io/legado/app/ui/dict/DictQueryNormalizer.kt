package io.legado.app.ui.dict

/**
 * 查词输入归一与候选键生成纯函数归一器（无状态、无平台依赖；同输入两次调用结论逐字段一致）。
 *
 * 为什么存在：把 [DictQueryState] 三态的裁决规则从 ViewModel / reducer 抽成可单测的纯函数：
 * 不联网、不读系统时钟、不就地改入参；归一结果幂等（再归一一次结论不变），键序列左到右确定序，
 * 不依赖 hash 序。
 *
 * 〔归一管线，顺序固定便于回源〕
 * 1. 控制字符闸：U+0000–U+001F 中除水平制表 / 换行 / 回车（已并入空白折叠）外的控制码，
 *    命中即拒，带首个违规码点；不剥除后放行。
 * 2. 去零宽：U+200B / U+200C / U+200D / U+FEFF 整段剔除（口径同 help/person/NameVariantKey）。
 * 3. 全角折叠：全角字母 / 数字 / 全角空格转半角；其余字符原样保留。
 * 4. 大小写折叠：统一转小写。
 * 5. 空白收口：去首尾空白，内部连续空白压成单个空格。
 * 6. 空词面 → [DictQueryState.Cleared]；超 [DictQueryLimits.MAX_QUERY_LENGTH] →
 *    [DictQueryState.Rejected]；其余生成候选键序列落 [DictQueryState.Normalized]。
 *
 * 〔分工边界〕本件只做查词输入层的表层归一；不做繁简 / 异体裁决（归 core.lang 检索层），
 * 不做候选合并 / 排序（归 core/dict），不接缓存键（缓存键归 DictCachePolicy 私有 helper）。
 */
object DictQueryNormalizer {

    /**
     * 归一主入口：纯函数，把原始输入裁决成 [DictQueryState] 三态之一；不修改入参字符串。
     *
     * @param raw 用户原始输入
     * @return [DictQueryState.Normalized] / [DictQueryState.Cleared] / [DictQueryState.Rejected]
     */
    fun normalize(raw: String): DictQueryState {
        val controlCodepoint = firstControlCodepoint(raw)
        if (controlCodepoint != null) {
            return DictQueryState.Rejected(
                raw = raw,
                reason = DictQueryRejectReason.CONTROL_CHAR,
                detail = "含控制字符 U+${controlCodepoint.toString(16).uppercase().padStart(4, '0')}，" +
                    "已拒绝；不剥除后放行",
                offendingCodepoint = controlCodepoint,
                rawLength = raw.length,
            )
        }

        val folded = buildString(raw.length) {
            raw.forEach { ch -> append(halfWidth(ch) ?: ch) }
        }
        val stripped = folded.filter { it !in ZERO_WIDTH }
        val normalized = stripped.trim().replace(WHITESPACE_RUN, " ").lowercase()

        if (normalized.isEmpty()) {
            return DictQueryState.Cleared(raw = raw)
        }
        if (normalized.length > DictQueryLimits.MAX_QUERY_LENGTH) {
            return DictQueryState.Rejected(
                raw = raw,
                reason = DictQueryRejectReason.TOO_LONG,
                detail = "归一后 ${normalized.length} 字符，超上限 " +
                    "${DictQueryLimits.MAX_QUERY_LENGTH}；不静默截断",
                offendingCodepoint = null,
                rawLength = raw.length,
            )
        }
        return DictQueryState.Normalized(
            raw = raw,
            normalized = normalized,
            keys = buildKeys(normalized),
        )
    }

    /**
     * 候选键序列：整串为第一键，其后按空白切出的实义词根依次补入；首现去重，左到右确定序，
     * 不依赖 hash 序。单词词面的键序列长度恒为 1。
     */
    private fun buildKeys(normalized: String): List<String> {
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        val keys = linkedSetOf(normalized)
        tokens.forEach { keys += it }
        return keys.toList()
    }

    /** 首个违规控制字符码点；无违规返回 `null`。HT / LF / CR 属空白，交由空白折叠处理，不在此拒。 */
    private fun firstControlCodepoint(raw: String): Int? {
        raw.forEach { ch ->
            val code = ch.code
            if (code in CONTROL_RANGE && code != HT && code != LF && code != CR) {
                return code
            }
        }
        return null
    }

    /** 全角折叠：全角空格 → 普通空格；全角数字 / 字母区减固定偏移退半角；其余原样返回 `null`。 */
    private fun halfWidth(ch: Char): Char? {
        val code = ch.code
        return when (code) {
            0x3000 -> ' '
            in 0xFF10..0xFF19, in 0xFF21..0xFF3A, in 0xFF41..0xFF5A -> Char(code - 0xFEE0)
            else -> null
        }
    }

    /** 零宽字符集：零宽空格 / 零宽非断字 / 零宽连字 / BOM；口径同 help/person/NameVariantKey。 */
    private val ZERO_WIDTH: Set<Char> = setOf('\u200B', '\u200C', '\u200D', '\uFEFF')

    /** 连续空白折叠正则：与同包既有归一口径一致，压成单个空格。 */
    private val WHITESPACE_RUN = Regex("\\s+")

    /** 控制字符区间 U+0000–U+001F；剔除项 [HT] / [LF] / [CR] 走空白折叠。 */
    private val CONTROL_RANGE: IntRange = 0x00..0x1F

    /** 水平制表符（空白，不拒）。 */
    private const val HT: Int = 0x09

    /** 换行符（空白，不拒）。 */
    private const val LF: Int = 0x0A

    /** 回车符（空白，不拒）。 */
    private const val CR: Int = 0x0D
}

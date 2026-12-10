package io.legado.app.core.a2.text2

/**
 * 一段去非法码点后的结果：保留文本与跳过的非法码点数。
 *
 * 为什么跳过计数随结果带出：规范化要留痕——上层能回查跳了多少脏码点，不能把
 * 非法字符静默吞掉而不留账。
 *
 * @param kept 保留下来的合法文本
 * @param skipped 被跳过的非法码点数（孤立代理项、控制字符等）
 */
data class FoldedSegment(
    val kept: String,
    val skipped: Int,
)

/**
 * 折叠与归一辅助件（第二支路）：空白折叠、全角转半角、标点归一、非法码点剔除。
 *
 * 为什么字符变换独立成件：核心件只串流水线并记账，单条变换规则单独维护；调映射
 * 表时只动本件，不必改截断与三态裁决流程。
 */
object WhitespaceFolder {

    /** 视为空白的字符集合：半角空格、制表、换行、回车与表意空格。 */
    private val WHITESPACE = setOf(' ', '\t', '\n', '\r', '\u3000')

    /** 允许保留的控制字符：换行、制表、回车；其余控制字符按非法剔除。 */
    private val KEEP_CONTROL = setOf('\n', '\t', '\r')

    /** 全角 ASCII 段起始码位：U+FF01 对应半角 !，偏移 0xFEE0 还原。 */
    private const val FULLWIDTH_BASE: Int = 0xFF01

    /** 全角 ASCII 段结束码位：U+FF5E 对应半角 ~。 */
    private const val FULLWIDTH_END: Int = 0xFF5E

    /**
     * 折叠空白：连续空白压成单个半角空格，首尾空白去除。
     *
     * 为什么按字符扫描而不是正则：口径在一处可单测，避免不同调用方换正则切出
     * 不同的空白集合；表意空格也纳入折叠。
     */
    fun foldSpaces(raw: String): String {
        val out = StringBuilder(raw.length)
        var pendingSpace = false
        raw.forEach { c ->
            if (c in WHITESPACE) {
                pendingSpace = true
            } else {
                if (pendingSpace && out.isNotEmpty()) out.append(' ')
                pendingSpace = false
                out.append(c)
            }
        }
        return out.toString()
    }

    /**
     * 全角转半角：U+FF01..U+FF5E 减 0xFEE0 还原为 ASCII；表意空格转半角空格。
     * 其余字符原样保留，不猜测近似字形。
     */
    fun fullWidthToHalf(raw: String): String {
        val out = StringBuilder(raw.length)
        raw.forEach { c ->
            when {
                c.code in FULLWIDTH_BASE..FULLWIDTH_END ->
                    out.append(Char(c.code - 0xFEE0))
                c == '\u3000' -> out.append(' ')
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    /**
     * 标点归一：中文全角标点映射到半角对应符；引号统一为直双引号。
     *
     * 为什么引号也归一：排版排序与去重要按同一标点口径，弯引号与直引号混用会
     * 把同一句切成两条；不在本表的标点原样保留。
     */
    fun normalizePunctuation(raw: String): String {
        val out = StringBuilder(raw.length)
        raw.forEach { c ->
            val mapped = when (c) {
                '，' -> ','
                '。' -> '.'
                '！' -> '!'
                '？' -> '?'
                '；' -> ';'
                '：' -> ':'
                '“', '”' -> '"'
                '（' -> '('
                '）' -> ')'
                '、' -> ','
                else -> c
            }
            out.append(mapped)
        }
        return out.toString()
    }

    /**
     * 剔除非法码点：孤立高/低代理项、保留白名单以外的控制字符；返回保留文本与计数。
     *
     * 为什么成对代理项要成对看：单独一个高代理或低代理拼不出字符，属于脏码点；
     * 成对出现的代理项是合法增补字符，必须保留。
     */
    fun stripIllegal(raw: String): FoldedSegment {
        val out = StringBuilder(raw.length)
        var skipped = 0
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c.isHighSurrogate() -> {
                    if (i + 1 < raw.length && raw[i + 1].isLowSurrogate()) {
                        out.append(c).append(raw[i + 1])
                        i += 2
                    } else {
                        skipped++
                        i++
                    }
                }
                c.isLowSurrogate() -> {
                    skipped++
                    i++
                }
                c.code < 0x20 || c.code == 0x7F -> {
                    if (c !in KEEP_CONTROL) skipped++ else out.append(c)
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return FoldedSegment(out.toString(), skipped)
    }
}

/** Char 扩展：是否高代理项；抽成本文件私有判断，避免散落码位常量。 */
private fun Char.isHighSurrogate(): Boolean = code in 0xD800..0xDBFF

/** Char 扩展：是否低代理项。 */
private fun Char.isLowSurrogate(): Boolean = code in 0xDC00..0xDFFF

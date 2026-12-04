package io.legado.app.core.a2.caption2

/**
 * 一条图注条目：图号、编号前缀与注文分离保留，原始文本留痕对账。
 *
 * 为什么图号与注文拆成字段：排版层要按图号排序、按前缀分组、把注文折行；混在一个
 * 字符串里每次都要重新切，口径散到外层就会出现同号不同切法。
 *
 * @param seqNo 图号序号；未识别到编号时取编排兜底号，[numbered] 为 false
 * @param prefix 编号前缀（如「图」「Figure」）；无前缀为空串
 * @param note 剥离编号后的注文原文（去首尾空白）
 * @param raw 原始注文，留痕对账用，不参与排序
 * @param numbered 是否从原文识别出真实编号；false 表示编号来自兜底
 */
data class CaptionEntry(
    val seqNo: Int,
    val prefix: String,
    val note: String,
    val raw: String,
    val numbered: Boolean,
)

/**
 * 图注编排封闭三态：assumed（编号序列按口径排定）/ clamped（起点或脏注被夹取）/
 * invalid（空输入等显式失败态，带兜底条目表）。
 *
 * 为什么三态穷尽：非法输入必须显式落 Invalid 并给兜底表，禁止 null 兜底、禁止抛异常；
 * 上层 when 穷尽分支，漏分支编译期可见。
 */
sealed interface CaptionOutcome {

    /** 编排完成：条目按入参次序排定，编号连续。 */
    data class Assumed(
        val entries: List<CaptionEntry>,
    ) : CaptionOutcome

    /** 越界或脏注被夹取：条目仍给出，夹取事实与原因外露。 */
    data class Clamped(
        val entries: List<CaptionEntry>,
        val reason: String,
    ) : CaptionOutcome

    /** 非法输入：原因加兜底条目表（空表），调用方走空版排版路径。 */
    data class Invalid(
        val reason: String,
        val fallbackEntries: List<CaptionEntry>,
    ) : CaptionOutcome
}

/**
 * 图注排版核心件：注文与图号分离、编号序列排布；纯函数，不读时钟、不取 IO。
 *
 * 为什么分离与排布收口在一处：先切编号再连号，两条规则共享同一份前缀与序号口径；
 * 拆开两层会出现「切出来的号与编排号对不上」的错位。
 */
object CaptionPlanner {

    /** 编号前缀与数字之间常见的分隔字符：点号、冒号、空格。 */
    private val SEPARATORS = charArrayOf('.', ':', ' ', '：', '-', '—')

    /**
     * 编排入口：一批注文按起点号连续编号，逐条分离图号与注文。
     *
     * 分支顺序：空输入 → Invalid 空兜底表；起点号非正 → Clamped 夹到 1；逐条切分，
     * 含空注时整条落 Clamped 留痕，条目仍保留。
     */
    fun arrange(notes: List<String>, startNo: Int, prefix: String): CaptionOutcome {
        if (notes.isEmpty()) {
            return CaptionOutcome.Invalid(
                reason = "注文序列为空：共 0 条，不进入编号编排。",
                fallbackEntries = emptyList(),
            )
        }

        val clamped = mutableListOf<String>()
        val effectiveStart = if (startNo > 0) startNo else 1
        if (startNo <= 0) clamped += "起点号 $startNo 非正，夹到 1。"

        val entries = notes.mapIndexed { index, raw ->
            val fallbackNo = effectiveStart + index
            val entry = split(raw, fallbackNo)
            if (entry.note.isEmpty()) clamped += "第 ${index + 1} 条注文为空，保留空条目待补文本。"
            entry.copy(prefix = entry.prefix.ifBlank { prefix })
        }

        return if (clamped.isEmpty()) {
            CaptionOutcome.Assumed(entries)
        } else {
            CaptionOutcome.Clamped(entries, clamped.joinToString("；"))
        }
    }

    /**
     * 单条切分：识别开头前缀与数字编号，其余作为注文；识别不到编号用兜底号并标 numbered=false。
     *
     * 为什么不引正则：前缀可能是中文单字也可能是英文词，手动扫首段非数字 + 数字段，
     * 口径在一处，避免各调用方换正则切出不同结果。
     */
    fun split(raw: String, fallbackNo: Int): CaptionEntry {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return CaptionEntry(fallbackNo, "", "", raw, numbered = false)
        }

        var cursor = 0
        while (cursor < trimmed.length && !trimmed[cursor].isDigit()) cursor++
        val prefixRaw = trimmed.substring(0, cursor)
        val prefix = prefixRaw.trimEnd(*SEPARATORS)

        val digitsStart = cursor
        while (cursor < trimmed.length && trimmed[cursor].isDigit()) cursor++
        val numberText = trimmed.substring(digitsStart, cursor)

        if (numberText.isEmpty()) {
            return CaptionEntry(
                seqNo = fallbackNo,
                prefix = prefix,
                note = trimmed,
                raw = raw,
                numbered = false,
            )
        }

        val seqNo = numberText.toIntOrNull() ?: fallbackNo
        val note = trimmed.substring(cursor).trimStart(*SEPARATORS)
        return CaptionEntry(
            seqNo = seqNo,
            prefix = prefix,
            note = note,
            raw = raw,
            numbered = true,
        )
    }
}

package io.legado.app.core.quote

import io.legado.app.core.quote.FootnoteRejectReason.EMPTY_KEY
import io.legado.app.core.quote.FootnoteRejectReason.KEY_TOO_LONG
import io.legado.app.core.quote.FootnoteRejectReason.NUMBER_OVERFLOW

/**
 * 引文脚注编号纯函数内核：归一化引文键后查重，同键复用编号并累加次数，不同键从 1 递增
 * 分配新编号；删除条目只退役编号、不回收编号，上限 [MAX_FOOTNOTE_NUMBER] 截断，空键 /
 * 超长键 / 溢出各走封闭 sealed 分支。
 *
 * 为什么存在：同一引文在正文多处被引用时，脚注表只应出现一条、编号复用；编号一旦随删除
 * 重排，正文里已写下的上标就会错位指向别的条目。本件把「合并 / 递增 / 退役不复用 /
 * 截断」规则封进纯 JVM 状态机，不读平台类型、不起线程、不写文件系统，接线层只消费快照
 * [snapshot] 与每次推进的 [FootnoteState]。
 *
 * 〔归一口径〕查重键依次：全角数字 / 字母归半角（偏移与 `core/lang/TextNormalizer`
 * `FULLWIDTH_DIGIT_LETTER` 规则同表）→ 剔除全部空白（半角空格 / 制表 / 换行 / 回车 /
 * 全角空格 / 不换行空格）→ 小写折叠；归一后为空即空键，长度超 [MAX_FOOTNOTE_KEY_LENGTH]
 * 即超长。摘要不参与查重，首登写入后重复引用不覆盖。
 *
 * 〔编号口径〕
 * - 新键编号从 1 起递增，禁跳号；计数器 [nextNumber] 只增不退。
 * - 删除条目后其余在册编号原样保留；退役号不回填，后续新键接在最大编号之后。
 * - 在册条目达 [MAX_FOOTNOTE_NUMBER] 后，新键落 [FootnoteState.Capped]；防御分支
 *   [FootnoteRejectReason.NUMBER_OVERFLOW] 守住待分配编号越上限的兜底情形。
 * - 校验顺序固定：空键 → 超长 → 同键合并 → 上限截断 → 溢出防御 → 分配编号；首个失败即
 *   返回，保证同输入两次推进走同一分支、结果确定。
 */
class QuoteFootnoteIndexer private constructor(
    /** 归一键 → 条目；插入顺序留底，对外快照按编号重排。 */
    private val registry: LinkedHashMap<String, QuoteFootnoteEntry>,
    /** 下一个待分配编号；删除不回退，退役编号不复用。 */
    private var nextNumber: Int,
) {

    /** 空构造：新编号器，在册零条，下一编号为 1。 */
    constructor() : this(LinkedHashMap(), FIRST_NUMBER)

    /** 当前在册条目数。 */
    val size: Int get() = registry.size

    /** 当前在册最大编号；空表返回 0。 */
    val maxNumber: Int get() = registry.values.maxOfOrNull { it.number } ?: 0

    /**
     * 登记一条引文：归一查重后命中既有键则复用编号累加次数，未命中则分配新编号。
     *
     * @param key 引文键；空白 / 超长 / 满册各有封闭分支
     * @param excerptSummary 原文片段摘要；首登写入，同键再次登记不覆盖
     * @return 本次推进的封闭状态：已编号 / 重复合并 / 上限截断 / 拒绝
     */
    fun register(key: String, excerptSummary: String): FootnoteState {
        val normalized = normalizeKey(key)
        if (normalized.isEmpty()) {
            return FootnoteState.Rejected(
                reasonCode = EMPTY_KEY,
                reason = "引文键为空或纯空白；须上层补有效引文片段后再登记",
            )
        }
        if (normalized.length > MAX_FOOTNOTE_KEY_LENGTH) {
            return FootnoteState.Rejected(
                reasonCode = KEY_TOO_LONG,
                reason = "归一引文键 ${normalized.length} 码元超过上限 $MAX_FOOTNOTE_KEY_LENGTH；" +
                    "整键拒绝，不做前缀截断",
            )
        }

        registry[normalized]?.let { existing ->
            val merged = existing.copy(referenceCount = existing.referenceCount + 1)
            registry[normalized] = merged
            return FootnoteState.Merged(
                entry = merged,
                existingNumber = existing.number,
                newCount = merged.referenceCount,
            )
        }

        if (registry.size >= MAX_FOOTNOTE_NUMBER) {
            return FootnoteState.Capped(
                limit = MAX_FOOTNOTE_NUMBER,
                rejectedKey = key,
                currentCount = registry.size,
            )
        }
        if (nextNumber > MAX_FOOTNOTE_NUMBER) {
            return FootnoteState.Rejected(
                reasonCode = NUMBER_OVERFLOW,
                reason = "待分配编号 $nextNumber 超过上限 $MAX_FOOTNOTE_NUMBER；" +
                    "须上层拆章或精简引文",
            )
        }

        val entry = QuoteFootnoteEntry(
            number = nextNumber,
            normalizedKey = normalized,
            excerptSummary = excerptSummary,
            referenceCount = 1,
        )
        registry[normalized] = entry
        nextNumber += 1
        return FootnoteState.Numbered(entry = entry, maxNumber = entry.number)
    }

    /**
     * 删除一条引文：按归一后键退役编号；键未命中则登记表不变。退役编号不回填、不复用。
     *
     * @param key 引文键；归一后与在册条目比对
     * @return 已退役（带退役编号）或未命中
     */
    fun remove(key: String): FootnoteRemoval {
        val normalized = normalizeKey(key)
        if (normalized.isEmpty()) {
            return FootnoteRemoval.NotFound(key)
        }
        val existing = registry.remove(normalized) ?: return FootnoteRemoval.NotFound(key)
        return FootnoteRemoval.Removed(number = existing.number)
    }

    /**
     * 在册条目快照：按编号升序稳定输出，返回新表副本，外部改动不回写登记表。
     *
     * @return 条目序列；空表返回空表，不补默认条目
     */
    fun snapshot(): List<QuoteFootnoteEntry> =
        registry.values.sortedBy { it.number }.toList()

    /** 按 [FootnoteEvent.Add] 推进；事件口径与 [register] 一致。 */
    fun addEvent(event: FootnoteEvent.Add): FootnoteState =
        register(event.key, event.excerptSummary)

    /** 按 [FootnoteEvent.Remove] 推进；事件口径与 [remove] 一致。 */
    fun removeEvent(event: FootnoteEvent.Remove): FootnoteRemoval = remove(event.key)

    /**
     * 引文键归一：全角数字 / 字母归半角 → 剔除空白 → 小写折叠；纯函数，同输入逐字一致。
     */
    private fun normalizeKey(raw: String): String {
        val halfWidth = buildString(raw.length) {
            raw.forEach { ch -> append(halfWidthChar(ch) ?: ch) }
        }
        return halfWidth.filterNot { it in WHITESPACE_CHARS }.lowercase()
    }

    /** 全角字符到半角映射：数字 ０-９、大写 Ａ-Ｚ、小写 ａ-ｚ 各减固定偏移；其余原样返回。 */
    private fun halfWidthChar(ch: Char): Char? {
        val code = ch.toInt()
        val target = when (code) {
            in 0xFF10..0xFF19, in 0xFF21..0xFF3A, in 0xFF41..0xFF5A -> code - FULLWIDTH_OFFSET
            else -> return null
        }
        return Char(target)
    }

    companion object {

        /** 首个分配编号；编号从 1 起，不使用 0。 */
        private const val FIRST_NUMBER: Int = 1

        /** 全角数字 / 字母到半角的固定偏移（0xFEE0）；与 TextNormalizer 全角规则同表。 */
        private const val FULLWIDTH_OFFSET: Int = 0xFEE0

        /** 归一剔除的空白集合：半角空格 / 制表 / 换行 / 回车 / 全角空格 / 不换行空格。 */
        private val WHITESPACE_CHARS: Set<Char> = setOf(
            ' ', '\t', '\n', '\r', '\u3000', '\u00A0',
        )

        /** 新建空编号器（在册零条，下一编号为 1）。 */
        fun empty(): QuoteFootnoteIndexer = QuoteFootnoteIndexer(LinkedHashMap(), FIRST_NUMBER)
    }
}

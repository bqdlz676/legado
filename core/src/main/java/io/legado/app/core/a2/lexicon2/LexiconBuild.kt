package io.legado.app.core.a2.lexicon2

/**
 * 字头 / 词条归并标记三态：供上层按档统计消费，本层不据此改判排序结论。
 *
 * 为什么本地各包自带一份枚举：包间约定互不 import，不能跨包共用标记件；
 * 三态口径与同族裁决件一致，命名对齐便于上层统一聚合。
 */
enum class EntryTag {
    /** 取值沿用既有登记，未做钳制或拒收。 */
    ASSUMED,

    /** 取值越界被钳到合法区间（如笔画非正整数归零、空音序回填）。 */
    CLAMPED,

    /** 字段非法，整条不入库，计入拒收计数。 */
    INVALID,
}

/**
 * 字头词条回执。
 *
 * @param head 字头，倒排主键
 * @param word 词条正文
 * @param pinyin 音序键，小写归一；空串由索引层钳位兜底
 * @param strokes 笔画数；非正整数按钳制处理
 * @param variantOf 归并到的正体字头；null 表示本身即正体
 * @param tag 归并 / 拒收标记三态，供上层统计消费
 */
data class LexiconEntry(
    val head: String,
    val word: String,
    val pinyin: String,
    val strokes: Int,
    val variantOf: String?,
    val tag: EntryTag,
)

/** 词条字段归一化工具；纯函数，不持有状态，入库与查询两处复用同一套口径。 */
object LexiconNormalizer {

    /** 音序归一：去空白、转小写、压缩内部空白；空串保留为空供索引层钳位。 */
    fun pinyin(raw: String): String =
        raw.trim().replace(WHITESPACE_RUN, " ").lowercase()

    /** 笔画归一：非正整数钳为 0；负数与零不入库为有效笔画。 */
    fun strokes(raw: Int): Int = if (raw > 0) raw else 0

    /** 变体归一字段归一：空白视为未指定，返回 null；否则去空白保留。 */
    fun variantOf(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) null else trimmed
    }

    private val WHITESPACE_RUN = Regex("\\s+")
}

/**
 * 增量追加回执。
 *
 * @param added 是否真正入库；false 时 [reason] 说明拒收 / 去重原因
 * @param reason 追加结论说明：入库、重复、字头非法
 */
data class AppendResult(
    val added: Boolean,
    val reason: String,
)

/**
 * 字头索引：字头→词条倒排、异体字归并、增量追加。
 *
 * 为什么变体归并在索引层而不是词条层：词条回执只描述自身，归并关系是查的时候
 * 才需要的映射；集中在索引层维护一张变体表，查变体字头时落回正体，词条不必复制多份。
 * 音序 / 笔画双序视图由 [LexiconOrder] 纯函数提供，本件不持有排序副本。
 */
class LexiconIndex private constructor(
    private val headWords: MutableMap<String, MutableList<String>>,
    private val variantMap: MutableMap<String, String>,
    private val entries: MutableList<LexiconEntry>,
) {

    /** 查字头下的词条；变体字头先归并到正体再查。 */
    fun lookup(head: String): List<String> {
        val canonical = resolveCanonical(head)
        return headWords[canonical].orEmpty()
    }

    /** 某正体字头对应的全部异体字。 */
    fun variantsOf(canonical: String): List<String> =
        variantMap.filterValues { it == canonical }.keys.toList()

    /** 解析字头最终归属：变体链逐级落到正体；成环时收口到当前值，不死循环。 */
    fun resolveCanonical(head: String): String {
        var current = head
        val seen = mutableSetOf<String>()
        while (variantMap.containsKey(current)) {
            if (!seen.add(current)) break
            current = variantMap.getValue(current)
        }
        return current
    }

    /** 索引内全部词条，供排序 / 过滤视图取用。 */
    fun entries(): List<LexiconEntry> = entries.toList()

    /** 索引内全部字头，去重后按表内首次出现顺序排列。 */
    fun allHeads(): List<String> = entries.map { it.head }.distinct()

    /** 索引内词条条数。 */
    fun size(): Int = entries.size

    /**
     * 增量追加一条词条；重复（同字头同词条）去重，空字头拒收。
     * 变体字头登记归并到 [LexiconEntry.variantOf] 指向的正体。
     */
    fun append(entry: LexiconEntry): AppendResult {
        if (entry.head.isBlank()) return AppendResult(false, "字头非法")
        val duplicate = entries.any { it.head == entry.head && it.word == entry.word }
        if (duplicate) return AppendResult(false, "重复条目")
        entries += entry
        headWords.getOrPut(entry.head) { mutableListOf() } += entry.word
        val canonical = entry.variantOf
        if (canonical != null) variantMap[entry.head] = canonical
        return AppendResult(true, "入库")
    }

    /** 批量追加；逐条走 [append]，结果分列入账，单条失败不影响其余条目。 */
    fun appendBatch(entries: List<LexiconEntry>): Pair<List<LexiconEntry>, List<Pair<String, String>>> {
        val added = mutableListOf<LexiconEntry>()
        val rejected = mutableListOf<Pair<String, String>>()
        for (entry in entries) {
            val result = append(entry)
            if (result.added) added += entry else rejected += entry.word to result.reason
        }
        return added to rejected
    }

    companion object {
        /** 空索引基线；首批词条经 [append] 入库。 */
        fun empty(): LexiconIndex = LexiconIndex(mutableMapOf(), mutableMapOf(), mutableListOf())

        /** 从既有词条批量构建索引。 */
        fun build(entries: List<LexiconEntry>): LexiconIndex {
            val index = empty()
            entries.forEach { index.append(it) }
            return index
        }
    }
}

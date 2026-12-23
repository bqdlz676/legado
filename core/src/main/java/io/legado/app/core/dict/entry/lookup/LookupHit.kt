package io.legado.app.core.dict.entry.lookup

/**
 * 合并后的一条命中结论：同词面跨字典归并为一条，[sources] 保首见顺序去重，
 * [texts] 与 [sources] 一一对应。
 *
 * @param word 折叠归一后的词面，归并与展示都认它
 * @param sources 命中该词面的字典标识序列；首见顺序、去重，不依赖哈希遍历次序
 * @param exact `true` 为精确命中（词面全等）；`false` 为前缀命中（词面以查询开头）
 * @param prefixOf 前缀命中时记录所匹配的查询前缀；精确命中为 `null`，供上层区分展示
 * @param texts 各来源释义原文快照，次序与 [sources] 对齐；上层改不动语料内部表
 */
data class LookupHit(
    val word: String,
    val sources: List<String>,
    val exact: Boolean,
    val prefixOf: String?,
    val texts: List<String>,
)

/**
 * 近词建议一条：无精确 / 前缀命中时的兜底候选，避免空态直接抛给阅读层。
 *
 * @param word 建议词面
 * @param dictIds 收录该词的字典标识序列，首见顺序去重
 * @param reason 建议来源标记（如 `sameFirstChar` 同首字）；留痕说明兜底口径，可回源核对
 */
data class NearSuggest(
    val word: String,
    val dictIds: List<String>,
    val reason: String,
)

/**
 * 检索留痕汇总：空白剔除与三类命中计数逐条可回源；成功 / 建议态必带本对象，
 * 字段为 0 或空列表表示该类未发生。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 lookup / sense / trim 三包内各自声明，靠 FQN 隔离，
 * 包间互不 import；详见批单 DUP 节。
 */
data class Trace(
    /** 折叠后为空白、未占位的语料记录清单（含 `null` 与全角空白）。 */
    val droppedBlanks: List<BlankDropped>,

    /** 精确命中词面数（合并后计，不计来源条数）。 */
    val exactCount: Int,

    /** 前缀命中词面数（不含精确命中）。 */
    val prefixCount: Int,

    /** 兜底近词建议条数。 */
    val nearCount: Int,
)

/** 空白剔除留痕：原始下标 + 原文（可能为 `null`），供上游核对是否脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawWord: String?,
)

/**
 * 检索结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface LookupOutcome {

    /**
     * 命中态：存在精确或前缀命中。条目次序为精确组在前、前缀组在后；
     * 组内按来源优先级升序 → 词面字典序升序，确定性排序，不引入随机 / 哈希次序。
     */
    data class Hit(
        val entries: List<LookupHit>,
        val trace: Trace,
    ) : LookupOutcome

    /**
     * 近词建议态：无精确 / 前缀命中，但同首字等兜底候选非空。带建议清单与留痕，
     * 交上层提示「未收录，是否查看近词」，不编造释义。
     */
    data class Suggested(
        val suggestions: List<NearSuggest>,
        val trace: Trace,
    ) : LookupOutcome

    /**
     * 空态：查询词面为空白，或语料剔除空白后无任何候选。带原因与空白留痕交上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : LookupOutcome
}

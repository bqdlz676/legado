package io.legado.app.core.index

/**
 * 名物索引「同一词条的多条同义写法（别名）聚合到同一词条键下、展示首选写法并回报别名数」
 * 状态机的词条模型、裁决 sealed、处理事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一个词条的首选写法与别名清单，「词条键空白 / 别名重复 / 别名与首选写法
 * 相同 / 别名数超上限」都是封闭规则判定；本件不做分词、不读时钟、不读全局状态、不持有视图状态，
 * 也不引用平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。词条持久化与
 * 索引页渲染归后置接线层，本件只出结论快照与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - WB39 `IndexAliasState` / `IndexAliasMerger`：一批主条目批量归并，单位是「主条目归并」，
 *   管跨主条目的别名双主冲突、别名链环路、条目总数截断与三键排序。
 * - 本件：单词条闸门，单位是「一个词条键下的别名清单」，在批量归并之前先把坏条目拒在入口；
 *   不判跨主条冲突、不检环路、不做条目总数截断，两套结构由接线层各自挂载，互不持有对方状态。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 比较口径：词条键、首选写法与别名先裁首尾空白、压连续空白、ASCII 简单小写折叠，归一后再比相等；
 *   归一规则见 [IndexSynonymAggregator.normalize]。
 * - 重复别名：归一后相同即重复，整条拒绝并在 [SynonymResult.Rejected.duplicates] 列出重复原文，
 *   禁静默去重丢弃。
 * - 自并：归一别名与归一首选写法相同 → 整条拒绝，不把首选写法挂成自己的别名。
 * - 越界输入一律落封闭 sealed 分支并带原因码；禁 `null` 兜底、禁静默替选、禁空白态。
 */
object IndexSynonymState {

    /**
     * 单词条别名数上限（兜底取值，规格切片与词库格式文档均无「单词条别名条数上限」逐字条文）。
     *
     * 兜底理由：名物词条的别名表只收有据可查的异写 / 称谓 / 异称（见
     * `docs/落文-规格切片/切片-27-国学宇宙观层.md:742`「别名表只收有据可查的异写」），
     * 单词条常见别名量级为个位数；取 16 覆盖人名 / 地名 / 神名异称的宽余量，超出视为词典串号、
     * 跨条混入或别名表串行，整条拒绝并在 `excessAliases` 列出超限别名交人工核对，不静默截断。
     * 调参只改本常量与对应单测。
     */
    const val MAX_ALIASES_PER_ENTRY: Int = 16

    /**
     * 待聚合的原始候选（不可变纯数据；聚合函数只读它，不就地改任何字段）。
     *
     * @param entryKey 词条键原文；归一后为空串（空串 / 纯空白）则落 [RejectReason.EMPTY_KEY]。
     * @param preferred 首选写法原文；归一后为空时展示位回退词条键，不改写归一键。
     * @param aliases 本词条下辖别名原文表；归一后重复、与首选相同或超上限均整条拒绝。
     */
    data class SynonymCandidate(
        val entryKey: String,
        val preferred: String,
        val aliases: List<String> = emptyList(),
    )

    /**
     * 聚合后的词条快照（不可变；展示与回挂都基于本结构）。
     *
     * @param entryKey 内部键：归一后的词条键；别名回挂与聚合并表都按本键。
     * @param preferred 展示首选写法（原文 trim 形式；原文为空时回退词条键）。
     * @param aliases 归一后保留的别名清单，按归一字典序稳定排序；空白归一别名不入表。
     * @param aliasCount 别名条数，与 [aliases] 长度一致，供上层直接回报别名数。
     */
    data class SynonymEntry(
        val entryKey: String,
        val preferred: String,
        val aliases: List<String>,
        val aliasCount: Int,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 词条键归一后为空（空串 / 纯空白）；无任何可聚合的词条身份。 */
        EMPTY_KEY,

        /** 别名归一后与首选写法归一相同（自并）；首选写法不能挂成自己的别名。 */
        ALIAS_EQUALS_PREFERRED,

        /** 别名之间归一后重复；重复原文在拒绝态 `duplicates` 逐条列出，禁静默丢弃。 */
        DUPLICATE_ALIAS,

        /** 别名条数超 [MAX_ALIASES_PER_ENTRY] 上限；超限别名在 `excessAliases` 列出。 */
        OVER_LIMIT,
    }

    /**
     * 聚合处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface SynonymEvent {

        /** 词条键归一后为空，候选未入聚合表；[rawKey] 留原始词条键原文。 */
        data class KeyBlank(val rawKey: String) : SynonymEvent

        /** 别名 [alias] 归一后与首选写法 [preferred] 相同（自并），整条拒绝。 */
        data class AliasEqualsPreferred(val alias: String, val preferred: String) : SynonymEvent

        /** 检出重复别名 [alias]（归一形式 [normalized]）；同组重复原文逐条留痕。 */
        data class AliasDuplicate(val alias: String, val normalized: String) : SynonymEvent

        /** 别名 [rawAlias] 归一后为空，未入别名表；只留痕不计入别名数。 */
        data class AliasBlank(val rawAlias: String) : SynonymEvent

        /** 别名条数 [aliasCount] 超上限 [cap]；整条拒绝，超限别名在拒绝态列出。 */
        data class OverLimit(val aliasCount: Int, val cap: Int) : SynonymEvent

        /** 词条 [entryKey] 聚合通过，保留别名 [aliasCount] 条。 */
        data class Aggregated(val entryKey: String, val aliasCount: Int) : SynonymEvent

        /** 词条 [entryKey] 无有效别名，落单写法态。 */
        data class SingleForm(val entryKey: String) : SynonymEvent
    }

    /**
     * 聚合裁决封闭三态：已聚合（带别名）/ 单写法（无别名）/ 整体拒绝；互斥，禁 `null` 兜底。
     * 各态都带 [events] 事件留痕；重复项与超限别名必须显式列出，不允许只给计数不给清单。
     */
    sealed interface SynonymResult {

        /** 本次聚合过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<SynonymEvent>

        /**
         * 已聚合：词条下保留一条及以上别名；[entryKey] 为归一词条键，[preferred] 为展示首选写法，
         * [aliases] 按归一字典序稳定排序，[aliasCount] 为别名条数。
         */
        data class Aggregated(
            val entryKey: String,
            val preferred: String,
            val aliases: List<String>,
            val aliasCount: Int,
            override val events: List<SynonymEvent>,
        ) : SynonymResult

        /**
         * 无别名（单写法）：词条键有效、首选写法有效，但没有可保留的别名；
         * [entryKey] 为归一词条键，[preferred] 为展示首选写法。
         */
        data class SingleForm(
            val entryKey: String,
            val preferred: String,
            override val events: List<SynonymEvent>,
        ) : SynonymResult

        /**
         * 整体拒绝：无任何可保留条目；[reason] 为原因码，[message] 为可回源的中文说明，
         * [rawKey] 留原始词条键便于词典侧回查。
         *
         * @param duplicates 重复别名原文清单（仅 [RejectReason.DUPLICATE_ALIAS] 非空）；
         *   同组重复的全部原文逐条列出，禁静默只留一条。
         * @param excessAliases 超出上限的别名原文清单（仅 [RejectReason.OVER_LIMIT] 非空）。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawKey: String,
            val preferred: String,
            val duplicates: List<String>,
            val excessAliases: List<String>,
            override val events: List<SynonymEvent>,
        ) : SynonymResult
    }
}

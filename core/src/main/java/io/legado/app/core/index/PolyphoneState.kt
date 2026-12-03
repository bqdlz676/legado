package io.legado.app.core.index

/**
 * 名物索引「同一索引条目因多音字产生多个候选首字母时，按词条读音表定唯一首字母；无表或无解
 * 时进待定并列出候选」状态机的候选模型、待定 / 拒绝 sealed、事件与集中阈值
 * （纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定词条原文、一批 [InitialCandidate] 与一张接线层注入的读音表，
 * 「词条空白 / 候选集空 / 候选首字母非单一字母 / 候选数超上限 / 词条超长 / 读音表命中多值 /
 * 唯一命中定首字母 / 无表或无解进待定」都是封闭规则判定；本件不做分词、不查字典、不读时钟、
 * 不读写存储、不起线程，不持有任何视图状态，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。读音表加载、索引节落表与页面渲染归后置接线层，
 * 本件只出消歧结论快照与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `AlphaJumpPlanner` / `AlphaJumpState`：按条目名字符首字符分 A–Z 加 `#` 字母节，
 *   口径是「字符」，不读读音；本件口径是「读音」，为同一词条在多音字异读下选定唯一首字母。
 *   首字母来源可能在两处出现（字符首字母 / 读音首字母），由接线层选定哪一路供索引节使用，
 *   本件不替 `AlphaJumpPlanner` 改桶。
 * - `IndexSynonymAggregator`：单词条别名聚合，单位是「别名清单」，不决定首字母；本件只在
 *   别名归一完成后的词条上做读音消歧。
 * - `CrossRefBuilder`：条目交叉引用与反向链接分域，不碰首字母来源。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 无表命中：读音表查无此词条 → 进待定，候选清单逐条列出，禁静默取首候选或默认首字母。
 * - 无解：唯一表读音与任一候选读音都对不上，或同一读音对应多个不同首字母 → 进待定，不猜。
 * - 多值命中：读音表给同一词条登记了多个读音 → 拒绝（[RejectReason.MULTI_TABLE_HITS]），
 *   不挑其中之一。
 * - 越界输入一律落封闭 sealed 分支并带原因码；禁 `null` 兜底、禁静默替选、禁空白态。
 */
object PolyphoneState {

    /**
     * 首字母候选条数上限（兜底取值：规格切片 01–27 与 `docs/数据-词库格式与索引-20261202.md`
     * 均无「首字母候选条数上限」逐字条文）。
     *
     * 兜底理由：一个词条的候选首字母只来自其可能读音，汉语一字多音通常为个位数；取 8 覆盖
     * 人名 / 地名 / 神名异读的宽余量，超出视为候选串号、跨条混入或候选表串行，整条拒绝并在
     * 拒绝态列出超限候选交人工核对，不静默截断。调参只改本常量与对应单测。
     */
    const val MAX_CANDIDATES: Int = 8

    /**
     * 词条长度上限（兜底取值：规格无词条字数上限逐字条文）。
     *
     * 兜底理由：词库词长分布为 2–5 字（`docs/数据-词库格式与索引-20261202.md:24`），索引条目
     * 另收书名 / 篇名 / 神名等较长称谓；取 16 覆盖古籍篇名宽余量，超出视为条目串号或整段正文
     * 误入索引，整条拒绝。调参只改本常量与对应单测。
     */
    const val MAX_ENTRY_LENGTH: Int = 16

    /**
     * 合法首字母全集（大写 A–Z，保序）；候选首字母归一后必须落在此表内。
     *
     * 口径锚点：`docs/数据-词库格式与索引-20261202.md:23`「拼音首字母桶：23 个字母 +
     * `__none__`」；该文为声母实测分布，本件校验集按拉丁字母全表 A–Z 兜底取值，不限制为 23。
     */
    val INITIAL_ALPHABET: List<String> = ('A'..'Z').map { it.toString() }

    /**
     * 首字母候选（不可变纯数据；调度函数只读它，不就地改任何字段）。
     *
     * @param initial 候选首字母原文；归一后须为 [INITIAL_ALPHABET] 中一大写字母，否则整条拒绝。
     * @param reading 该候选对应的读音原文（拼音 / 注音写法）；与读音表条目按归一读音比对。
     * @param source 候选来源标注（如「词级读音表」「逐字首音」「人工标注」）；只留痕，不参与裁决。
     */
    data class InitialCandidate(
        val initial: String,
        val reading: String,
        val source: String,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 词条归一后为空（空串 / 纯空白）；无任何可消歧的词条身份。 */
        EMPTY_ENTRY,

        /** 候选集为空；没有任何首字母候选可列入待定或裁决。 */
        EMPTY_CANDIDATES,

        /** 候选首字母归一后不是单一 A–Z 字母（空串 / 多字符 / 数字 / 符号 / 非拉丁字母）。 */
        INVALID_LETTER,

        /** 候选条数超 [MAX_CANDIDATES] 上限；超限候选在拒绝态逐条列出。 */
        OVER_CANDIDATE_LIMIT,

        /** 词条归一后长度超 [MAX_ENTRY_LENGTH] 上限。 */
        ENTRY_TOO_LONG,

        /** 读音表对该词条登记了多个读音（命中多值）；整条拒绝，不挑其中之一。 */
        MULTI_TABLE_HITS,
    }

    /**
     * 待定原因码：无表命中与无解分开留痕，接线层可分别走「待补读音表」与「待人工裁决」。
     */
    enum class PendingReason {

        /** 读音表查无此词条（含表内读音清单为空的退化条目）；候选原样列出，不猜首字母。 */
        TABLE_MISS,

        /** 读音表有唯一读音，但与任一候选读音都对不上，或同一读音对应多个不同首字母；无解待定。 */
        UNRESOLVED,
    }

    /**
     * 消歧处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface PolyphoneEvent {

        /** 词条 [rawEntry] 归一后为空，候选未入消歧流程。 */
        data class EntryBlank(val rawEntry: String) : PolyphoneEvent

        /** 词条 [rawEntry] 归一后长度 [length] 超上限 [cap]，整条拒绝。 */
        data class EntryTooLong(val rawEntry: String, val length: Int, val cap: Int) : PolyphoneEvent

        /** 词条 [entry] 的候选集为空，无候选可列。 */
        data class CandidatesEmpty(val entry: String) : PolyphoneEvent

        /** 候选条数 [count] 超上限 [cap]；整条拒绝，超限候选在拒绝态列出。 */
        data class OverCandidateLimit(val count: Int, val cap: Int) : PolyphoneEvent

        /** 候选 [candidate] 的首字母归一后非单一 A–Z 字母，整条拒绝。 */
        data class InvalidLetter(val candidate: InitialCandidate) : PolyphoneEvent

        /** 词条 [entry] 在读音表命中多个读音 [readings]；整条拒绝，不猜。 */
        data class MultiTableHit(val entry: String, val readings: List<String>) : PolyphoneEvent

        /** 词条 [entry] 在读音表查无记录，进待定并列出全部候选。 */
        data class TableMiss(val entry: String) : PolyphoneEvent

        /** 词条 [entry] 唯一表读音无法落到唯一候选，进待定；[tableReading] 为表内唯一读音。 */
        data class Unresolved(val entry: String, val tableReading: String) : PolyphoneEvent

        /** 词条 [entry] 消歧通过，定首字母 [initial]，依据读音 [reading]。 */
        data class Disambiguated(val entry: String, val initial: String, val reading: String) : PolyphoneEvent
    }

    /**
     * 消歧封闭三态：已消歧 / 待定 / 拒绝；互斥，禁 `null` 兜底。
     * 各态都带 [events] 事件留痕；待定态必须显式携带候选清单，不允许只给原因不给候选。
     */
    sealed interface PolyphoneResult {

        /** 本次消歧过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<PolyphoneEvent>

        /**
         * 已消歧：读音表唯一命中并落到唯一候选；[entry] 为归一词条，[initial] 为选定唯一首字母
         * （大写 A–Z），[reading] 为依据读音，[source] 为命中候选的来源标注。
         */
        data class Disambiguated(
            val entry: String,
            val initial: String,
            val reading: String,
            val source: String,
            override val events: List<PolyphoneEvent>,
        ) : PolyphoneResult

        /**
         * 待定：无表命中或无解；[entry] 为归一词条，[reason] 为待定原因码，
         * [candidates] 为按固定序稳定排列的全部候选（禁静默只留一条）。
         */
        data class Pending(
            val entry: String,
            val reason: PendingReason,
            val candidates: List<InitialCandidate>,
            override val events: List<PolyphoneEvent>,
        ) : PolyphoneResult

        /**
         * 整体拒绝：无任何可落定结论；[reason] 为原因码，[message] 为可回源的中文说明，
         * [rawEntry] 留原始词条便于词典侧回查，[candidates] 留触发拒绝的候选清单。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawEntry: String,
            val candidates: List<InitialCandidate>,
            override val events: List<PolyphoneEvent>,
        ) : PolyphoneResult
    }
}

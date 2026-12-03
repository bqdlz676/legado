package io.legado.app.core.index

/**
 * 名物索引「词条 → 拼音全拼排序键（音节分隔、声调省略）」状态机的键模型、已生成 / 已回退 /
 * 拒绝 sealed、处理事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定词条原文与一张接线层注入的「单字 → 无调拼音节」转写表，
 * 「词条空白 / 词条超长 / 音节数超上限 / 转写表空 / 转写表键非单字符 / 逐字未命中回退原字键 /
 * 部分未命中仍出键 / 键超长回退 / 按键字典序比较」都是封闭规则判定；本件不分词、不查字典、
 * 不读时钟、不读写存储、不起线程，不持有视图状态，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。转写表加载、索引节落表与页面渲染归后置接线层，
 * 本件只出排序键快照与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `PolyphoneDispatcher` / `PolyphoneState`：多音字异读下选定唯一首字母，口径是「读音首字母」；
 *   本件口径是「全拼音节串」，为同一词条产出可字典序比较的排序键。首字母与全拼键两处来源并存，
 *   由接线层选定哪一路供索引节使用，本件不替多音字消歧件改候选。
 * - `AlphaJumpPlanner` / `AlphaJumpState`：按条目名字符首字符分 A–Z 字母桶，口径是「字符」，
 *   不读读音；本件产出全拼键，不做字母分桶。
 * - `IndexSynonymAggregator`：同义 / 别名聚合到同一词条键，单位是「词条身份归并」；本件在归并后的
 *   词条上出排序键，不重复实现别名裁决。
 * - `IndexHotRanker`：排序键是热度分 + 条目键字典序；本件排序键是全拼音节串，两套排序键不互认。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 声调省略：转写表注入的音节按无调小写使用；本件不剥离调号（表内已无调），不猜多音字读音。
 * - 未命中：逐字查表未命中的槽位，命中占多数时保留原字进键并标 [PinyinKey.fallback]；
 *   命中占少数（含全未命中）整体退回原字键，禁静默取首音节或默认值。
 * - 键超长：全拼键长度超 [MAX_KEY_LENGTH] 不截断，整体退回原字键并留原因。
 * - 越界输入一律落封闭 sealed 分支并带原因码；禁 `null` 兜底、禁静默降级、禁空白态。
 */
object PinyinKeyState {

    /**
     * 词条长度上限（兜底取值：规格切片 01–27 与 `docs/数据-词库格式与索引-20261202.md`
     * 均无「词条字数上限」逐字条文）。
     *
     * 兜底理由：词库词长分布为 2–5 字（`docs/数据-词库格式与索引-20261202.md:24`），索引条目另收
     * 书名 / 篇名 / 神名等较长称谓；取 16 覆盖古籍篇名宽余量，超出视为条目串号或整段正文误入索引，
     * 整条拒绝。调参只改本常量与对应单测。
     */
    const val MAX_ENTRY_LENGTH: Int = 16

    /**
     * 音节数上限（兜底取值：规格切片与词库格式文档均无「音节数上限」逐字条文）。
     *
     * 兜底理由：本件一字对一音节，音节数与字数同阶；词库最长 5 字（:24），排序键音节取 10 为
     * 宽量余量，排在词条长度闸之后；超出视为转写表串行或跨条混入，整条拒绝。调参只改本常量与
     * 对应单测。
     */
    const val MAX_SYLLABLES: Int = 10

    /**
     * 全拼键长度上限（兜底取值：规格无「排序键长度上限」逐字条文）。
     *
     * 兜底理由：汉语拼音节最长 6 个字母（zhuang / chuang / shuang），10 音节加 9 个分隔符约
     * 69 字符；取 128 留宽余量，超出不截断、整体退回原字键。调参只改本常量与对应单测。
     */
    const val MAX_KEY_LENGTH: Int = 128

    /**
     * 音节固定分隔符；只取不在拼音字母表内的连字符，保证音节边界可还原、键内无空白字符。
     */
    const val SYLLABLE_SEPARATOR: String = "-"

    /**
     * 排序键模型（不可变纯数据；构建函数只读它，不就地改任何字段）。
     *
     * @property entry 归一词条（首尾裁空白）。
     * @property key 全拼排序键；部分未命中时未命中槽位保留原字，音节间以 [SYLLABLE_SEPARATOR] 连接。
     * @property syllableCount 键内音节槽位数（等于归一词条字数）。
     * @property fallback 是否含未命中槽位：纯全拼命中为 false；部分未命中仍出键时为 true。
     */
    data class PinyinKey(
        val entry: String,
        val key: String,
        val syllableCount: Int,
        val fallback: Boolean,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 词条归一后为空（空串 / 纯空白）；无任何可转写的词条身份。 */
        EMPTY_ENTRY,

        /** 词条归一后长度超 [MAX_ENTRY_LENGTH] 上限。 */
        ENTRY_TOO_LONG,

        /** 转写表为空；无任何单字读音可查。 */
        EMPTY_TABLE,

        /** 转写表存在非单字符键（空串 / 多字符 / 复合串）；表结构串行，整条拒绝。 */
        NON_SINGLE_CHAR_KEY,

        /** 生成音节数超 [MAX_SYLLABLES] 上限。 */
        OVER_SYLLABLE_LIMIT,
    }

    /**
     * 回退原因码：已回退分支必须带本码，禁静默退回原字键。
     */
    enum class FallbackReason {

        /** 命中占少数（含全未命中）：未命中槽位不少于命中槽位，整体退回原字键。 */
        MISSING_TRANSLITERATION,

        /** 全拼键长度超 [MAX_KEY_LENGTH]；不截断，退回原字键并留痕。 */
        KEY_TOO_LONG,
    }

    /**
     * 转写处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface PinyinKeyEvent {

        /** 词条 [rawEntry] 归一后为空，未入转写流程。 */
        data class EntryBlank(val rawEntry: String) : PinyinKeyEvent

        /** 词条 [rawEntry] 归一后长度 [length] 超上限 [cap]，整条拒绝。 */
        data class EntryTooLong(val rawEntry: String, val length: Int, val cap: Int) : PinyinKeyEvent

        /** 转写表为空，无单字读音可查。 */
        data object TableEmpty : PinyinKeyEvent

        /** 转写表存在非单字符键 [badKey]，表结构非法，整条拒绝。 */
        data class NonSingleCharKey(val badKey: String) : PinyinKeyEvent

        /** 词条 [entry] 未命中槽位 [misses] 占多数，退回原字键 [rawKey]。 */
        data class TransliterationMiss(
            val entry: String,
            val misses: List<String>,
            val rawKey: String,
        ) : PinyinKeyEvent

        /** 词条 [entry] 全拼键长度 [length] 超上限 [cap]，退回原字键 [rawKey]。 */
        data class KeyTooLong(
            val entry: String,
            val length: Int,
            val cap: Int,
            val rawKey: String,
        ) : PinyinKeyEvent

        /** 词条 [entry] 生成音节数 [count] 超上限 [cap]，整条拒绝。 */
        data class OverSyllableLimit(val entry: String, val count: Int, val cap: Int) : PinyinKeyEvent

        /** 词条 [entry] 已生成排序键 [key]，音节数 [syllableCount]；[partialMiss] 为是否含未命中槽位。 */
        data class Generated(
            val entry: String,
            val key: String,
            val syllableCount: Int,
            val partialMiss: Boolean,
        ) : PinyinKeyEvent
    }

    /**
     * 转写封闭三态：已生成 / 已回退 / 拒绝；互斥，禁 `null` 兜底。
     * 各态都带 [events] 事件留痕；回退态必须显式携带原字键与原因码，不允许只给原因不给键。
     */
    sealed interface PinyinKeyResult {

        /** 本次处理发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<PinyinKeyEvent>

        /**
         * 已生成：[keyModel] 携带词条、全拼键、音节数与回退标记；键内未命中槽位保留原字。
         */
        data class Generated(
            val keyModel: PinyinKey,
            override val events: List<PinyinKeyEvent>,
        ) : PinyinKeyResult

        /**
         * 已回退：[entry] 为归一词条，[rawKey] 为原字键（归一词条原文），[reason] 为回退原因码。
         */
        data class Fallback(
            val entry: String,
            val rawKey: String,
            val reason: FallbackReason,
            override val events: List<PinyinKeyEvent>,
        ) : PinyinKeyResult

        /**
         * 整体拒绝：无任何可落定结论；[reason] 为原因码，[message] 为可回源的中文说明，
         * [rawEntry] 留原始词条便于词典侧回查。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawEntry: String,
            override val events: List<PinyinKeyEvent>,
        ) : PinyinKeyResult
    }
}

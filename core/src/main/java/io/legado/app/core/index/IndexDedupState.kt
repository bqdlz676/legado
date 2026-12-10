package io.legado.app.core.index

/**
 * 名物索引「去重与分栏」状态机的条目模型、裁决结果 sealed 与集中常量（纯 JVM 内核件）。
 *
 * 为什么归 core：词条在入索引页之前，需要逐条裁决「新正条 / 并入既有同族 / 同名异源并列 /
 * 拒绝」，并按首字笔顺档落分栏键；这是给定候选条目与既有登记表后的纯规则判定，不读网络、
 * 不读写存储、不读时钟、不起线程，也不持有任何界面类型。接线层把现状归一成本件入参后注入，
 * 本件不引用平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界分工〕
 * - 本件只承载类型与口径常量；逐条裁决规则在 [IndexDeduper]，二者同包互不跨层引用。
 * - 词条切分、词典抓取、笔画 / 拼音数据来源归接线层与词典层；本件只消费调用方注入的
 *   [IndexTerm.strokeCount]，自身不做笔画计算（纯 JVM 无笔画字典）。
 * - 与 `core.compute.VolumeIndexBuilder` 的分工：那件是「批量词典 + 章节片段 → 整批索引
 *   条目聚合与排序」；本件是「逐条登记 → 单条裁决结论 + 分栏键」，两套结构由接线层各自
 *   挂载，互不持有对方状态。
 *
 * 〔裁决口径，冻结在本件常量处〕
 * - 比较口径：正条与别名先做全半角归并、ASCII 大小写折叠、首尾裁空白，归一后再比相等；
 *   归一规则见 [IndexDeduper.normalizeHead]。
 * - 同名同源：归一正条相同且来源重合 → 并入既有同族；同名异源：归一正条相同但来源不重合
 *   → 两键并列进 [DedupVerdict.Conflict]，本件不替上层任选一条。
 * - 别名互指：候选正条命中既有别名、或候选别名命中既有正条 / 既有别名，视为同族并入。
 * - 残缺 / 非法输入一律落封闭 [DedupVerdict.Rejected] 分支并带原因码；禁 `null` 兜底、
 *   禁静默替选、禁空白态。
 */
object IndexDedupState {

    /**
     * 单条正条允许下辖的别名数上限（兜底取值，规格切片无「别名上限」逐字条文）。
     *
     * 兜底理由：一条名物正条常见下辖字号、绰号、谥、爵、排行等称谓（见
     * `docs/落文-规格切片/落文-原文-05-缺项清单.md:32` 人物别名口径），取 12 覆盖常规
     * 量级；超出即疑词典串号或正条误挂，交人工核对，不静默截断。调参只改本常量与对应单测。
     */
    const val MAX_ALIASES: Int = 12

    /** 分栏第一档笔画上界（含）：1–4 画落栏一；规格无分栏阈值条文，本档为兜底口径。 */
    const val STROKE_BUCKET_1_MAX: Int = 4

    /** 分栏第二档笔画上界（含）：5–8 画落栏二；兜底口径，理由见 [STROKE_BUCKET_1_MAX]。 */
    const val STROKE_BUCKET_2_MAX: Int = 8

    /** 分栏第三档笔画上界（含）：9–12 画落栏三；13 画及以上落栏四；兜底口径。 */
    const val STROKE_BUCKET_3_MAX: Int = 12

    /** 笔画数据缺失 / 非正时落的显式分栏键；不猜默认栏、不返回 `null`。 */
    const val COLUMN_KEY_UNKNOWN: String = "栏·缺档"

    /**
     * 待裁决候选条目（不可变纯数据；裁决函数只读它，不就地改任何字段）。
     *
     * @param head 词条正条原文；trim 后为空串落 [RejectReason.EMPTY_TERM]。
     * @param aliases 本正条下辖别名原文表；归一后非空别名数超 [MAX_ALIASES] 落
     *   [RejectReason.TOO_MANY_ALIASES]。
     * @param source 来源标签（如正文 / 批注 / 词典注入）；归一后参与「同源 / 异源」判定。
     * @param weight 命中权重（非负整数）；并入同族时按累计留痕，不覆盖既有权重。
     * @param strokeCount 首字笔画数，由词典 / 接线层注入；`null` 或非正整数时分栏落
     *   [COLUMN_KEY_UNKNOWN]，本件不自行算笔画。
     */
    data class IndexTerm(
        val head: String,
        val aliases: List<String> = emptyList(),
        val source: String,
        val weight: Int = 0,
        val strokeCount: Int? = null,
    )

    /**
     * 登记表内既有条目（不可变快照；裁决产出的并入结果也是本结构）。
     *
     * @param key 内部键：归一后的正条串；同族并入与别名互指都按本键回挂。
     * @param head 登记展示名（首次登记时的正条原文，不改写归一形式）。
     * @param aliases 归一后的别名集（保序去重）；并入同族时取并集，不丢既有别名。
     * @param sources 归一后的来源集；同源合并取并集，异源并列不进本结构。
     * @param weight 累计命中权重；并入时累加，不置零、不取大覆盖。
     * @param columnKey 分栏键：按首字笔顺档落「栏一 / 栏二 / 栏三 / 栏四 / 缺档」。
     */
    data class RegistryEntry(
        val key: String,
        val head: String,
        val aliases: Set<String>,
        val sources: Set<String>,
        val weight: Int,
        val columnKey: String,
    )

    /**
     * 拒绝原因码：每条拒绝裁决必须带本码与原文留痕，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 正条归一后为空（空串 / 纯空白 / 仅标点空白）；不进登记表。 */
        EMPTY_TERM,

        /** 归一后非空别名数超 [MAX_ALIASES]；整条拒绝，不截断别名表。 */
        TOO_MANY_ALIASES,
    }

    /**
     * 裁决封闭四态：接纳新条 / 并入既有同族 / 同名异源并列 / 拒绝；互斥，禁 `null` 兜底。
     */
    sealed interface DedupVerdict {

        /**
         * 接纳：候选不与任何既有正条 / 别名同族，作为新正条入表；[entry] 即登记表快照。
         */
        data class Accepted(val entry: RegistryEntry) : DedupVerdict

        /**
         * 并入：候选属于 [existingKey] 指向的既有同族（同名同源，或别名互指同族）；
         * [merged] 是并入别名、来源与权重后的条目快照，接线层据此覆盖登记表同键条目。
         */
        data class MergedInto(
            val existingKey: String,
            val merged: RegistryEntry,
        ) : DedupVerdict

        /**
         * 并列：归一正条相同但来源不重合，属同名异源；[firstKey] 为既有键、[secondKey]
         * 为候选落键，两键并列留痕。本态不替上层任选一条，须补消歧依据后再挂表。
         */
        data class Conflict(
            val firstKey: String,
            val secondKey: String,
            val head: String,
        ) : DedupVerdict

        /**
         * 拒绝：输入残缺或越界；[reason] 为原因码，[message] 为可回源的中文说明，
         * [rawHead] 留原始正条原文，[rawAliases] 留原始别名表，便于词典侧回查。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawHead: String,
            val rawAliases: List<String>,
        ) : DedupVerdict
    }
}

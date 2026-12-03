package io.legado.app.core.index

/**
 * 名物索引「字母 / 数字首字可达性判定」状态机的键域模型、桶快照、事件、封闭结果与集中阈值
 * （纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定已定序条目名表，「逐键判定 A–Z 与 0–9 中哪些键可达、可达键首条位置、
 * 不可达键清单、空集合 / 非单字符 / 域外字母 / 非字母数字首字 / 条目超上限拒绝」都是封闭规则
 * 判定；本件不做分词、不读时钟、不读写存储、不起线程，不持有视图状态，也不引用平台包与视觉
 * 层包（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。条目去重 / 别名归并 / 分页 /
 * 读音排序仍归既有件，本件只出可达性快照与探针结论。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `AlphaJumpPlanner` / `AlphaJumpState`：按条目名字符首字符分 A–Z 加 `#` 桶，记每组起止
 *   下标，空组跳转先右后左找相邻非空组；本件键域严格限定 A–Z 与 0–9，不造 `#` 兜底桶、不做
 *   相邻兜底跳转，只回答「某键是否可达、首条在第几项」。
 * - `PinyinKeyBuilder` / `PinyinKeyState`：产出词条全拼排序键，口径是读音音节串；本件不读
 *   读音，只看条目首字符的字符域归属。
 * - `IndexHotRanker` / `IndexHotRankState`：按热度分与条目键字典序排活跃榜；本件不排序，
 *   也不剔除冷启动条目。
 *
 * 〔六类边界口径，冻结在本件常量与状态分支处〕
 * 1. 首字集合为空 → 整体拒绝 [RejectReason.EMPTY_ENTRIES]。
 * 2. 请求字母归一后非单字符（空串 / 纯空白 / 多字符）→ [RejectReason.MULTI_CHAR_LETTER]。
 * 3. 请求字母在 A–Z 与 0–9 之外（CJK / 符号 / 西里尔 / 希腊等）→
 *    [RejectReason.OUT_OF_DOMAIN_LETTER]，不归入任何兜底桶。
 * 4. 条目首字非字母数字（纯空白 / CJK / 符号起首）→ [RejectReason.NON_ALNUM_ENTRY]，
 *    整条拒绝，不静默并入兜底桶。
 * 5. 条目数超 [MAX_ENTRIES] 上限 → [RejectReason.ENTRY_OVER_LIMIT]，整条拒绝，不截断尾部。
 * 6. 同字母多条目 → 保输入首现序并入同桶，首条为该桶最早下标，末条为最晚下标，禁随机序。
 *
 * 全件禁 `null` 兜底、禁默认值降级、禁静默降级、禁空白态；每条边界判定都发事件留痕。
 */
object AlphaJumpReachState {

    /**
     * 单批条目数上限。
     *
     * 口径锚点：同包同域既有两件同值 500——
     * `core/src/main/java/io/legado/app/core/index/IndexAliasState.kt:39`
     * `const val MAX_ENTRIES: Int = 500`；
     * `core/src/main/java/io/legado/app/core/index/IndexHotRankState.kt:66`
     * `const val MAX_ENTRIES: Int = 500`。本件沿用同域口径 500；与上两件不同的是超限处理：
     * 本件整条拒绝（不截断尾部条目）。调参只改本常量与对应单测。
     */
    const val MAX_ENTRIES: Int = 500

    /** 字母键全集（大写 A–Z，保序）；键域固定序为 [ALPHABET] 之后接 [DIGITS]。 */
    val ALPHABET: List<String> = ('A'..'Z').map { it.toString() }

    /** 数字键全集（0–9，保序）。 */
    val DIGITS: List<String> = ('0'..'9').map { it.toString() }

    /** 键域固定序全表：A–Z 之后接 0–9；快照清单与探针排位都按本表。 */
    val ORDER: List<String> = ALPHABET + DIGITS

    /**
     * 单键桶快照（不可变纯数据；判定与探针都只读它）。
     *
     * @param key 桶键：[ALPHABET] 中一大写字母，或 [DIGITS] 中一数字。
     * @param startIndex 本桶首条目在入参表中的下标（含，0 起）。
     * @param endIndex 本桶末条目的下一位置（不含）；`count = endIndex - startIndex`。
     * @param count 本桶条目条数；非空桶恒 ≥1。
     */
    data class ReachBucket(
        val key: String,
        val startIndex: Int,
        val endIndex: Int,
        val count: Int,
    ) {
        /** 首条位置（含，0 起）；与 [startIndex] 同值，供可达性结论直读。 */
        val firstIndex: Int get() = startIndex

        /** 末条位置（含）；仅非空桶可读，空桶不存在本字段语义。 */
        val lastIndex: Int get() = endIndex - 1
    }

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 首字集合为空（入参表无任何条目）；无键可判。 */
        EMPTY_ENTRIES,

        /** 条目数超 [MAX_ENTRIES] 上限；整条拒绝，不静默截断尾部条目。 */
        ENTRY_OVER_LIMIT,

        /** 条目首字非字母数字（纯空白 / CJK / 符号起首）；不在本件键域内，整条拒绝。 */
        NON_ALNUM_ENTRY,

        /** 请求字母归一后不是单字符（空串 / 纯空白 / 多字符）；无合法键可查。 */
        MULTI_CHAR_LETTER,

        /** 请求字母在 A–Z 与 0–9 之外（CJK / 符号 / 其他拉丁变体等）；不归入兜底桶。 */
        OUT_OF_DOMAIN_LETTER,
    }

    /**
     * 判定 / 探针事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface ReachEvent {

        /** 条目 [rawName] 归一后落入键 [key]，位置 [index]；[key] 为大写字母或数字。 */
        data class EntryAssigned(val rawName: String, val key: String, val index: Int) : ReachEvent

        /** 条目 [rawName] 在位置 [index] 首字非字母数字，未入任何桶；[reason] 固定为 NON_ALNUM_ENTRY。 */
        data class EntryRejected(val rawName: String, val index: Int, val reason: RejectReason) : ReachEvent

        /** 键 [key] 下有 [count] 条条目，记入可达清单。 */
        data class BucketRecorded(val key: String, val count: Int) : ReachEvent

        /** 键 [key] 下无条目，列入不可达清单。 */
        data class BucketEmptyRecorded(val key: String) : ReachEvent

        /** 判定或探针被拒绝：[reason] 为原因码，[rawRequest] 留原始请求串（空集拒绝时为空串）。 */
        data class ReachRejected(val reason: RejectReason, val rawRequest: String) : ReachEvent
    }

    /**
     * 批量判定快照（不可变）：[buckets] 为非空桶，[reachableKeys] / [unreachableKeys] 按
     * [ORDER] 固定序分别列出可达与不可达键。
     */
    data class ReachSnapshot(
        val buckets: List<ReachBucket>,
        val reachableKeys: List<String>,
        val unreachableKeys: List<String>,
    )

    /**
     * 批量判定封闭两态：可达快照 / 整体拒绝；互斥，禁 `null` 兜底。
     * 两态都带 [events] 事件留痕；拒绝态必须显式给出原因码与说明。
     */
    sealed interface ReachResult {

        /** 本次判定发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<ReachEvent>

        /** 判定通过：[snapshot] 为可达性快照，键域内逐键结论齐备。 */
        data class Reached(
            val snapshot: ReachSnapshot,
            override val events: List<ReachEvent>,
        ) : ReachResult

        /**
         * 整体拒绝：[reason] 为原因码，[message] 为可回源的中文说明；[rawRequest] 留原始
         * 请求串（空集 / 超上限拒绝时为空串）。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawRequest: String,
            override val events: List<ReachEvent>,
        ) : ReachResult
    }

    /**
     * 单字母探针封闭三态：可达（带首条位置与条数）/ 不可达 / 拒绝；互斥，禁 `null` 兜底。
     */
    sealed interface LetterProbe {

        /** 键 [key] 可达：首条位置 [firstIndex]（含，0 起），同桶条数 [count]。 */
        data class Reachable(val key: String, val firstIndex: Int, val count: Int) : LetterProbe

        /** 键不可达：请求 [letter] 对应桶为空；不回退到相邻键。 */
        data class Unreachable(val letter: String) : LetterProbe

        /** 探针请求非法：[reason] 为原因码，[rawRequest] 留原始请求串。 */
        data class Rejected(val reason: RejectReason, val rawRequest: String) : LetterProbe
    }
}

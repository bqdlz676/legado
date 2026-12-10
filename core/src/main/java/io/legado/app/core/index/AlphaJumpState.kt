package io.legado.app.core.index

/**
 * 名物索引「首字母分组桶 + 空组跳过 + 跳转落点偏移」状态机的分组模型、事件、封闭状态与集中阈值
 * （纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：条目集合经 WB15 去重、WB39 别名归并、WB44 分页窗口落成稳定顺序后，
 * 「按条目名首字符分字母桶、记每组起止下标与条数、空组列入清单、点按字母跳到该组起始偏移、
 * 目标组为空时落到相邻非空组并回报实际字母、非法字母与空集拒绝」都是封闭规则判定；本件不做分词、
 * 不读时钟、不读写存储、不起线程，不持有任何视图状态，也不引用平台包与视觉层包（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。条目去重 / 别名归并 / 分页仍归既有三件，
 * 本件只出分组快照与跳转结论。
 *
 * 〔与既有 WB 件分工，W22 冲突矩阵〕
 * - WB15 `IndexDedupState` / `IndexDeduper`：同名去重与同族并列，单位是「条目身份」，不管字母桶。
 * - WB39 `IndexAliasState` / `IndexAliasMerger`：别名归一挂主与三键排序，单位是「主条目归并」，
 *   不产出可跳转的字母节。
 * - WB44 `IndexPageWindowState` / `IndexPageWindow`：分页窗口与预取区间，单位是「页码 / 偏移区间」，
 *   不决定条目落在哪一字母节。
 * - 本件：把已定序条目表切成 A–Z 加 `#` 的字母节，记录每节下标区间，并回答「点这个字母落在哪」。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 桶序固定：A–Z 顺序排满，`#` 桶压轴；非 ASCII 拉丁字母（CJK / 西里尔 / 希腊等）、数字、符号、
 *   纯空白起首一律入 `#`，不另造其他桶键。
 * - 空组：A–Z（及 `#`）下无条目时列入 [Grouped.emptyGroups]，跳转不静默停在空组。
 * - 空组跳转：先向右找下一非空组；右侧无则向左找上一非空组；落点必须回报实际字母与起始偏移。
 * - 非法请求字母：归一后非单字符（空串 / 纯空白 / 多字符）拒绝；条目集为空拒绝；禁 `null` 兜底、
 *   禁静默降级、禁空白态。
 */
object AlphaJumpState {

    /**
     * 非字母兜底桶键：所有非 ASCII 拉丁字母起首的条目统一落此桶。
     *
     * 口径锚点：`docs/数据-词库格式与索引-20261202.md:12`「无词级读音入 `__none__` 桶」、
     * 同文 :23「字母桶 + `__none__`」双桶口径；本件把无归属桶符号记为 `#`（移动端索引节惯例：
     * 非字母节显示为 #）。规格切片 01–27 无索引页字母分组逐字条文，`#` 符号为兜底取值。
     */
    const val HASH_BUCKET: String = "#"

    /**
     * 字母桶键全集（大写 A–Z，保序）；桶序固定为 [ALPHABET] 之后接 [HASH_BUCKET]。
     *
     * 口径锚点同上：字母桶 + 兜底桶双桶见 `docs/数据-词库格式与索引-20261202.md:23`；该文拼音桶
     * 为 23 个声母，本件按条目名首字符分 26 个拉丁字母桶，属另一套口径（按字符不按读音），
     * 规格无逐字条文，26 字母为兜底取值。
     */
    val ALPHABET: List<String> = ('A'..'Z').map { it.toString() }

    /**
     * 单个字母桶快照（不可变纯数据；分组与跳转都只读它）。
     *
     * @param key 桶键：[ALPHABET] 中一大写字母，或 [HASH_BUCKET]。
     * @param startIndex 本组首条目在入参表中的下标（含，0 起）。
     * @param endIndex 本组末条目的下一位置（不含）；`count = endIndex - startIndex`。
     * @param count 本组条目条数；非空桶恒 ≥1。
     */
    data class AlphaGroup(
        val key: String,
        val startIndex: Int,
        val endIndex: Int,
        val count: Int,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 请求字母归一后不是单字符（空串 / 纯空白 / 多字符）；无合法桶可查。 */
        INVALID_LETTER,

        /** 条目集为空（入参表无任何条目）；无桶可建。 */
        EMPTY_ENTRIES,
    }

    /**
     * 分组 / 跳转事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface AlphaJumpEvent {

        /** 条目 [rawName] 归一后落入桶 [key]；[key] 为大写字母或 [HASH_BUCKET]。 */
        data class EntryAssigned(val rawName: String, val key: String) : AlphaJumpEvent

        /** 条目 [rawName] 归一后为纯空白，无可取首字符，未入任何桶。 */
        data class EntryBlank(val rawName: String) : AlphaJumpEvent

        /** 桶 [key] 下无条目，列入空组清单；跳转时须跳过本组。 */
        data class EmptyGroupRecorded(val key: String) : AlphaJumpEvent

        /** 请求 [requested] 为空组，向右落到下一非空组 [actual]；[offset] 为其起始下标。 */
        data class FallbackToNext(
            val requested: String,
            val actual: String,
            val offset: Int,
        ) : AlphaJumpEvent

        /** 请求 [requested] 为空组，右侧无可用，向左落到上一非空组 [actual]；[offset] 为其起始下标。 */
        data class FallbackToPrev(
            val requested: String,
            val actual: String,
            val offset: Int,
        ) : AlphaJumpEvent

        /** 分组或跳转被拒绝：[reason] 为原因码，[rawRequest] 留原始请求串（空集拒绝时为空串）。 */
        data class JumpRejected(val reason: RejectReason, val rawRequest: String) : AlphaJumpEvent
    }

    /**
     * 分组 / 跳转封闭五态：空 / 已分组 / 跳转命中 / 相邻非空兜底 / 拒绝；互斥，禁 `null` 兜底。
     * 各态都带 [events] 事件留痕；兜底落点必须显式给出实际字母与偏移，不允许只给计数不给落点。
     */
    sealed interface AlphaJumpResult {

        /** 本次分组或跳转发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<AlphaJumpEvent>

        /**
         * 空：状态机尚未载入条目，或载入条目归一后全为纯空白、无可分桶；与 [Rejected] 区分——
         * 空是合法的空白内容形态，拒绝是非法输入。
         */
        data class Empty(override val events: List<AlphaJumpEvent>) : AlphaJumpResult

        /**
         * 已分组：[groups] 按 A–Z 后接 `#` 固定序排列的非空桶快照；[groupCount] 为非空桶数；
         * [emptyGroups] 为无条目桶键清单（同固定序）。
         */
        data class Grouped(
            val groups: List<AlphaGroup>,
            val groupCount: Int,
            val emptyGroups: List<String>,
            override val events: List<AlphaJumpEvent>,
        ) : AlphaJumpResult

        /**
         * 跳转命中：请求字母对应非空桶，落点 [offset] 为该组起始下标（含）；[letter] 为实际桶键。
         */
        data class JumpHit(
            val letter: String,
            val offset: Int,
            override val events: List<AlphaJumpEvent>,
        ) : AlphaJumpResult

        /**
         * 相邻非空兜底：请求 [requestedLetter] 为空组，自动落到非空组 [actualLetter]，
         * [offset] 为实际组起始下标；方向由对应事件（[AlphaJumpEvent.FallbackToNext] /
         * [AlphaJumpEvent.FallbackToPrev]）留痕。
         */
        data class JumpAdjacent(
            val requestedLetter: String,
            val actualLetter: String,
            val offset: Int,
            override val events: List<AlphaJumpEvent>,
        ) : AlphaJumpResult

        /**
         * 拒绝：[reason] 为原因码，[message] 为可回源的中文说明；[rawRequest] 留原始请求串
         * （空集拒绝时为空串）。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawRequest: String,
            override val events: List<AlphaJumpEvent>,
        ) : AlphaJumpResult
    }
}

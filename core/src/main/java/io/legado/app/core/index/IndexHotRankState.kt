package io.legado.app.core.index

/**
 * 名物索引「按条目浏览次数与最近访问时刻算热度分、按热度降序排、低于阈值条目进冷启动剔除集
 * 并回报剔除数」状态机的条目统计模型、裁决 sealed、处理事件与集中阈值（纯 JVM 内核件，
 * 零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批条目的浏览次数与最近访问时刻，「计数为负 / 时刻非法 / 条目数超上限 /
 * 阈值非正」都是封闭规则判定，热度分、时效衰减、冷启动剔除与稳定排序也不依赖视图状态；本件不做
 * 分词、不读时钟（参考时刻由接线层注入）、不读写存储、不起线程，也不引用平台包与视觉层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。访问统计的采集与持久化归后置接线层，
 * 本件只出结论快照与事件留痕。
 *
 * 〔与同包既有件的分工，W22 冲突矩阵〕
 * - `CrossRefBuilder` / `CrossRefState`：管条目之间的引用边、悬空与环路径，单位是「边」，
 *   不按访问活跃度排序；本件只在已定条目集合上算热度分，不解析引用关系。
 * - `AlphaJumpPlanner` / `AlphaJumpState`：按首字符分桶记起止下标，单位是「字母组」，
 *   分组键是条目名字符；本件排序键是热度分 + 条目键字典序，不做字母分桶。
 * - `IndexSynonymAggregator` / `IndexAliasMerger`：把别名 / 同义写法归并到同一词条键，
 *   单位是「词条身份归并」；本件在归并后的稳定条目上排活跃序，不重复实现别名裁决。
 * - `core/sort/ShelfSortPlanner`：书架六键排序（最近阅读 / 加入时间 / 书名 / 作者 / 进度 /
 *   手序），域是书架清单；本件域是名物索引条目热度榜，两套排序键不互认。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 热度分 = 浏览次数 × 时效权重（0–100 整数）/ 100，整数化后比较；低于 [DEFAULT_MIN_HOT_SCORE]
 *   进冷启动剔除集，剔除条数必须显式回报，禁静默丢弃。
 * - 同分时按条目键字典序升序稳定并列，不依赖 hash 序、不依赖输入首现序之外的任何随机序。
 * - 越界输入一律落封闭 [HotRankResult.Rejected] 分支并带原因码；禁 `null` 兜底、禁默认值降级、
 *   禁空白态。
 */
object IndexHotRankState {

    /**
     * 热度阈值默认值（兜底取值，规格切片与词库格式文档均无「索引条目热度分阈值」逐字条文）。
     *
     * 兜底理由：热度分 = 浏览次数 × 时效权重（0–100）整数化；取 1 表示窗口内至少被访问一次的
     * 条目才留榜，0 分条目进冷启动剔除集；取 0 会让无访问条目也留榜，取过高会误剔单次访问。
     * 接线层可在 [IndexHotRanker.rank] 入参另传阈值，本常量只是默认值。调参只改本常量与对应单测。
     */
    const val DEFAULT_MIN_HOT_SCORE: Int = 1

    /**
     * 时效衰减窗口（毫秒）：距参考时刻超过本窗口的访问记录权重线性衰减，第二个窗口末尾归零。
     *
     * 口径锚点：`core/src/main/java/io/legado/app/core/tagcloud/TagCloudLayout.kt:79`
     * 「近 30 天打开次数」；本件复用同一活跃口径，窗口取 30 天。调参只改本常量与对应单测。
     */
    const val RECENCY_WINDOW_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

    /**
     * 取前 N 默认条数（兜底取值，规格切片无「索引热度榜首屏条数」逐字条文）。
     *
     * 兜底理由：索引首屏可见条目量级对齐同包分页窗口下限
     * （`core/src/main/java/io/legado/app/core/index/IndexPageWindowState.kt:29`
     * `PAGE_SIZE_MIN = 20`）；取 20 覆盖常规一屏分组浏览，超出条数由截断留痕回报，不静默丢弃。
     * 接线层可在 [IndexHotRanker.rank] 入参另传 topN。
     */
    const val DEFAULT_TOP_N: Int = 20

    /**
     * 单批参与热度排序的条目数上限（兜底取值，规格切片无「索引单批排序条目数上限」逐字条文）。
     *
     * 兜底理由：单批热度榜是索引页局部榜单，500 条覆盖一屏分组的宽余量；超出即疑批次串号或
     * 跨条混入，整条拒绝并在拒绝态留痕，不静默截断。调参只改本常量与对应单测。
     */
    const val MAX_ENTRIES: Int = 500

    /**
     * 待排序的条目统计快照（不可变纯数据；排序纯函数只读它，不就地改任何字段）。
     *
     * @param entryKey 条目键原文；归一后为空串（空串 / 纯空白）则落 [RejectReason.EMPTY_KEY]。
     * @param visitCount 浏览次数；负数落 [RejectReason.NEGATIVE_VISIT_COUNT]，不钳零兜底。
     * @param lastVisitAtMillis 最近访问时刻（毫秒时间戳）；负数落 [RejectReason.ILLEGAL_TIMESTAMP]。
     */
    data class EntryStat(
        val entryKey: String,
        val visitCount: Long,
        val lastVisitAtMillis: Long,
    )

    /**
     * 上榜条目快照（不可变；榜单展示与回挂都基于本结构）。
     *
     * @param entryKey 条目键原文；同分时按本键字典序升序稳定并列。
     * @param score 热度分整数：浏览次数 × 时效权重 / 100，整数化后比较。
     * @param visitCount 原始浏览次数，随快照带回供上层核对，不在本结构内改写。
     * @param lastVisitAtMillis 原始最近访问时刻，随快照带回。
     */
    data class RankedEntry(
        val entryKey: String,
        val score: Int,
        val visitCount: Long,
        val lastVisitAtMillis: Long,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 条目键归一后为空（空串 / 纯空白）；无任何可排序的条目身份。 */
        EMPTY_KEY,

        /** 浏览次数为负；计数不可为负，整条拒绝，不钳零兜底成 0 次访问。 */
        NEGATIVE_VISIT_COUNT,

        /** 时刻非法：最近访问时刻为负；时间戳不可为负，整条拒绝。 */
        ILLEGAL_TIMESTAMP,

        /** 单批条目数超 [MAX_ENTRIES] 上限；整条拒绝，不静默截断尾部条目。 */
        ENTRY_OVER_LIMIT,

        /** 热度阈值非正（≤0）；阈值必须为正整数，整条拒绝，不钳到默认值。 */
        NON_POSITIVE_THRESHOLD,

        /** 取前 N 条数非正（≤0）；topN 必须为正整数，整条拒绝，不静默钳到默认值。 */
        INVALID_TOP_N,

        /** 参考时刻非法：接线层注入的当前参考时刻为负；排序无法算时效年龄，整条拒绝。 */
        INVALID_REFERENCE_TIME,
    }

    /**
     * 热度排序事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface HotRankEvent {

        /** 条目键归一后为空，条目未入排序表；[rawKey] 留原始条目键原文。 */
        data class KeyBlank(val rawKey: String) : HotRankEvent

        /** 浏览次数 [count] 为负，整条拒绝；[entryKey] 留原始条目键。 */
        data class VisitCountNegative(val entryKey: String, val count: Long) : HotRankEvent

        /** 访问时刻 [millis] 为负（非法），整条拒绝；[entryKey] 留原始条目键。 */
        data class TimestampIllegal(val entryKey: String, val millis: Long) : HotRankEvent

        /** 单批条目数 [entryCount] 超上限 [cap]；整条拒绝。 */
        data class OverLimit(val entryCount: Int, val cap: Int) : HotRankEvent

        /** 热度阈值 [value] 非正；整条拒绝，不钳到默认阈值。 */
        data class ThresholdInvalid(val value: Int) : HotRankEvent

        /** topN [value] 非正；整条拒绝，不钳到默认条数。 */
        data class TopNInvalid(val value: Int) : HotRankEvent

        /** 参考时刻 [nowMillis] 为负；整条拒绝。 */
        data class ReferenceTimeIllegal(val nowMillis: Long) : HotRankEvent

        /** 条目 [entryKey] 计分通过：热度分 [score]、浏览次数 [visitCount]、时效权重 [weight]。 */
        data class EntryScored(
            val entryKey: String,
            val score: Int,
            val visitCount: Long,
            val weight: Int,
        ) : HotRankEvent

        /** 条目 [entryKey] 热度分 [score] 低于阈值 [threshold]，进冷启动剔除集；剔除数须显式回报。 */
        data class EntryCold(val entryKey: String, val score: Int, val threshold: Int) : HotRankEvent

        /** 本批收口：留榜 [kept] 条、冷启动剔除 [removed] 条、取前 [topN] 条。 */
        data class RankedBatch(val kept: Int, val removed: Int, val topN: Int) : HotRankEvent
    }

    /**
     * 热度排序封闭三态：已排序（携带前 N 条与剔除条数）/ 全部剔除（都低于阈值）/ 整体拒绝；
     * 互斥，禁 `null` 兜底。各态都带 [events] 事件留痕；冷启动剔除条目数必须显式列出计数，
     * 不允许只给榜单不给剔除数。
     */
    sealed interface HotRankResult {

        /** 本次排序过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<HotRankEvent>

        /**
         * 已排序：至少一条留榜；[top] 为热度降序（同分按键字典序升序）后的前 [topN] 条，
         * [removedCount] 为低于阈值进冷启动剔除集的条数，[truncatedCount] 为留榜后超出 topN
         * 被截断的条数（与冷启动剔除分开记账，禁混为一谈）。
         */
        data class Ranked(
            val top: List<RankedEntry>,
            val removedCount: Int,
            val truncatedCount: Int,
            override val events: List<HotRankEvent>,
        ) : HotRankResult

        /**
         * 全部剔除：本批条目热度分全部低于阈值，无一条留榜；[removedCount] 等于本批条目数，
         * 冷启动剔除集即整批，禁静默降级成空榜单而不计数。
         */
        data class AllCold(
            val removedCount: Int,
            override val events: List<HotRankEvent>,
        ) : HotRankResult

        /**
         * 整体拒绝：无任何可排序条目；[reason] 为原因码，[message] 为可回源的中文说明，
         * [offendingKey] 留触发拒绝的条目键（配置类拒绝为空串）便于上层回查。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val offendingKey: String,
            override val events: List<HotRankEvent>,
        ) : HotRankResult
    }
}

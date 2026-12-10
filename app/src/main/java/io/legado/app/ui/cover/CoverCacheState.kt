package io.legado.app.ui.cover

/**
 * 封面图缓存命中与失效判定的模型层：条目模型、集中阈值、拒绝原因码、淘汰计划族与
 * 结论族（纯 Kotlin，零 android / androidx 与 ui 反向依赖，可纯 JVM 单测）。
 *
 * 为什么存在：书架格复用封面图时，接线层需要先回答「这张封面在不在缓存、在的话过没过期、
 * 要不要复用、回填前该清掉谁」。若用可空条目加布尔标志承载，容量为 0 / 为负、空缓存、
 * 同键重复存入、过期时间缺失、访问次数超上限这些边界会藏进默认值兜底；本件把每个出口
 * 钉成 sealed 分支，消费方按态穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、阈值、原因码与结论族；命中 / 未命中 / 淘汰的裁决规则见
 * [CoverCachePlanner]。本件不联网、不读系统时钟、不持定位图句柄与视图类型；真实缓存的
 * 落盘、解码与回填归后续接线单，本件不出位图、不做 IO。
 *
 * 〔口径冻结〕
 * - 时间字段一律毫秒 [Long]；计数 / 容量为 [Int]，两类不混算、不互比。
 * - 边界全部 sealed：容量非法、键空白、过期时间缺失、计数越界各有封闭分支；禁 `null`、
 *   禁默认值兜底、禁静默降级、禁空白态。
 * - 淘汰次序确定：按最近使用时序升序（最久未用在前），时序并列按键字典序兜底，不依赖
 *   hash 表迭代序，同输入两次裁决逐序一致。
 */

/**
 * 封面缓存集中阈值：容量下限与访问次数硬顶只在此处出现一次，改口径只改本对象，
 * 不在规划器与调用方散落魔法数（W21）。
 */
object CoverCacheLimits {

    /**
     * 缓存容量下限（条目数，含本阈值合法）；容量 0 一条都容纳不下，属配置非法，整案落
     * [CoverCacheDecision.Rejected]，不按空缓存静默兜底。
     *
     * 兜底口径：规格切片未给封面缓存容量细则；下限取 1，参照同类缓存口径
     * `core/src/main/java/io/legado/app/core/dict/DictCacheState.kt:19`
     * `DictCacheLimits.MIN_CAPACITY = 1`。
     */
    const val MIN_CAPACITY: Int = 1

    /**
     * 单条缓存条目访问次数硬顶；超出整案落 [CoverCacheDecision.Rejected]，不截断、不
     * 猜默认计数。
     *
     * 兜底口径：规格切片未给访问次数上限；取 999——访问计数只用于留痕与淘汰参照，三位
     * 整数量级足以覆盖单轮书架浏览，又挡住计数灌入异常大数撑爆判定。B 段对齐实测样本
     * 后只改本常量一处。
     */
    const val MAX_ACCESS_COUNT: Int = 999
}

/**
 * 单条封面缓存记录：缓存键 + 是否带失效时点 + 失效时点 + 访问次数 + 最近使用时序。
 *
 * 〔分工〕本件只承载判定输入快照内的一条记录；键归一、位图解码、落盘持久化归接线层与
 * 后续端口单，本件不引用上述任一符号。
 *
 * @param key 缓存键（封面图来源标识；归一规则由接线层负责，本件只做相等比较）
 * @param expires 是否带失效时点；`false` 表示永久有效，[expireAtMs] 被忽略
 * @param expireAtMs 失效时点（毫秒，[Long]）；[expires] 为真时必须 > 0，≤0 属过期时间缺失
 * @param accessCount 自入缓存起被访问次数；非负，超 [CoverCacheLimits.MAX_ACCESS_COUNT] 拒绝
 * @param lastUsedMs 最近使用逻辑时序（毫秒，[Long]）；LRU 淘汰排序主依据，并列按键字典序兜底
 */
data class CoverCacheEntry(
    val key: String,
    val expires: Boolean,
    val expireAtMs: Long,
    val accessCount: Int,
    val lastUsedMs: Long,
)

/**
 * 缓存拒绝原因封闭枚举；新增原因必须同步更新规划器校验顺序、结论留痕与单测覆盖。
 *
 * @property label 中文原因标签，写进拒绝明细供回源核对
 */
enum class CoverCacheRejectReason(
    val label: String,
) {

    /** 容量为 0：一条都容纳不下，属配置非法，不按空缓存静默兜底。 */
    ZERO_CAPACITY("容量为 0"),

    /** 容量为负：负数不是合法容量口径，不静默钳制到下限。 */
    NEGATIVE_CAPACITY("容量为负"),

    /** 同键重复存入：快照内同一键出现两次，不静默合并，交上层去重后再判。 */
    DUPLICATE_KEY("同键重复存入"),

    /** 过期时间缺失：声明带失效时点但失效时点 ≤ 0，不猜默认时点。 */
    MISSING_EXPIRY("过期时间缺失"),

    /** 访问次数超上限：计数超 [CoverCacheLimits.MAX_ACCESS_COUNT]，不截断不静默降级。 */
    ACCESS_COUNT_OVER_CAP("访问次数超上限"),

    /** 缓存键为空：去空白后为空串，无法定位封面条目。 */
    BLANK_KEY("缓存键为空"),

    /** 访问次数为负：负数不是合法计数口径，不静默归零。 */
    NEGATIVE_ACCESS_COUNT("访问次数为负"),
}

/**
 * 回填前淘汰计划族：清过期项与按最久未用淘汰的待逐键清单；两表均按确定序排列。
 *
 * 次序口径：过期项按最近使用时序升序、并列按键字典序；LRU 待逐键同序。空表表示该类
 * 未发生；[None] 表示本次回填无需淘汰任何条目。
 */
sealed interface CoverCacheEviction {

    /** 无需淘汰：缓存为空或存活条目数未达容量，回填不触发清退。 */
    object None : CoverCacheEviction

    /**
     * 淘汰计划：先清到点失效项，再按最久未用序为回填预留空位。
     *
     * @property expiredKeys 到点失效待清键（确定序）
     * @property lruVictimKeys 容量已满时按 LRU 序待逐键（确定序；未超容为空表）
     */
    data class Plan(
        val expiredKeys: List<String>,
        val lruVictimKeys: List<String>,
    ) : CoverCacheEviction
}

/**
 * 缓存判定结论族（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空表兜底）。
 *
 * 三态互斥：
 * - [Hit]：命中既有条目且未到失效时点，直接复用；
 * - [Miss]：键不在缓存，或命中条目已过期不复用；携带回填前淘汰计划；
 * - [Rejected]：容量非法 / 条目脏数据，整案不改缓存，原始条目序列只读回带留痕。
 */
sealed interface CoverCacheDecision {

    /**
     * 命中复用态：条目在缓存内且未过期，接线层可直接复用，不改条目次序与计数。
     *
     * @property entry 命中的缓存条目（原样回带，未改写）
     * @property reason 人读说明，写清命中口径与复用结论
     */
    data class Hit(
        val entry: CoverCacheEntry,
        val reason: String,
    ) : CoverCacheDecision

    /**
     * 未命中态：键不在缓存，或命中条目已到点失效不复用；携带回填前淘汰计划。
     *
     * @property requestedKey 请求判定的缓存键
     * @property eviction 回填前淘汰计划（清过期项 / LRU 待逐键）
     * @property reason 人读说明，写清未命中或失效依据
     */
    data class Miss(
        val requestedKey: String,
        val eviction: CoverCacheEviction,
        val reason: String,
    ) : CoverCacheDecision

    /**
     * 拒绝态：容量非法或条目脏数据；整案不做改动，原始条目序列只读回带，交上游修正输入，
     * 不猜意图、不降级成默认条目。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一道闸与口径
     * @property retainedEntries 拒绝前的条目序列（只读回带，未改写、未去重）
     */
    data class Rejected(
        val reason: CoverCacheRejectReason,
        val message: String,
        val retainedEntries: List<CoverCacheEntry>,
    ) : CoverCacheDecision
}

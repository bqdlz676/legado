package io.legado.app.core.dict

/**
 * 词典查询缓存的阈值集中处：容量上下限与键长上限只在此处出现一次，
 * 改口径只改本对象，不在策略件与调用方散落魔法数（W21）。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */
object DictCacheLimits {

    /**
     * 缓存容量下限（条目数，含本阈值合法）；容量 0 无法容纳条目，属配置非法，整案落
     * [DictCacheState.Rejected]，不按 0 容量静默兜底。
     *
     * 锚点：WB52 任务书「容量 1..200 钳制，容量为 0 拒绝」；下限取 1 参照
     * `core/compute/GlyphMetricsCache.kt:274` `MIN_CACHE_CAPACITY = 1` 同类兜底口径。
     */
    const val MIN_CAPACITY: Int = 1

    /**
     * 缓存容量上限（条目数，含本阈值合法）；超出整案落 [DictCacheState.Rejected]，
     * 不静默缩容、不猜默认容量。
     *
     * 锚点：WB52 任务书「容量 1..200 钳制」。规格切片未给词典缓存容量上限；兜底理由：
     * 200 与同域候选聚合上限同量级——`core/dict/DictCandidateState.kt:21`
     * `DictCandidateLimits.MAX_CANDIDATES = 200`，单章待查词条量级相当，既挡住极端
     * 词典一次性灌入数千条撑爆缓存，又不至于把常用词条过早逐出。
     */
    const val MAX_CAPACITY: Int = 200

    /**
     * 归一后缓存键允许的最大字符数；超出整案落 [DictCacheState.Rejected]，
     * 不静默截断、不猜意图。
     *
     * 锚点：对齐查词链 ui 侧 `app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77`
     * `DictLookupLimits.MAX_QUERY_LENGTH = 60`。core 侧不反向依赖 ui 包，故常量在
     * 本件独立定义；接线期若 ui 侧改上限，本件需同步。
     */
    const val MAX_KEY_LENGTH: Int = 60
}

/**
 * 单条缓存词条：归一后键 + 原始词条写法 + 释义摘要 + 命中次数 + 入缓存逻辑时序。
 *
 * 〔分工〕本件只承载缓存快照内的一条记录；查词请求、释义展开、历史栈归 ui/dict 侧
 * 与同包其他件，本件不引用上述任一符号。
 *
 * @param key 归一后的缓存键（去空白 + 全角转半角 + 大小写折叠）；同名 / 大小写差异落到同一键
 * @param rawTerm 词条原始写法（裁首尾空白后），供展示层回显
 * @param summary 释义摘要文本；长释义的裁剪归上层，本件只存摘要串
 * @param hitCount 自入缓存起被命中的次数；重写覆盖不增命中次数，命中查询才累加
 * @param insertedAt 入缓存逻辑时序（单调递增序号，不读系统时钟）；同批并列逐出时按键字典序兜底
 */
data class DictCacheEntry(
    val key: String,
    val rawTerm: String,
    val summary: String,
    val hitCount: Int,
    val insertedAt: Long,
)

/**
 * 缓存不可变快照：容量 + 按最近使用度排序的条目序列 + 下一条目入缓存序号。
 *
 * 〔次序口径〕[entries] 头 = 最近使用（MRU），尾 = 最久未用（LRU）；命中 / 重写把条目
 * 提到头，逐出从头的反面（尾）取。快照不可变，策略函数返回新快照，不就地改旧件。
 *
 * @param capacity 合法容量（[DictCacheLimits.MIN_CAPACITY]..[DictCacheLimits.MAX_CAPACITY]）
 * @param entries 存活条目，MRU → LRU 次序；空序列即空缓存
 * @param nextSeq 下一条目入缓存时占用的逻辑时序号；随插入单调递增，逐出不回退
 */
data class DictCacheSnapshot(
    val capacity: Int,
    val entries: List<DictCacheEntry>,
    val nextSeq: Long,
)

/** 缓存拒绝原因封闭枚举；新增原因必须同步更新策略校验顺序、事件留痕与单测覆盖。 */
enum class DictCacheRejectionReason(
    /** 中文原因标签，写进拒绝明细供回源核对。 */
    val label: String,
) {
    /** 容量为 0：一条都容纳不下，属配置非法，不按空缓存静默兜底。 */
    CapacityZero("容量为 0"),

    /** 容量越界：小于下限（负容量）或大于 [DictCacheLimits.MAX_CAPACITY]，不静默钳制。 */
    CapacityOutOfRange("容量越界"),

    /** 键空：归一后为空白，无法定位词条。 */
    KeyBlank("空键"),

    /** 键超长：归一后长度超 [DictCacheLimits.MAX_KEY_LENGTH]。 */
    KeyTooLong("键超长"),
}

/**
 * 缓存操作事件留痕：写入 / 命中提升 / 逐出 / 未命中 / 拒绝逐条记录；
 * 字段为空列表表示该类未发生。
 */
sealed interface DictCacheEvent {

    /** 新词条入缓存：记下归一键与原始写法。 */
    data class Stored(
        val key: String,
        val rawTerm: String,
    ) : DictCacheEvent

    /** 命中提升：条目已从原位提到最近使用位；[newRank] 为提升后的序位（0 = 最近）。 */
    data class Promoted(
        val key: String,
        val newRank: Int,
    ) : DictCacheEvent

    /** 同键重写：旧值被新摘要覆盖，条数不增；条目同时提到最近使用位。 */
    data class Overwritten(
        val key: String,
    ) : DictCacheEvent

    /** 超容量逐出：记下被逐归一键与依据；逐出是显式策略，不在内核里静默丢弃。 */
    data class EvictedEntry(
        val evictedKey: String,
        val reason: String,
    ) : DictCacheEvent

    /** 查询未命中：键不在缓存；缓存内容与次序不变，供上层回填判定。 */
    data class Miss(
        val key: String,
    ) : DictCacheEvent

    /** 拒绝：记下原因分类与出问题的原始词（可能为 `null` / 空白）。 */
    data class Rejected(
        val reason: DictCacheRejectionReason,
        val rawTerm: String?,
    ) : DictCacheEvent
}

/**
 * 缓存结论（sealed 五态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 五态互斥：
 * - [Empty]：合法容量下缓存尚无条目；
 * - [Populated]：写入 / 未命中后缓存非空，携带条数、容量与条目序列；
 * - [Promoted]：命中既有词条，条目提到最近使用位，携带键与新序位；
 * - [Evicted]：写入触发超容量逐出，携带被逐键与原因；
 * - [Rejected]：容量非法 / 空键 / 键超长，整案不做改动，逐条带原因。
 */
sealed interface DictCacheState {

    /**
     * 空态：容量合法但缓存尚无条目。带原因，不返回空 list 让上层自行猜。
     *
     * @param reason 空态原因（中文短句）。
     * @param snapshot 当前缓存快照（0 条目）。
     */
    data class Empty(
        val reason: String,
        val snapshot: DictCacheSnapshot,
    ) : DictCacheState

    /**
     * 有缓存态：写入成功或查询未命中后，缓存非空；次序为 MRU → LRU。
     *
     * @param entryCount 存活条数，与 [entries] 长度一致。
     * @param capacity 缓存容量上限。
     * @param entries 存活条目，MRU → LRU 次序（稳定，不依赖 hash 序）。
     * @param snapshot 本次操作后的缓存快照。
     * @param events 全过程留痕事件清单。
     */
    data class Populated(
        val entryCount: Int,
        val capacity: Int,
        val entries: List<DictCacheEntry>,
        val snapshot: DictCacheSnapshot,
        val events: List<DictCacheEvent>,
    ) : DictCacheState

    /**
     * 命中提升态：查询命中既有词条，命中次数累加并提到最近使用位（序位 0）。
     *
     * @param key 被命中的归一键。
     * @param newRank 提升后的序位；0 表示最近使用位。
     * @param entryCount 存活条数。
     * @param capacity 缓存容量上限。
     * @param entries 提升后的条目序列，MRU → LRU。
     * @param snapshot 本次操作后的缓存快照。
     * @param events 全过程留痕事件清单（含 [DictCacheEvent.Promoted]）。
     */
    data class Promoted(
        val key: String,
        val newRank: Int,
        val entryCount: Int,
        val capacity: Int,
        val entries: List<DictCacheEntry>,
        val snapshot: DictCacheSnapshot,
        val events: List<DictCacheEvent>,
    ) : DictCacheState

    /**
     * 淘汰态：新词条写入时缓存已满，按最久未用序逐出一名条目后再入新词条。
     *
     * @param evictedKey 被逐出条目的归一键；逐出事实显式留痕，不静默丢。
     * @param reason 逐出依据（中文短句，含容量 / 被逐键 / 逐出策略）。
     * @param entryCount 逐出并回填后的存活条数（等于容量）。
     * @param capacity 缓存容量上限。
     * @param entries 逐出回填后的条目序列，MRU → LRU。
     * @param snapshot 本次操作后的缓存快照。
     * @param events 全过程留痕事件清单（含 [DictCacheEvent.EvictedEntry]）。
     */
    data class Evicted(
        val evictedKey: String,
        val reason: String,
        val entryCount: Int,
        val capacity: Int,
        val entries: List<DictCacheEntry>,
        val snapshot: DictCacheSnapshot,
        val events: List<DictCacheEvent>,
    ) : DictCacheState

    /**
     * 拒绝态：容量非法 / 空键 / 键超长；整案不改缓存，逐条记下标，交上游修正输入，
     * 不猜意图、不降级成默认条目。
     *
     * @param reason 整案拒绝原因概述。
     * @param offense 逐条非法记录（原因分类 / 原始词 / 明细）；容量非法时原始词为 `null`。
     * @param snapshot 拒绝前的缓存快照；容量非法、尚无快照时为 `null`。
     * @param events 全过程留痕事件清单（含 [DictCacheEvent.Rejected]）。
     */
    data class Rejected(
        val reason: String,
        val offense: DictCacheOffense?,
        val snapshot: DictCacheSnapshot?,
        val events: List<DictCacheEvent>,
    ) : DictCacheState
}

/** 拒绝逐条记录：定位到原因分类、原始词与明细，供上游核对脏配置 / 脏输入。 */
data class DictCacheOffense(
    val reason: DictCacheRejectionReason,
    val rawTerm: String?,
    val detail: String,
)

package io.legado.app.ui.font

/**
 * 字体缓存淘汰状态机：阈值常量、缓存项快照、输入事件与封闭结论分型（WB178）。
 *
 * 为什么存在：已加载字体在进程内按字节占用与使用频次留痕；超容量 / 超项数上限时，
 * 由 [FontCacheEvictor] 按「使用次数升序、次数相同按最后使用时刻升序」排出淘汰名单。
 * 本件只收口数据模型、阈值与 sealed 分型；不读文件系统、不碰 Android 类型、不持有
 * 全局缓存实例。
 *
 * 分域边界（与同包既有件不重叠）：
 *  - 子集化预算归 [FontSubsetBudgeter]（单子集 ≤200KB 红线）；
 *  - 加载回退链归 [FontFallbackMachine]；
 *  - 列表过滤与窗口规划归 [FontListFilter] / [FontListWindowPlanner]；
 *  - 本件只管「每项字体的字节占用、使用计数、最后使用时刻」与超容量淘汰名单。
 */
object FontCacheDefaults {

    /**
     * 缓存总容量兜底默认值（字节）：600KB。
     *
     * 锚点判断：规格只给单子集红线「字体子集 ≤200KB」（`docs/落文-规矩总纲.md:51`、
     * `docs/落文-规格切片/切片-14-字体系统.md:7`），未给进程内字体缓存总容量；200KB 是
     * 单个子集的打包红线，不能硬套成缓存总容量。兜底口径：正文 / 标题两个 200KB 级子集
     * + 数字 20KB 极小子集（见 [FontRole]），再加约一成五余量，取 600KB；B 段可按真机
     * 内存样本复核，调用方也可在 [FontCacheEvictor.evict] 入参显式覆盖。
     */
    const val DEFAULT_CAPACITY_BYTES: Long = 600L * 1024

    /**
     * 缓存项数上限兜底默认值：12 项。
     *
     * 锚点判断：规格未给字体缓存项数上限。兜底口径：[FontRole] 共 5 个角色，每角色至多
     * 保留主候选 + 回退候选 2 项，再加 2 个预览临时项，5×2+2=12；B 段可按实测候选数复核。
     */
    const val DEFAULT_MAX_ITEMS: Int = 12

    /**
     * 最小使用次数口径：首次命中（touch）后计数为 1；登记未命中的冷项计数为 0。
     *
     * 淘汰排序时计数 0 的冷项最先被排；本常量只作口径留痕与测试参照，不参与经验折算。
     */
    const val MIN_USAGE_COUNT: Int = 1
}

/**
 * 一条字体缓存项快照（不可变）：记录字体键、字节占用、累计使用次数与最后使用时刻。
 *
 * @param key 字体键（角色标识 + 资产路径 / 候选哈希）；空白落 [FontCacheRejectReason.EMPTY_KEY]。
 * @param bytes 该项占用字节数；负数落 [FontCacheRejectReason.NEGATIVE_BYTES]。
 * @param usageCount 累计命中次数；0 表示登记后尚未被命中的冷项。
 * @param lastUsedAtMs 最后使用时刻（毫秒时间戳）；负数落 [FontCacheRejectReason.NEGATIVE_TIMESTAMP]。
 */
data class FontCacheEntry(
    val key: String,
    val bytes: Long,
    val usageCount: Int,
    val lastUsedAtMs: Long,
)

/**
 * 拒绝原因码：每条非法输入对应一枚显式码；不存在 null、不存在静默降级、不存在空白态。
 */
enum class FontCacheRejectReason {
    /** 容量非正：缓存字节预算 ≤ 0，占用与水位无从比较。 */
    CAPACITY_NON_POSITIVE,

    /** 项键空：字体键为空白串，无法标识缓存项。 */
    EMPTY_KEY,

    /** 项键重复：快照内出现两条同键项，占用合计口径歧义。 */
    DUPLICATE_KEY,

    /** 字节数为负：项占用字节 < 0，占用合计无意义。 */
    NEGATIVE_BYTES,

    /** 时间戳为负：最后使用时刻 < 0，时序排序无意义。 */
    NEGATIVE_TIMESTAMP,

    /** 项数超上限：清单项数已超过项数上限，或上限本身非正。 */
    ITEM_LIMIT_EXCEEDED,
}

/**
 * 缓存淘汰评估的封闭结论：未变更 / 已推进 / 拒绝；三态互斥，禁 null、禁默认值兜底。
 */
sealed interface FontCacheState {

    /** 未变更：占用字节与项数均在阈值内，未淘汰任何项。 */
    object FontCacheIdle : FontCacheState

    /**
     * 已推进：完成一次淘汰评估，回传淘汰后清单口径与淘汰明细。
     *
     * @param itemCount 淘汰后剩余项数。
     * @param totalBytesAfter 淘汰后剩余总字节数。
     * @param evictedKeys 被淘汰键列表，按淘汰先后排列（频次升序 → 时刻升序 → 键名升序兜底）。
     * @param releasedBytes 本次淘汰释放的字节合计 = 被淘汰项字节之和。
     */
    data class FontCacheAdvanced(
        val itemCount: Int,
        val totalBytesAfter: Long,
        val evictedKeys: List<String>,
        val releasedBytes: Long,
    ) : FontCacheState

    /**
     * 拒绝：入参非法，[reason] 为结构化原因码，[detail] 为可读说明；原值随分支带回。
     *
     * @param reason 拒绝原因码，见 [FontCacheRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值，便于上层定位数据源问题。
     * @param offendingKey 触发拒绝的项键；容量 / 上限类拒绝为 null。
     * @param offendingBytes 触发拒绝的项字节；非字节类拒绝为 null。
     */
    data class FontCacheRejected(
        val reason: FontCacheRejectReason,
        val detail: String,
        val offendingKey: String?,
        val offendingBytes: Long?,
    ) : FontCacheState
}

/**
 * 缓存状态机输入事件：登记新项 / 命中一次；事件只描述意图，合法性由评估入口裁决。
 */
sealed interface FontCacheEvent {

    /**
     * 命中事件：某字体键被取用一次，计数 +1 并刷新最后使用时刻。
     *
     * @param key 被命中字体键。
     * @param atMs 命中时刻（毫秒时间戳）。
     */
    data class FontCacheTouchEvent(val key: String, val atMs: Long) : FontCacheEvent

    /**
     * 登记事件：一个新载入字体进入缓存，初始计数为冷项 0。
     *
     * @param key 字体键。
     * @param bytes 占用字节数。
     * @param atMs 载入时刻（毫秒时间戳）。
     */
    data class FontCacheRegisterEvent(
        val key: String,
        val bytes: Long,
        val atMs: Long,
    ) : FontCacheEvent
}

/**
 * 单次 touch 的封闭结论：更新后的项 / 拒绝；与整表评估结论分型分开，避免把单项更新
 * 塞进整表状态。
 */
sealed interface FontCacheTouchResult {

    /** touch 成功：回传更新后的项快照。 */
    data class FontCacheTouched(val entry: FontCacheEntry) : FontCacheTouchResult

    /**
     * touch 拒绝：入参非法，原因与说明随分支带回。
     *
     * @param reason 拒绝原因码，见 [FontCacheRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值。
     */
    data class FontCacheTouchRejected(
        val reason: FontCacheRejectReason,
        val detail: String,
    ) : FontCacheTouchResult
}

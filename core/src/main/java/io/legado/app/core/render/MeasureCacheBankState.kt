package io.legado.app.core.render

/**
 * 排版度量结果缓存 · 封闭状态模型（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔职责〕把首次分页后逐列逐字的 x/y 度量结果按真实键寄存，重排命中即取缓存，未命中回
 * 上游度量端口；键内装订字号规格哈希、版面规格哈希与文本版本号，规格或文本一变，旧键天然
 * 失效。本件只描述缓存条目、键、统计计数与封闭结论；不读时钟、不碰磁盘、不持有平台
 * SparseArray / Bitmap；真实稀疏数组与位图寄存归接线层另单。
 *
 * 〔规格锚点〕`docs/落文-规格切片/切片-08-性能红线.md:11`「首次分页后把每列每字的 x/y
 * 缓存到 sparse array，重排速度 ×3」；`:62`「只保留前后各 3 章排版缓存，其余释放」的章级
 * 淘汰归 `core/cache/ChapterCacheEvictor`，本件只管单章内逐页度量条目的寄存、键失效与
 * LRU 容量回收，不重复章级淘汰决策。
 *
 * 〔失效条件〕① 字号规格 / 版面规格哈希不一致 → 键不等，自然未命中；② 同章同页文本版本
 * 号抬升 → 旧版本条目在新条目入库时被显式修剪；③ 章节失效 → 整章条目移除；④ 容量超顶
 * → LRU 淘汰最久未访问条目。四类失效各自计数，不并存两套淘汰口径。
 *
 * 〔单位口径〕坐标为格（一字身 = 1 格），与同域排版件同口径，不做 px / dp / sp 换算。
 * 决策数据不可变；非法输入走封闭 sealed 分支，禁 `null` 兜底、禁裸抛、禁空白态。
 */
object MeasureCacheBankThresholds {

    /** 默认容量（条目 = 页）：单章页量级参照；接线层可按内存档覆盖，硬顶见 [MAX_CAPACITY]。 */
    const val DEFAULT_CAPACITY: Int = 64

    /** 容量硬顶：超过此值视为规格非法，不在内核静默裁到上限凑数。 */
    const val MAX_CAPACITY: Int = 512

    /** 单页条目坐标点数上限：防一次度量灌入超长列表撑爆内存；越顶须上层拆页。 */
    const val MAX_PLACEMENTS: Int = 4096

    /** 章节 id 最小长度：空串 / 纯空白视为键非法；章节标识由上层归一后注入。 */
    const val CHAPTER_ID_MIN_LENGTH: Int = 1
}

/**
 * 度量缓存键（不可纯数据；等价即同一缓存位）。
 *
 * @property chapterId 章节标识；非空白。
 * @property pageIndex 页序号，从 0 起；不得为负。
 * @property fontSpecHash 字号 / 字体规格哈希；规格一变哈希即变，旧键自然失效。
 * @property layoutSpecHash 版面规格哈希（列宽 / 行距 / 边距等）；版面一变旧键失效。
 * @property textVersion 文本版本号；同章同页文本修订后抬升，旧版本条目被显式修剪。
 */
data class MeasureKey(
    val chapterId: String,
    val pageIndex: Int,
    val fontSpecHash: Int,
    val layoutSpecHash: Int,
    val textVersion: Long,
)

/**
 * 单字落点记录（不可变；对应切片-08:11 的逐列逐字 x/y）。
 *
 * @property codePoint 字符码点；接线层回填，本件不做分词。
 * @property column 列序号（竖排自右向左计），从 0 起；不得为负。
 * @property xCells 列内横向坐标（格）；有限值。
 * @property yCells 列内纵向坐标（格）；有限值。
 */
data class CharPlacement(
    val codePoint: Int,
    val column: Int,
    val xCells: Float,
    val yCells: Float,
)

/**
 * 缓存条目（不可变纯数据；访问序号由银行内部加盖，不读平台时钟）。
 *
 * @property key 寄存键。
 * @property placements 逐字落点序列，顺序即列内自上而下序。
 * @property accessSeq 最近一次访问序号（入库 / 命中递增），LRU 淘汰按它升序取最旧。
 */
data class MeasureEntry(
    val key: MeasureKey,
    val placements: List<CharPlacement>,
    val accessSeq: Long,
)

/**
 * 缓存统计快照（不可变；供接线层读命中 / 未命中 / 淘汰 / 失效计数出可度量判据）。
 *
 * @property hits 命中次数累计。
 * @property misses 未命中次数累计。
 * @property evictedLru LRU 容量淘汰条数累计。
 * @property invalidated 显式失效（章节 / 版本修剪）条数累计。
 * @property storedSize 当前寄存条目数。
 * @property capacity 容量上限。
 */
data class CacheStats(
    val hits: Long,
    val misses: Long,
    val evictedLru: Long,
    val invalidated: Long,
    val storedSize: Int,
    val capacity: Int,
)

/** 拒绝原因码：键 / 容量 / 坐标非法；不补默认章节、不静默裁点。 */
enum class CacheRejectReason {
    /** 章节 id 为空白：键缺归属，须上层回传归一后的章节标识。 */
    KEY_BLANK_CHAPTER,

    /** 页序号为负：页序非法，须上层回传 ≥ 0 的页序号。 */
    KEY_NEGATIVE_PAGE,

    /** 文本版本号为负：版本口径倒挂，须上层回传 ≥ 0 的版本号。 */
    KEY_NEGATIVE_VERSION,

    /** 容量非正或超过硬顶：规格非法，须上层回传区间内容量。 */
    CAPACITY_INVALID,

    /** 落点坐标非有限值（NaN / ±Infinity）或列序号为负：度量口径非法。 */
    PLACEMENT_COORD_INVALID,

    /** 单页落点超上限：须上层拆页后再寄存。 */
    PLACEMENT_LIMIT_EXCEEDED,
}

/** 查询封闭结论：命中 / 未命中 / 拒绝 三态互斥，禁 `null`。 */
sealed interface CacheQueryResult {

    /**
     * 命中：[entry] 为寄存条目，[stats] 为命中后统计快照。
     */
    data class Hit(val entry: MeasureEntry, val stats: CacheStats) : CacheQueryResult

    /**
     * 未命中：[key] 无对应条目（首排 / 规格变更 / 已失效），[stats] 为未命中后快照；
     * 接线层须回上游度量端口重排，不得就地造默认落点。
     */
    data class Miss(val key: MeasureKey, val stats: CacheStats) : CacheQueryResult

    /**
     * 拒绝：键非法，携带原因码与实测取值。
     */
    data class Rejected(val reason: String, val reasonCode: CacheRejectReason) : CacheQueryResult
}

/** 入库封闭结论：寄存完成 / 拒绝 两态互斥。 */
sealed interface CacheStoreResult {

    /**
     * 寄存完成：[entry] 为新入库条目；[evictedLru] 为本条入库连带 LRU 淘汰条数；
     * [stalePruned] 为同章同页旧版本 / 旧规格被修剪条数；[stats] 为入库后快照。
     */
    data class Stored(
        val entry: MeasureEntry,
        val evictedLru: Int,
        val stalePruned: Int,
        val stats: CacheStats,
    ) : CacheStoreResult

    /**
     * 拒绝：键 / 坐标 / 容量非法，携带原因码与实测取值。
     */
    data class Rejected(val reason: String, val reasonCode: CacheRejectReason) : CacheStoreResult
}

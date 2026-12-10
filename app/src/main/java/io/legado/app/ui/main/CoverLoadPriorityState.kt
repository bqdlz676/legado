package io.legado.app.ui.main

/**
 * WB285 · 书架封面请求出队次序状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本文件只持有封面请求条目、可见窗口、sealed 状态分支与集中阈值；出队排序、
 * 失败降权、容量淘汰等迁移规则见 [CoverLoadPriorityPlanner]。本件不碰封面解码、磁盘 / 内存
 * 缓存、Glide 调度与视图绑定：那些归接线层与 `help/glide` 域，本件只产出「下一批谁先请求、
 * 谁被淘汰」的确定序快照。
 *
 * 〔语义边界（六类，全部走 sealed 拒绝态或确定序，禁 `null`、禁静默降级）〕
 *  1. 可见区索引越界：窗口端点为负、落在条目表末尾之后，或起点大于终点 →
 *     [CoverLoadRejectReason.VISIBLE_WINDOW_OUT_OF_BOUNDS]；
 *  2. 队列容量为零（或为负）：谁都进不了存活序列 →
 *     [CoverLoadRejectReason.NON_POSITIVE_CAPACITY]，不静默夹取为默认容量；
 *  3. 失败次数为负：坏历史数据 → [CoverLoadRejectReason.NEGATIVE_FAILURE_COUNT]，不回夹到 0；
 *  4. 权重相同但入队序逆序：同可见档位、同失败次数时，一律按 [CoverLoadItem.enqueueSeq]
 *     升序出队（稳定 FIFO），不依赖入参排列先后；
 *  5. 重复请求同一条目：同一 id 在条目表内出现两次 →
 *     [CoverLoadRejectReason.DUPLICATE_ITEM_ID]，不二次占位；
 *  6. 条目已被淘汰后再请求：id 落在调用方回传的已淘汰集合里 →
 *     [CoverLoadRejectReason.EVICTED_RE_REQUESTED]，不把淘汰条目重新塞回队列。
 *
 * 〔分域 W22〕既有 `ui/main/bookshelf/` 一族（[ShelfBookCard] / [ShelfBookUi] /
 * `BookshelfViewModel` / `ShelfParallax`）只管卡片展示、进度换算与导入编排，无封面请求排队；
 * `ui/shelf` 域的封面裁剪焦点件 CoverFocusFitter（本树未落地，同槽位并行件）管裁切窗口，
 * 不管请求次序；`ui/download/DownloadQueuePlanner` 管下载槽位与指数退避；
 * `ui/image/ImageZoomAnchorResolver` 管图片缩放锚点几何。本件只算封面请求的出队次序，
 * 不与上述各域互借台账。
 *
 * 纯 Kotlin：不 `import android.*` / `androidx.*` / 其他 ui 包，同包类型直接引用；
 * 不读系统时钟、不引随机源，同输入两次规划逐项一致（幂等）。
 */

/**
 * 封面请求条目：一张待加载封面的纯数据标识，不挂视图对象、图片实体或缓存引用。
 *
 * @property id 稳定标识；空白由守卫闸拒绝，本件不做解析与归一
 * @property tableIndex 条目在书架表里的序号；可见窗口按同一序号口径判定
 * @property enqueueSeq 入队次序号（越小越先入队）；同权重并列时按它稳定决胜，与入参先后无关
 * @property failureCount 历史失败次数；次数越多出队越靠后（失败重试降权），负值由守卫闸拒绝
 */
data class CoverLoadItem(
    val id: String,
    val tableIndex: Int,
    val enqueueSeq: Int,
    val failureCount: Int,
)

/**
 * 可见窗口：闭区间 `[firstVisible, lastVisible]`，与条目表同一份序号口径。
 *
 * @property firstVisible 可见区首项序号（含）
 * @property lastVisible 可见区末项序号（含）
 */
data class CoverLoadVisibleWindow(
    val firstVisible: Int,
    val lastVisible: Int,
)

/**
 * 封面请求集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 */
object CoverLoadPriorityLimits {

    /**
     * 存活队列容量上限：规划结果的出队序列最多保留本数；超出部分按排序确定序进入淘汰清单，
     * 逐条回报，不静默截断、不丢既有候选。
     *
     * 〔W21 锚点〕同域两件既有容量常量同档：
     * `app/src/main/java/io/legado/app/ui/main/ShelfSearchHistoryState.kt:76`
     * `MAX_ENTRIES = 20`（书架搜索历史容量）；
     * `app/src/main/java/io/legado/app/ui/rss/RefreshQueueState.kt:43`
     * `DEFAULT_MAX_QUEUED = 20`（RSS 等待队列容量）。封面请求同为单屏可挂起集合量级，
     * 兜底沿用 20；规格切片-10 书架页未单列封面预取条数，待规格件确认后回源改本常量一处。
     */
    const val DEFAULT_CAPACITY: Int = 20
}

/**
 * 拒绝细分码：与 [CoverLoadPriorityState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜状态。
 */
enum class CoverLoadRejectReason {

    /** 可见区索引越界：窗口端点为负、超过条目表末位，或起点大于终点。 */
    VISIBLE_WINDOW_OUT_OF_BOUNDS,

    /** 队列容量非正：容量 ≤ 0 时谁都进不了存活序列；整批拒绝，不静默夹取默认容量。 */
    NON_POSITIVE_CAPACITY,

    /** 失败次数为负：历史失败计数 < 0 属坏数据；整批拒绝，不回夹到 0。 */
    NEGATIVE_FAILURE_COUNT,

    /** 条目 id 空白：归一后无标识可去重与回报；整批拒绝，不造占位条目。 */
    BLANK_ITEM_ID,

    /** 条目重复请求：同一 id 在条目表内出现两次；拒绝重复占位，不二次入队。 */
    DUPLICATE_ITEM_ID,

    /** 已淘汰条目再请求：id 落在已淘汰集合里；拒绝回潮，不把淘汰条目塞回队列。 */
    EVICTED_RE_REQUESTED,
}

/**
 * 封面出队次序状态（sealed 两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface CoverLoadPriorityState {

    /** 下次取件序列：按出队先后排列的存活条目；拒绝态为空表。 */
    val queue: List<CoverLoadItem>

    /** 淘汰清单：超出容量被挤出的条目，按排序确定序排列；拒绝态为空表。 */
    val evicted: List<CoverLoadItem>

    /**
     * 已排程：守卫闸全过，规划出下次取件序列与淘汰项。
     *
     * @property queue 出队序列；先可见区、后区外，同档内失败少者先，并列按入队序升序
     * @property evicted 淘汰清单；排序同 [queue]，队尾超出 [capacity] 的部分逐条在此回报
     * @property window 本次规划使用的可见窗口（原值携带备查）
     * @property capacity 本次规划使用的容量上限（原值携带备查）
     */
    data class Scheduled(
        override val queue: List<CoverLoadItem>,
        override val evicted: List<CoverLoadItem>,
        val window: CoverLoadVisibleWindow,
        val capacity: Int,
    ) : CoverLoadPriorityState

    /**
     * 拒绝：守卫闸挡回；不产出调度结论，存活序列与淘汰清单均为空表。
     *
     * @property reason 细分拒绝码
     * @property reasonMessage 可展示的拒绝原因说明（中文短句，带上限数值或坏数据口径）
     * @property rejectedItemIds 触发拒绝的条目 id（原值留痕，未归一）
     */
    data class Rejected(
        val reason: CoverLoadRejectReason,
        val reasonMessage: String,
        val rejectedItemIds: List<String>,
    ) : CoverLoadPriorityState {
        override val queue: List<CoverLoadItem> = emptyList()
        override val evicted: List<CoverLoadItem> = emptyList()
    }
}

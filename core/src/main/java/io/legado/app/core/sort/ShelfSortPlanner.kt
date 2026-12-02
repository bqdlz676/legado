package io.legado.app.core.sort

/**
 * 排序方向：升序 / 降序。
 *
 * 为什么独立成枚举：六键各自都要能正反排，方向与键解耦后，调用方只需换方向枚举即可复用
 * 同一套比较规则；禁散落字符串方向标记，避免「asc / ASC / 升序」混用导致次序漂移。
 */
enum class SortDirection {

    /** 升序：比较值小者在前。 */
    ASC,

    /** 降序：比较值大者在前。 */
    DESC,
}

/**
 * 书架六种排序键（最近阅读 / 加入时间 / 书名 / 作者 / 阅读进度 / 自定义手序）。
 *
 * 为什么归 core：排序键是零平台依赖的纯规则口径，可在纯 JVM 下单测；视觉侧不得自排顺序。
 * 口径回源：最近阅读 / 加入时间 / 书名 / 作者四键对齐既有 `core/shelf/ShelfOrderPolicy.kt`；
 * 阅读进度、自定义手序为本模块按任务书 W211 补入的两键。
 */
enum class ShelfSortKey {

    /** 最近阅读时间：时间戳大者优先（默认降序）。 */
    LAST_READ,

    /** 加入时间：入库时间戳大者优先（默认降序）。 */
    ADDED_TIME,

    /** 书名：文本字典序小者优先（默认升序）。 */
    TITLE,

    /** 作者：文本字典序小者优先（默认升序）。 */
    AUTHOR,

    /** 阅读进度：0f..1f，进度高者优先（默认降序）。 */
    PROGRESS,

    /** 自定义手序：用户手工拖拽落位的序号；缺失者按加入时间兜底。 */
    MANUAL_ORDER,
    ;

    companion object {
        /** 解析枚举名；大小写敏感，未知名返回 `null`。 */
        fun fromName(name: String?): ShelfSortKey? = values().firstOrNull { it.name == name }
    }
}

/**
 * 书架书籍纯数据快照（core 侧不持有 Room 实体）。
 *
 * 接入层（Fragment / DAO 映射）负责把 `Book` 实体换算成本模型；本规划器只读这份不可变数据，
 * 不 import `io.legado.app.data.entities.Book`，保证纯 JVM 可复用。
 *
 * @param id 稳定标识：比较并列时的最终兜底次序基准，同输入内不得重复
 * @param title 书名；空白视为缺失，排末位
 * @param author 作者；空白视为缺失，排末位
 * @param lastReadTime 最近阅读时间戳（毫秒）；`null` 表示缺失，排末位
 * @param addedTime 加入时间戳（毫秒）；`null` 表示缺失，排末位；手序缺失时以此兜底
 * @param progress 阅读进度 0f..1f；本模块只比数值，不画进度线
 * @param manualOrder 自定义手序序号；`null` 表示未排手序，退入无手序层按加入时间排
 * @param pinned 是否置顶；类型为 [Boolean]，非布尔值在编译期即被拒，运行时不接受弱类型标记
 */
data class ShelfSortEntry(
    val id: String,
    val title: String,
    val author: String,
    val lastReadTime: Long?,
    val addedTime: Long?,
    val progress: Float,
    val manualOrder: Int?,
    val pinned: Boolean,
)

/**
 * 排序请求（主键 + 方向 + 可选次键 + 次键方向）。
 *
 * 为什么把请求封成值对象：规划入口要同时校验键名、方向、主次键重复；散参调用容易漏传次键
 * 方向，封对象后校验口径集中在 [ShelfSortPlanner.plan] 一处。
 *
 * @param primaryKey 主键枚举名（[ShelfSortKey.fromName] 可解析）
 * @param primaryDirection 主键方向；时间 / 进度 / 手序默认降序，文本默认升序，由调用方显式传入
 * @param secondaryKey 次键枚举名；`null` 表示不设次键，并列交原输入次序兜底
 * @param secondaryDirection 次键方向
 */
data class ShelfSortRequest(
    val primaryKey: String,
    val primaryDirection: SortDirection = SortDirection.DESC,
    val secondaryKey: String? = null,
    val secondaryDirection: SortDirection = SortDirection.ASC,
)

/**
 * 书架多键排序的封闭结论：成功出序与各类边界态互斥，全部可空判断在类型层显式表达，禁 `null`、
 * 禁静默降级、禁空白态。
 */
sealed interface ShelfSortResult {

    /**
     * 排序成功：按「置顶 → 主键 → 次键 → 原输入次序」排出的新列表。
     *
     * @param books 排好序的书籍；为新列表，入参列表本身不被就地改写
     */
    data class Sorted(val books: List<ShelfSortEntry>) : ShelfSortResult

    /** 空书架：入参列表为空，无书可排；不出空组壳、不造占位书。 */
    data object EmptyShelf : ShelfSortResult

    /**
     * 键非法：主键或次键名解析不到六键枚举内；属配置脏数据，待键名修正后可重试。
     *
     * @param keyName 解析失败的原始键名（原值保留备查，不静默改默认键）
     * @param reason 非法原因（中文短句，可直接展示给上层核对）
     */
    data class InvalidKey(val keyName: String, val reason: String) : ShelfSortResult

    /**
     * 键重复：主键与次键为同一键；同键再比一次不提供任何区分度，属配置错误，拒入不排。
     *
     * @param primary 主键
     * @param secondary 与主键相同的次键
     */
    data class DuplicateKey(val primary: ShelfSortKey, val secondary: ShelfSortKey) : ShelfSortResult

    /**
     * 手序重复：参与排序的手序键上出现两个及以上相同手序号；同序无法区分先后，交上层消歧。
     *
     * @param manualOrder 重复的手序号
     * @param ids 共用该手序号的书籍 id（按输入先后列出，原值不丢）
     */
    data class DuplicateManualOrder(val manualOrder: Int, val ids: List<String>) : ShelfSortResult

    /**
     * 置顶非法（占位态）：预留弱类型入口（如 JSON / 字符串置顶标记）将来接入时使用。
     *
     * 当前 [ShelfSortEntry.pinned] 类型为 [Boolean]，非布尔值在编译期即被拒，本态在现有
     * 类型通道下运行时不可达；先占住 sealed 分支，避免将来放开弱类型入参时漏边界。
     */
    data object PinnedInvalid : ShelfSortResult
}

/**
 * 书架多键排序纯函数规划器（功能内核，零 android / 零 ui import）。
 *
 * 排序层级（自上而下，上层并列才交下层）：
 * 1. 置顶：置顶书始终在最前；置顶组内部与未置顶组内部各自按主键 → 次键排。
 * 2. 主键：按 [ShelfSortRequest.primaryKey] 与方向比较。
 * 3. 次键：主键并列时按次键与次键方向比较；未设次键则跳过。
 * 4. 稳定次序：主次键全部并列时按原输入下标升序，不依赖排序算法本身的稳定性。
 *
 * 缺值兜底表（集中定义，分支内不另立口径）：
 * - 时间键（最近阅读 / 加入时间）缺失：恒排末位；降序时也排末位，不得跑到最前。
 * - 文本键（书名 / 作者）空白：恒排末位；降序时同样排末位。
 * - 手序缺失：退入「无手序层」，层内按加入时间排；加入时间再缺失则排末位。
 * - 进度键不设缺失态（非空 [Float]）；越界值不在本模块裁剪，原样参与比较。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致。
 */
object ShelfSortPlanner {

    /**
     * 规划入口：校验 → 手序重复闸 → 多键稳定排序，出封闭结论。
     *
     * 校验顺序：空书架 → 主键名解析 → 次键名解析 → 主次键重复 → 手序重复；任一闸不过即终结，
     * 不再进入排序分支。
     */
    fun plan(books: List<ShelfSortEntry>, request: ShelfSortRequest): ShelfSortResult {
        if (books.isEmpty()) {
            return ShelfSortResult.EmptyShelf
        }

        val primary = ShelfSortKey.fromName(request.primaryKey)
            ?: return ShelfSortResult.InvalidKey(
                keyName = request.primaryKey,
                reason = "主键「${request.primaryKey}」不在六键枚举内（最近阅读/加入时间/书名/作者/进度/手序）",
            )

        val secondary = request.secondaryKey?.let { name ->
            ShelfSortKey.fromName(name) ?: return ShelfSortResult.InvalidKey(
                keyName = name,
                reason = "次键「$name」不在六键枚举内（最近阅读/加入时间/书名/作者/进度/手序）",
            )
        }

        if (secondary != null && secondary == primary) {
            return ShelfSortResult.DuplicateKey(primary = primary, secondary = secondary)
        }

        val manualKeys = setOfNotNull(primary, secondary)
        if (ShelfSortKey.MANUAL_ORDER in manualKeys) {
            findDuplicateManualOrder(books)?.let { return it }
        }

        val indexed = books.withIndex().map { (index, book) -> IndexedBook(index = index, book = book) }
        val comparator = Comparator<IndexedBook> { x, y ->
            pinnedCompare(x.book, y.book)
                .ifZero { compareKey(x.book, y.book, primary, request.primaryDirection) }
                .ifZero {
                    secondary?.let { compareKey(x.book, y.book, it, request.secondaryDirection) } ?: 0
                }
                .ifZero { x.index.compareTo(y.index) }
        }
        return ShelfSortResult.Sorted(indexed.sortedWith(comparator).map { it.book })
    }

    /** 置顶比较：置顶恒在前；同置顶 / 同未置顶返回 0，交主键层级。 */
    private fun pinnedCompare(a: ShelfSortEntry, b: ShelfSortEntry): Int = when {
        a.pinned == b.pinned -> 0
        a.pinned -> -1
        else -> 1
    }

    /** 单键比较分发：按键类型走时间 / 文本 / 进度 / 手序四条比较支路。 */
    private fun compareKey(a: ShelfSortEntry, b: ShelfSortEntry, key: ShelfSortKey, dir: SortDirection): Int =
        when (key) {
            ShelfSortKey.LAST_READ -> compareTime(a.lastReadTime, b.lastReadTime, dir)
            ShelfSortKey.ADDED_TIME -> compareTime(a.addedTime, b.addedTime, dir)
            ShelfSortKey.TITLE -> compareText(a.title, b.title, dir)
            ShelfSortKey.AUTHOR -> compareText(a.author, b.author, dir)
            ShelfSortKey.PROGRESS -> applyDir(a.progress.compareTo(b.progress), dir)
            ShelfSortKey.MANUAL_ORDER -> compareManual(a, b, dir)
        }

    /**
     * 时间比较：缺失恒排末位（升降序皆然）；双侧缺失并列交下层。
     * 为什么缺失不参与方向反转：降序时缺值若按「最小时间」处理会跑到最前，违背「缺值落尾」口径。
     */
    private fun compareTime(a: Long?, b: Long?, dir: SortDirection): Int {
        if (a == null && b == null) return 0
        if (a == null) return 1
        if (b == null) return -1
        return applyDir(a.compareTo(b), dir)
    }

    /**
     * 文本比较：空白恒排末位；双侧空白并列交下层。非空白先折叠连续空白再按 UTF-16 代码单元
     * 字典序比较（与既有 `ShelfOrderPolicy.compareText` 同口径，纯 JVM 下确定可复现）。
     */
    private fun compareText(a: String, b: String, dir: SortDirection): Int {
        val aBlank = a.isBlank()
        val bBlank = b.isBlank()
        if (aBlank && bBlank) return 0
        if (aBlank) return 1
        if (bBlank) return -1
        return applyDir(normalizeText(a).compareTo(normalizeText(b)), dir)
    }

    /**
     * 手序比较：分两层——有手序者居前，按手序号与方向排；无手序者居后，按加入时间兜底
     * （加入时间缺失再走 [compareTime] 末位口径）。
     *
     * 为什么分层而不是把手序号与时间戳混排：手序号是小整数、时间戳是毫秒大数，同序列比较
     * 无意义；分层后「用户排过的书」与「未排过的书」各成一段，口径可解释、可回测。
     */
    private fun compareManual(a: ShelfSortEntry, b: ShelfSortEntry, dir: SortDirection): Int {
        val aTier = if (a.manualOrder == null) MANUAL_TIER_MISSING else MANUAL_TIER_PRESENT
        val bTier = if (b.manualOrder == null) MANUAL_TIER_MISSING else MANUAL_TIER_PRESENT
        if (aTier != bTier) return aTier.compareTo(bTier)
        return if (aTier == MANUAL_TIER_PRESENT) {
            applyDir(a.manualOrder!!.compareTo(b.manualOrder!!), dir)
        } else {
            compareTime(a.addedTime, b.addedTime, dir)
        }
    }

    /** 手序重复闸：同一非空手序号出现多次即上报；`null` 手序不参与重复判定。 */
    private fun findDuplicateManualOrder(books: List<ShelfSortEntry>): ShelfSortResult.DuplicateManualOrder? {
        val byValue = LinkedHashMap<Int, MutableList<String>>()
        books.forEach { book ->
            val order = book.manualOrder ?: return@forEach
            byValue.getOrPut(order) { mutableListOf() }.add(book.id)
        }
        val duplicated = byValue.entries.firstOrNull { it.value.size > 1 } ?: return null
        return ShelfSortResult.DuplicateManualOrder(
            manualOrder = duplicated.key,
            ids = duplicated.value.toList(),
        )
    }

    /** 文本归一：去首尾空白、连续空白折叠为单空格；与既有书架文本口径一致。 */
    private fun normalizeText(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /** 方向反转：降序时把比较结果取负；升序原样返回。 */
    private fun applyDir(cmp: Int, dir: SortDirection): Int =
        if (dir == SortDirection.ASC) cmp else -cmp

    /** 比较链短路：当前层非零即采用，为零才交下一层。 */
    private inline fun Int.ifZero(next: () -> Int): Int = if (this == 0) next() else this

    /** 有手序层序号：居前。 */
    private const val MANUAL_TIER_PRESENT = 0

    /** 无手序层序号：居后，按加入时间兜底。 */
    private const val MANUAL_TIER_MISSING = 1

    /** 带原输入下标的中间记录：稳定次序兜底以此为准，不依赖排序算法稳定性。 */
    private data class IndexedBook(val index: Int, val book: ShelfSortEntry)
}

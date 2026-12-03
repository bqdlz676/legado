package io.legado.app.ui.shelf

/**
 * 书架排序规则状态契约（纯 Kotlin，零 android / androidx 依赖）。
 *
 * 为什么存在：书架页切换排序键时，需要一层「键枚举 → 条目快照 → 封闭结论」的类型契约，
 * 规划器 [ShelfSortPlanner] 只消费本件类型；类型面先钉死，后续接 Compose 层或换比较算法
 * 都不动结论族。本件不做 IO、不读时钟、不就地改写入参列表。
 *
 * 边界口径（六类，全部在类型层显式表达，禁 `null`、禁静默降级、禁空白态）：
 * 1. 条目列表为空 → [ShelfSortOutcome.EmptyShelf]，拒入不造占位条目；
 * 2. 排序模式未知名 → [ShelfSortOutcome.InvalidMode]，原值保留备查，不静默改默认键；
 * 3. 条目时间戳缺失 → 确定序落末位（不拒入），缺失计数进 [ShelfSortTrace]；
 * 4. 标题 / 作者空白 → 确定序落末位（不拒入），空白计数进 [ShelfSortTrace]；
 * 5. 全部排序键并列 → 按原输入下标保序，不依赖排序算法本身的稳定性；
 * 6. 条目数超上限 → [ShelfSortOutcome.OverCapacity]，整批拒绝、不截断后排。
 */

/**
 * 书架排序键（四键，对齐 core/shelf/ShelfOrderPolicy 在册四键口径）。
 *
 * 时间键 [LAST_READ] / [ADDED_TIME] 默认降序：时间新者在前；文本键 [TITLE] / [AUTHOR]
 * 默认升序：字典序小者在前。方向由键类型内置，调用方只切键，不散落字符串方向标记。
 */
enum class ShelfSortMode {

    /** 最近阅读时间：时间戳大者优先。 */
    LAST_READ,

    /** 加入时间：入库时间戳大者优先。 */
    ADDED_TIME,

    /** 书名：UTF-16 代码单元字典序小者优先。 */
    TITLE,

    /** 作者：UTF-16 代码单元字典序小者优先。 */
    AUTHOR,
    ;

    companion object {
        /** 解析枚举名；大小写敏感；未知名返回 `null`，由规划器转 [ShelfSortOutcome.InvalidMode]。 */
        fun fromName(name: String?): ShelfSortMode? = values().firstOrNull { it.name == name }
    }
}

/**
 * 书架条目纯数据快照（ui 层不持有 Room 实体）。
 *
 * 接入层（Fragment / DAO 映射）负责把实体换算成本模型；规划器只读这份不可变数据，
 * 不 import `io.legado.app.data.entities.Book`，保证纯 JVM 可复用。
 *
 * @param id 稳定标识：并列兜底之外的可追溯标识，同输入内不得重复
 * @param title 书名；空白视为缺失，文本比较时落末位
 * @param author 作者；空白视为缺失，文本比较时落末位
 * @param lastReadTime 最近阅读时间戳（毫秒）；`null` 表示缺失，时间比较时落末位
 * @param addedTime 加入时间戳（毫秒）；`null` 表示缺失，时间比较时落末位
 */
data class ShelfSortBook(
    val id: String,
    val title: String,
    val author: String,
    val lastReadTime: Long?,
    val addedTime: Long?,
)

/**
 * 排序留痕：一次规划的输入 / 输出计数与缺值统计，供上层落日志与核对；不携带排序后的实体副本。
 *
 * @param modeName 实际生效的排序键名（枚举名原值备查）
 * @param inputCount 入参条目数
 * @param outputCount 出参条目数（成功态与入参同数；边界态不产出本留痕）
 * @param missingTimeCount 时间戳缺失条目数（按当前排序键判定对应时间字段）
 * @param blankTitleCount 标题为空白的条目数
 */
data class ShelfSortTrace(
    val modeName: String,
    val inputCount: Int,
    val outputCount: Int,
    val missingTimeCount: Int,
    val blankTitleCount: Int,
)

/**
 * 排序封闭结论族：成功出序与各类边界态互斥；可空判断在类型层显式表达，
 * 禁 `null` 兜底、禁默认值降级、禁空白态。
 */
sealed interface ShelfSortOutcome {

    /**
     * 排序成功：按「排序键 → 原输入下标」排出的新列表，并列保持输入原序。
     *
     * @param books 排好序的书籍；为新列表，入参列表本身不被就地改写
     * @param trace 本次规划留痕（计数与缺值统计）
     */
    data class Sorted(val books: List<ShelfSortBook>, val trace: ShelfSortTrace) : ShelfSortOutcome

    /** 空书架：入参列表为空，无书可排；不出空组壳、不造占位条目。 */
    data object EmptyShelf : ShelfSortOutcome

    /**
     * 排序模式非法：模式名解析不到四键枚举内；属配置脏数据，待模式名修正后可重试。
     *
     * @param modeName 解析失败的原始模式名（原值保留备查，不静默改默认键）
     * @param reason 非法原因（短句，可直接展示给上层核对）
     */
    data class InvalidMode(val modeName: String, val reason: String) : ShelfSortOutcome

    /**
     * 条目数超上限：整批拒绝、不截断后排；上限见 [ShelfSortPlanner.MAX_ENTRIES]。
     *
     * @param entryCount 实际入参条目数
     * @param limit 在册条目上限
     */
    data class OverCapacity(val entryCount: Int, val limit: Int) : ShelfSortOutcome
}

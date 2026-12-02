package io.legado.app.ui.font

/**
 * 字体选择列表「虚拟分页窗口」状态机 · 窗口模型 / 区间 / 事件 / 封闭状态与集中阈值（WB77，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明条目区间、窗口快照、sealed 状态、事件与拒绝原因码；按页大小切窗、
 * 按锚项定位页、越界钳回与预取区间的纯规则收口在 [FontListWindowPlanner]，本层不持有可变状态、
 * 不接平台类型、不读全局配置、不起线程。字体条目的筛选 / 排序 / 回退链仍归同包既有件，
 * 本件只管「当前列表窗口落在哪一段下标、锚项落在哪一页、前后各预取几页」。
 *
 * 边界口径：列表长度为 0 返回空窗口（不拒绝）；页大小非正 / 超上限、锚点越界、列表长度为负
 * 一律落 [FontListWindowState.Rejected] 并带结构化原因码；不存在 `null` 兜底、不存在静默空白态。
 *
 * 与别域窗口件的分域（W22 冲突矩阵见交付报告）：
 * - `core/index/IndexPageWindow`：名物索引按「页码 / 偏移区间」分页，单位是索引条目；
 *   本件是字体选择列表按条目下标的虚拟分页窗口，二者输入域与消费方不同，不互引。
 * - `core/cache/PrefetchWindowPlanner`：章节目录预取顺序与字节水位规划；本件只回报相邻页区间，
 *   不排预取顺序、不算字节预算。
 * - `core/compute/VisibleWindowMount`：按行高数组与视口高度做几何挂载 / 回收决策；本件不看行高与
 *   滚动偏移，只给下标区间。
 */

/**
 * 阈值集中表（WB77）。规格有出处的常量逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明取值理由。
 * 本表只收页大小上沿与预取前后页数，不含切窗规则；规则收口在 [FontListWindowPlanner]。
 */
object FontListWindowSpec {

    /**
     * 页大小上限（含）：兜底取值，规格切片-14 与功能约束均无「字体列表每页条数」逐字条文。
     *
     * 兜底理由：字体可选项通常为数十条量级；单页超过 50 条会让首屏挂载与锚点滚动定位成本失控，
     * 与「首屏只出当前可见段」的懒加载口径（`docs/规格/功能/00-功能约束.md:72` 按类懒加载）相悖；
     * 超出即疑页大小串号，交接线层核对，不静默截断。调参只改本常量与对应单测。
     */
    const val PAGE_SIZE_MAX: Int = 50

    /**
     * 预取前页数：当前窗口向前（下标更小一侧）额外预取的页数；兜底取值，规格无「字体列表预取页数」条文。
     *
     * 兜底理由：前取 1 页覆盖向前翻一页的相邻区间，预取量与可见量同量级，既不堆空缓存也不至于
     * 回翻即空；调参只改本常量与对应单测。
     */
    const val PREFETCH_PAGES_BEFORE: Int = 1

    /**
     * 预取后页数：当前窗口向后（下标更大一侧）额外预取的页数；兜底取值，口径同 [PREFETCH_PAGES_BEFORE]。
     */
    const val PREFETCH_PAGES_AFTER: Int = 1
}

/**
 * 条目闭区间 [first, last]；空区间用 [EMPTY]，不返回 `null`。
 *
 * @param first 区间首条目下标（含，从 0 起）。
 * @param last 区间末条目下标（含）；首大于末即空区间。
 */
data class FontListRange(
    val first: Int,
    val last: Int,
) {

    /** 区间是否为空：首下标大于末下标。 */
    val isEmpty: Boolean get() = first > last

    /** 区间条目数；空区间为 0。 */
    val size: Int get() = if (isEmpty) 0 else last - first + 1

    companion object {
        /** 空区间常量：首 0、末 -1，调用方判 [isEmpty]。 */
        val EMPTY: FontListRange = FontListRange(0, -1)
    }
}

/**
 * 窗口快照（不可变纯数据；窗口纯函数只读它，不就地改任何字段）。
 *
 * @param first 可见窗口首条目下标（含）。
 * @param last 可见窗口末条目下标（含）；列表为空时为 [FontListRange.EMPTY]。
 * @param pageSize 每页条目数；合法区间为 (0, FontListWindowSpec.PAGE_SIZE_MAX]。
 * @param listLength 当前列表条目总数；负数属非法入参，落拒绝分支。
 */
data class FontListWindow(
    val first: Int,
    val last: Int,
    val pageSize: Int,
    val listLength: Int,
) {

    /** 窗口条目数；空列表窗口为 0。 */
    val size: Int get() = FontListRange(first, last).size

    /** 当前窗口所属页号（从 0 起）；空列表窗口页号记 0。 */
    val page: Int get() = if (listLength == 0) 0 else first / pageSize
}

/**
 * 拒绝原因码：每条拒绝裁决必须带本码与原文留痕，禁止只给一句自由文本。
 */
enum class FontListRejectReason {

    /** 页大小非正：pageSize ≤ 0，分页容量无法成立；整条拒绝，不按默认页大小兜底。 */
    PAGE_SIZE_NON_POSITIVE,

    /** 页大小超上限：pageSize 大于 [FontListWindowSpec.PAGE_SIZE_MAX]；整条拒绝，不静默截断到上限。 */
    PAGE_SIZE_OVER_MAX,

    /** 锚点越界：锚项下标 < 0 或 ≥ 列表长度（列表非空时）；整条拒绝，不钳到首项 / 末项。 */
    ANCHOR_OUT_OF_RANGE,

    /** 列表长度非法：listLength < 0；整条拒绝，不按 0 兜底成空窗口。 */
    LIST_LENGTH_INVALID,
}

/**
 * 钳回方向：请求区间首下标越过下界钳到首项，末下标越过上界钳到末项。
 */
enum class ClampDirection {

    /** 请求首下标 < 0，钳回第 0 项。 */
    TO_FIRST_ITEM,

    /** 请求末下标 ≥ 列表长度，钳回末项。 */
    TO_LAST_ITEM,
}

/**
 * 窗口事件：开首页 / 按锚项滚动 / 请求任意窗口 / 列表长度变化；事件只携带意图，不就地改模型。
 */
sealed interface FontListWindowEvent {

    /**
     * 打开首页窗口：按页大小定位第 0 页；列表为空返回空窗口。
     *
     * @param pageSize 每页条目数。
     * @param listLength 当前列表条目总数。
     */
    data class OpenFirstPage(
        val pageSize: Int,
        val listLength: Int,
    ) : FontListWindowEvent

    /**
     * 按锚项滚动：定位包含锚项下标的那一页；锚点越界落拒绝分支。
     *
     * @param anchorIndex 锚项下标（从 0 起）。
     * @param pageSize 每页条目数。
     * @param listLength 当前列表条目总数。
     */
    data class AnchorScrolled(
        val anchorIndex: Int,
        val pageSize: Int,
        val listLength: Int,
    ) : FontListWindowEvent

    /**
     * 请求任意窗口：期望可见区间 [requestedFirst, requestedLast]；越界首尾钳到 [0, listLength-1] 并回报。
     *
     * @param requestedFirst 请求首下标（含），可能越界。
     * @param requestedLast 请求末下标（含），可能越界。
     * @param pageSize 每页条目数。
     * @param listLength 当前列表条目总数。
     */
    data class WindowRequested(
        val requestedFirst: Int,
        val requestedLast: Int,
        val pageSize: Int,
        val listLength: Int,
    ) : FontListWindowEvent

    /**
     * 列表长度变化：条目刷新后按新长度重定窗口；长度为负落拒绝分支。
     *
     * @param listLength 刷新后的条目总数。
     */
    data class ListLengthChanged(
        val listLength: Int,
    ) : FontListWindowEvent
}

/**
 * 窗口封闭四态：已定位窗口 / 已按锚点滚动 / 已钳制 / 拒绝；互斥，禁 `null` 兜底。
 * 预取区间作为额外回报挂在三个成功态上，不改变主可见窗口。
 */
sealed interface FontListWindowState {

    /**
     * 已定位窗口：首页或常规请求页合法落本态；携带主窗口与额外预取区间。
     *
     * @param window 主可见窗口快照。
     * @param prefetch 预取区间（当前页 ± 预取页数，两端不越全量边界）；不缩窄主窗口。
     */
    data class Located(
        val window: FontListWindow,
        val prefetch: FontListRange,
    ) : FontListWindowState

    /**
     * 已按锚点滚动：锚项合法，窗口定位到包含该锚项的页；携带锚项下标、主窗口与预取区间。
     *
     * @param anchorIndex 命中的锚项下标（原样带回，便于上层回填选中态）。
     * @param window 主可见窗口快照。
     * @param prefetch 预取区间；不缩窄主窗口。
     */
    data class Anchored(
        val anchorIndex: Int,
        val window: FontListWindow,
        val prefetch: FontListRange,
    ) : FontListWindowState

    /**
     * 已钳制：请求区间越界，首尾钳到 [0, listLength-1]；[requested] 留痕原始请求区间，
     * [window] 为钳后窗口，[direction] 记钳回方向，越界不静默落在合法段而不留痕。
     *
     * @param requested 原始请求区间（未钳制，原样留痕）。
     * @param window 钳后主可见窗口。
     * @param prefetch 预取区间；按钳后窗口所在页计算，不缩窄主窗口。
     * @param direction 钳回方向：首越界记 [ClampDirection.TO_FIRST_ITEM]，末越界记 [ClampDirection.TO_LAST_ITEM]。
     */
    data class Clamped(
        val requested: FontListRange,
        val window: FontListWindow,
        val prefetch: FontListRange,
        val direction: ClampDirection,
    ) : FontListWindowState

    /**
     * 拒绝：非法输入（页大小非正 / 超上限、锚点越界、列表长度为负）；带原因码 [reason] 与留痕 [detail]，
     * 不产出任何窗口区间。
     *
     * @param reason 拒绝原因码，见 [FontListRejectReason]。
     * @param detail 可读说明，带回触发分支的关键取值，便于上层定位数据源 / 入参问题。
     */
    data class Rejected(
        val reason: FontListRejectReason,
        val detail: String,
    ) : FontListWindowState
}

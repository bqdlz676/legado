package io.legado.app.ui.components

/**
 * WB282 · 页签条选中项滚动居中偏移判定状态机模型（纯 Kotlin，零平台依赖，不持有可变状态）。
 *
 * 为什么存在：水平滚动页签条在切换选中页签时，需要一个可单测的中立规则，算出「把选中页签
 * 滚到视口居中所需的目标滚动偏移（px）」；首 / 末页签无法再居中时按边距夹取，总宽不足一屏
 * 时不滚动。本件只产出偏移数值与夹取相位，不持有滚动状态、不驱动动画、不读触摸事件。
 *
 * 〔语义边界 · 禁 null、禁静默降级〕
 *  - 页签数为 0：落 [TabStripCenterRejectReason.EMPTY_TABS]，不按空条静默出 0 偏移。
 *  - 选中索引越界（< 0 或 ≥ 页签数）：落 [TabStripCenterRejectReason.INDEX_OUT_OF_RANGE]，
 *    不就近夹到首 / 末页签兜底（夹取只发生在合法输入的偏移侧，不发生在索引侧）。
 *  - 任一页签宽为负：落 [TabStripCenterRejectReason.NEGATIVE_TAB_WIDTH]，不夹到 0。
 *  - 视口宽为零或为负：落 [TabStripCenterRejectReason.VIEWPORT_INVALID]，不按 1px 兜底。
 *  - 首 / 末内边距为负或页签间距为负：落 [TabStripCenterRejectReason.INSET_INVALID]。
 *  - 页签总宽小于等于视口宽：落确定序 [TabStripFit.FITS_VIEWPORT]，偏移恒为 0，不滚动。
 *  - 选中为首 / 末页签（或居中所需偏移越过内容两端）：落 [TabStripFit.EDGE_START] /
 *    [TabStripFit.EDGE_END]，偏移夹取到 0 或最大可滚偏移，不产生负偏移 / 越界偏移。
 *
 * 〔分域 · 与既有件的边界〕
 *  - `core/src/main/java/io/legado/app/core/component/ComponentFeedbackChain.kt`：手势事件归并
 *    成反馈帧序列与动效档位；本件不读手势相位，只消费调用方给定的选中索引与几何宽度。
 *  - `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`：配色 token 唯一
 *    来源；本件不算颜色、不派生色值。
 *  - `app/src/main/java/io/legado/app/ui/sheet/StickyHeaderJudger.kt`：面板表头吸顶相位
 *    判定；本件只算页签横向居中偏移，不出吸顶 / 回弹相位。
 *  - `core/src/main/java/io/legado/app/core/shelf/ShelfRowPacker.kt`：书架条目按行 / 页
 *    切半开区间；本件不切行、不分页，只给单条横向滚动偏移。
 */

// ─────────────────────────── 夹取相位 ───────────────────────────

/**
 * 居中相位：本次选中项落在「一屏放得下 / 正中 / 贴首端 / 贴末端」哪一档。
 *
 * 相位由偏移是否被两端夹取决定，不依赖页签在列表里的遍历次序；并列口径固定：理想偏移 ≤ 0
 * 归 [EDGE_START]，理想偏移 ≥ 最大可滚偏移归 [EDGE_END]，其余归 [CENTERED]。
 */
enum class TabStripFit {

    /** 总宽 ≤ 视口宽：条带一屏放得下，不滚动，目标偏移恒为 0。 */
    FITS_VIEWPORT,

    /** 选中页签居中落在视口内，理想偏移未触两端。 */
    CENTERED,

    /** 居中需要向左滚出条带首端，夹取到首端：目标偏移 0，选中页签左缘贴视口左缘口径。 */
    EDGE_START,

    /** 居中需要向右滚过条带末端，夹取到末端：目标偏移等于最大可滚偏移。 */
    EDGE_END,
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 入口拒绝原因码：与 [TabStripCenterState.Rejected] 分支一一对应，供上层按码提示，
 * 不靠匹配字符串猜状态。
 */
enum class TabStripCenterRejectReason {

    /** 页签宽度列表为空；不按空条静默出 0 偏移。 */
    EMPTY_TABS,

    /** 选中索引 < 0 或 ≥ 页签数；索引侧不就近夹取兜底。 */
    INDEX_OUT_OF_RANGE,

    /** 任一页签宽度为负；不夹到 0。 */
    NEGATIVE_TAB_WIDTH,

    /** 视口宽为零或为负；几何不可计算，不按 1px 兜底。 */
    VIEWPORT_INVALID,

    /** 首 / 末内边距或页签间距为负；内边距侧不就近夹取。 */
    INSET_INVALID,
}

// ─────────────────────────── 判定终态 ───────────────────────────

/**
 * 页签居中偏移判定状态机终态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 生命周期：入口校验 → [Resolved]（几何合法，给目标偏移与夹取相位）/ [Rejected]
 * （边界输入留痕，原因 + 可读实值）。
 */
sealed interface TabStripCenterState {

    /**
     * 已解析：几何合法，给出把选中页签带到目标位置所需的滚动偏移。
     *
     * @property selectedIndex 命中的选中索引（合法闭区间内）。
     * @property offset 目标滚动偏移（px，非负）；[TabStripFit.FITS_VIEWPORT] 时恒为 0，
     *   其余档落在 [0, maxOffset] 闭区间内。
     * @property fit 夹取相位：一屏放得下 / 正中 / 贴首端 / 贴末端。
     * @property viewportWidth 视口宽（px，入参原值留痕）。
     * @property contentWidth 条带内容总宽：首内边距 + 各页签宽 + 页签间距 + 末内边距。
     * @property selectedLeft 选中页签左缘在内容坐标中的 px。
     * @property selectedRight 选中页签右缘在内容坐标中的 px。
     * @property maxOffset 最大可滚偏移：max(contentWidth − viewportWidth, 0)。
     */
    data class Resolved(
        val selectedIndex: Int,
        val offset: Int,
        val fit: TabStripFit,
        val viewportWidth: Int,
        val contentWidth: Int,
        val selectedLeft: Int,
        val selectedRight: Int,
        val maxOffset: Int,
    ) : TabStripCenterState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认偏移 / 默认档。
     */
    data class Rejected(
        val reason: TabStripCenterRejectReason,
        val message: String,
    ) : TabStripCenterState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 判定事件；本状态机无内存态，事件只携带本次判定输入，不携带上一态快照。
 */
sealed interface TabStripCenterEvent {

    /**
     * 发起一次「选中页签滚到居中」的偏移判定。
     *
     * @property tabWidths 各页签宽（px）；负值落 [TabStripCenterRejectReason.NEGATIVE_TAB_WIDTH]，
     *   空列表落 [TabStripCenterRejectReason.EMPTY_TABS]。
     * @property viewportWidth 视口宽（px）；非正落 [TabStripCenterRejectReason.VIEWPORT_INVALID]。
     * @property selectedIndex 选中页签索引；越界落 [TabStripCenterRejectReason.INDEX_OUT_OF_RANGE]。
     * @property leadingPadding 条带首端内边距（px）；负值落 [TabStripCenterRejectReason.INSET_INVALID]。
     * @property trailingPadding 条带末端内边距（px）；负值同上。
     * @property tabGap 相邻页签之间的间距（px）；负值同上。
     */
    data class Select(
        val tabWidths: List<Int>,
        val viewportWidth: Int,
        val selectedIndex: Int,
        val leadingPadding: Int = 0,
        val trailingPadding: Int = 0,
        val tabGap: Int = 0,
    ) : TabStripCenterEvent
}

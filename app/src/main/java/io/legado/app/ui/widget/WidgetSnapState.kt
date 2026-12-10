package io.legado.app.ui.widget

/**
 * WB268 · 部件拖拽排序吸附落位状态机（ui/widget 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「拖拽中的部件按中心点吸附到最近网格槽位、算出跨行重排后被拖件的
 * 落位索引与邻件平移方向」的输入模型、sealed 状态、事件与集中阈值。列数推算与夹取归
 * `ui/main/GridColumnResolver`；条目逐行逐页装填归 `core/shelf/ShelfRowPacker`；手势反馈
 * 帧编排归 `core/component/ComponentFeedbackChain`；RecyclerView 拖拽粘合归同包
 * `recycler/ItemTouchCallback`；多选拖拽归同包 `recycler/DragSelectTouchHelper`；纪年刻度
 * 一维吸附归同包 `InkTimelineView`。本件不复制、不改写上述任何规则，也不画 View、不取平台
 * 测量值、不读全局配置。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*` / 跨包 `ui.*` 件，可在普通 JVM 单测内
 * 直接构造与断言；非法输入一律落 [WidgetSnapState.Rejected] 封闭分支，禁 `null`、禁默认值
 * 兜底、禁静默降级。
 */

/**
 * 吸附落位阈值集中表：槽位网格口径与容差带占比各一处定义，规则代码内禁散落魔法数。
 * 规格有出处的逐条锚到 `文件:行号`；规格未给的标「兜底」并写明取值理由（W21）。
 */
object WidgetSnapThresholds {

    /**
     * 吸附容差带占单元格比例：拖拽中心点到槽位中心的横纵距离不超过该比例的单元格跨度，
     * 记为稳固吸附（[WidgetSnapState.Landed.firmSnap] = true）；超出仍吸附最近槽位，但留痕
     * 为弱吸附，交宿主反馈层决定提示强度。
     *
     * 锚点（W21）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
     * `Contract.DISMISS_THRESHOLD = 0.15f`。沿用其 0.15 手势阈值占比；本件口径为几何容差
     * 带，不参与 Sheet 关闭 / 回弹判定，两套语义互不替代。
     */
    const val DEFAULT_SNAP_BAND_FRACTION: Double = 0.15

    /**
     * 列数上限参照值：5。本件不夹取列数（列数推算归 `ui/main/GridColumnResolver`），此处
     * 仅登记同仓参照口径，锚 `app/src/main/java/io/legado/app/ui/main/GridColumnState.kt:52`
     * `GridColumnThresholds.DEFAULT_MAX_COLUMNS = 5`；入参列数是否合法只做「非正」闸判。
     */
    const val REFERENCE_MAX_COLUMNS: Int = 5
}

/**
 * 一次吸附落位请求快照（不可变）：槽位总数、每行列数、被拖件当前索引与拖拽中心点全部由
 * 调用方注入；坐标为归一化占网格比例（0..1 为网格内，负值拒绝，≥1 落越界拒绝）。
 *
 * @property itemCount 槽位总数（网格内可落位槽位数）；须 > 0
 * @property columns 每行列数；须 > 0
 * @property sourceIndex 被拖件在原列表中的索引；须落在 [0, itemCount)
 * @property centerX 拖拽部件中心点横坐标（归一化占网格宽）；须 ≥ 0
 * @property centerY 拖拽部件中心点纵坐标（归一化占网格高）；须 ≥ 0
 */
data class WidgetSnapRequest(
    val itemCount: Int,
    val columns: Int,
    val sourceIndex: Int,
    val centerX: Double,
    val centerY: Double,
)

/**
 * 拒绝原因码：六类非法输入各一枚显式码；不存在裸字符串原因、不存在 `null` 兜底、不存在
 * 静默降级成默认槽位。
 */
enum class WidgetSnapRejectReason {

    /** 槽位数为零：`itemCount ≤ 0`，网格没有可落位槽位，交调用方修正数据口径。 */
    SLOT_COUNT_ZERO,

    /** 列数非正：`columns ≤ 0`，行列网格无法闭合，交调用方修正布局口径。 */
    COLUMNS_NOT_POSITIVE,

    /** 拖拽点为负：`centerX < 0` 或 `centerY < 0`，坐标在网格起点之外。 */
    DRAG_POINT_NEGATIVE,

    /** 目的槽位越界：吸附出的行列或槽位索引落在末行末列之外，合法区间 [0, itemCount)。 */
    TARGET_SLOT_OUT_OF_BOUNDS,

    /** 同槽位重复落位：目的槽位与源槽位相同，重排序列不发生变化。 */
    SAME_SLOT_DROP,

    /** 跨行重排后索引倒挂：源索引越界，或重排落位索引不落在合法槽位内，序关系无法闭合。 */
    REORDER_INDEX_INVERTED,
}

/**
 * 邻件平移方向：源件抽出后，被挤动的邻件朝列表前端还是后端平移一位。
 */
enum class WidgetSnapShiftDirection {

    /** 源在前、目标在后：源与目标之间的邻件朝列表前端平移一位（索引 −1）。 */
    NEIGHBORS_SHIFT_TOWARD_FRONT,

    /** 源在后、目标在前：目标与源之间的邻件朝列表后端平移一位（索引 +1）。 */
    NEIGHBORS_SHIFT_TOWARD_BACK,
}

/**
 * 吸附落位结论（sealed 两族）：已落位 / 拒绝。
 *
 * 接受态一律携带目标槽位、行列、重排落位索引与邻件平移区间；拒绝态原样保留触发拒绝的
 * 输入，便于改输入后直接重试。
 */
sealed interface WidgetSnapState {

    /**
     * 已落位：中心点吸附到合法槽位，重排索引与邻件平移区间已算出。
     *
     * @property sourceIndex 被拖件在原列表中的索引
     * @property targetSlot 吸附目标槽位（行-major 索引）
     * @property targetRow 目标槽位所在行（从 0 起）
     * @property targetColumn 目标槽位所在列（从 0 起）
     * @property landIndex 重排后被拖件的最终索引（等于目标槽位）
     * @property shiftDirection 邻件平移方向
     * @property shiftedRange 受平移影响的邻件索引区间（原列表口径，不含源件自身）
     * @property firmSnap 是否落在吸附容差带内（稳固吸附 / 弱吸附留痕）
     * @property request 触发本结论的原始输入快照
     */
    data class Landed(
        val sourceIndex: Int,
        val targetSlot: Int,
        val targetRow: Int,
        val targetColumn: Int,
        val landIndex: Int,
        val shiftDirection: WidgetSnapShiftDirection,
        val shiftedRange: IntRange,
        val firmSnap: Boolean,
        val request: WidgetSnapRequest,
    ) : WidgetSnapState

    /**
     * 拒绝：输入未通过校验，未产出槽位与重排索引。
     *
     * @property reason 拒绝原因码
     * @property detail 人读明细（含非法入参原值），供宿主落日志与回退展示
     * @property request 被拒绝的原始输入快照（原样保留，不补默认值）
     */
    data class Rejected(
        val reason: WidgetSnapRejectReason,
        val detail: String,
        val request: WidgetSnapRequest,
    ) : WidgetSnapState
}

/**
 * 状态机事件：唯一入口。宿主只发事件、不直接改 [WidgetSnapState]；归约规则见
 * [WidgetSnapResolver]，纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface WidgetSnapEvent {

    /**
     * 发起一次吸附落位：按携带的输入快照走校验 → 吸附最近槽位 → 越界 / 同槽闸 → 重排索引。
     *
     * @property request 吸附落位输入快照
     */
    data class Snap(val request: WidgetSnapRequest) : WidgetSnapEvent
}

package io.legado.app.ui.main

/**
 * WB252 · 主界面侧滑抽屉拖拽开合判定状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「一次拖拽手势 → 按抽屉宽度占比与松手速度判定展开 / 收起 / 回弹」
 * 的生命周期快照与事件定义；跟手位移渲染、弹簧回弹动画、返回键吞并归宿主视觉层。
 * 书架网格列数与间距归同包 [GridColumnResolver] / [ShelfGridInsetFitter]，行架位归
 * core/shelf/ShelfRowPacker，手势反馈帧编排归 core/component/ComponentFeedbackChain，
 * 本件不复制、不改写上述任何规则。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*`，不碰平台 / 网络 / Compose / 时钟，
 * 可在普通 JVM 单测内直接构造与断言；非法输入一律落 [DrawerDragState.Rejected] 封闭
 * 分支，禁 `null`、禁默认值兜底、禁静默降级。
 */

/**
 * 抽屉当前开合相位：判定与回弹都以原相位为基准。
 */
enum class DrawerPhase {

    /** 收起态：抽屉贴边不可见。 */
    CLOSED,

    /** 展开态：抽屉完整露出。 */
    OPEN,
}

/**
 * 松手判定结论：展开、收起，或未过阈值回弹到原相位。
 */
enum class DrawerDecision {

    /** 判定展开：拖拽占比过阈值，或同向快速甩动达标。 */
    OPEN,

    /** 判定收起：推回占比过阈值，或反向快速甩动达标。 */
    CLOSE,

    /** 未过阈值：回弹到拖拽开始前的原相位。 */
    SPRING_BACK,
}

/**
 * 位移越界夹取方向：拖拽位移先夹到 [−抽屉宽, 抽屉宽] 并回报，禁静默夹取。
 */
enum class DrawerClampReason {

    /** 未越界：原值即落在 [−width, width] 内。 */
    NONE,

    /** 正向位移超过抽屉宽：夹到上界 +width。 */
    ABOVE_WIDTH,

    /** 负向位移小于 −抽屉宽：夹到下界 −width。 */
    BELOW_NEGATIVE_WIDTH,
}

/**
 * 夹取回报：越界原值、夹取后值与方向；未越界方向为 [DrawerClampReason.NONE]。
 *
 * 夹取不许静默：每条收敛分支都落到本回报的一个取值，供宿主落日志与回退展示。
 *
 * @property original 夹取前的原始位移（越界值原样留痕，不被改写）
 * @property clamped 夹取后位移，落在 [−drawerWidthPx, drawerWidthPx] 内
 * @property reason 夹取方向码
 */
data class DrawerClampReport(
    val original: Float,
    val clamped: Float,
    val reason: DrawerClampReason,
)

/**
 * 拒绝原因：每条边界分支显式登记，禁 `null` 兜底、禁静默吞事件。
 *
 * 被拒绝的事件不写入开合快照；拒绝前状态随 [DrawerDragState.Rejected] 原样保留。
 */
enum class DrawerRejectReason {

    /** 抽屉宽非正（≤ 0）：没有可换算占比的几何基准。 */
    WIDTH_NOT_POSITIVE,

    /** 位移为零：手势未产生可判定的开合位移。 */
    DISPLACEMENT_ZERO,

    /** 速度方向与位移反向：松手速度符号与拖拽位移符号相反，手势不自洽，不按速度加成判定。 */
    VELOCITY_OPPOSES_DISPLACEMENT,

    /** 阈值比例越界：比例不在 (0, 1) 开区间，或速度下限为负；标量非法不兜底成默认值。 */
    THRESHOLD_RATIO_OUT_OF_RANGE,

    /** 同手势重复提交：已有在拖手势时再次提交同一手势标识（或并发抢占另一标识）。 */
    DUPLICATE_GESTURE,

    /** 无在拖手势却提交更新 / 松手事件：事件顺序与状态相位不匹配。 */
    GESTURE_NOT_ACTIVE,

    /** 输入非有限值（NaN / ±Inf）：无法夹取与比较，不落判定态。 */
    VALUE_NOT_FINITE,
}

/**
 * 抽屉拖拽快照（sealed 四态）。
 *
 * 态族：无在拖 [Idle] → 拖拽中 [Dragging]（登记手势标识、抽屉宽与最近位移 / 速度）→
 * 松手判定 [Resolved]（结论 + 落点占比 + 夹取回报）；非法输入落 [Rejected] 并携带
 * 原因码与拒绝前快照。
 */
sealed class DrawerDragState {

    /**
     * 无在拖：初始态 / 拖拽取消后；携带当前开合相位，不登记手势。
     *
     * @property phase 当前抽屉相位
     */
    data class Idle(val phase: DrawerPhase) : DrawerDragState()

    /**
     * 拖拽中：手指按住抽屉沿开合方向滑动的过渡态；只登记最近一帧位移与速度，不写入
     * 最终开合结论。
     *
     * @property phase 拖拽开始前的原相位
     * @property gestureId 本次手势唯一标识（重复提交判定基准）
     * @property drawerWidthPx 抽屉完全展开宽度（px，> 0）
     * @property displacementPx 最近帧位移（沿拉开方向为正，推回方向为负）
     * @property velocityPxPerSec 最近帧松手速度（px/s，符号同位移方向）
     */
    data class Dragging(
        val phase: DrawerPhase,
        val gestureId: String,
        val drawerWidthPx: Float,
        val displacementPx: Float,
        val velocityPxPerSec: Float,
    ) : DrawerDragState()

    /**
     * 已判定：松手后按占比阈值与速度加成收口。
     *
     * @property decision 判定结论（展开 / 收起 / 回弹）
     * @property phaseAfter 判定后的抽屉相位；回弹时与原相位一致
     * @property gestureId 收口手势标识
     * @property fraction 落点占比：展开方向为拉开占比，收起方向为推回占比，落在 [0, 1]
     * @property clamp 位移越界夹取回报；未越界方向为 [DrawerClampReason.NONE]
     */
    data class Resolved(
        val decision: DrawerDecision,
        val phaseAfter: DrawerPhase,
        val gestureId: String,
        val fraction: Float,
        val clamp: DrawerClampReport,
    ) : DrawerDragState()

    /**
     * 拒绝：事件未通过校验，未写入开合快照。
     *
     * @property reason 拒绝原因码
     * @property stateBefore 拒绝前快照原样保留，便于改输入后直接重试
     */
    data class Rejected(
        val reason: DrawerRejectReason,
        val stateBefore: DrawerDragState,
    ) : DrawerDragState()

    companion object {

        /**
         * 开合判定阈值占比：拖拽占抽屉宽达到该比例即判定过阈值。
         *
         * 锚点（W21）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:94`
         * `Contract.DISMISS_THRESHOLD = 0.15f`（低段阈值，严格 `<` 判关闭；本件展开 /
         * 收起同口径取 `≥` 判过阈值，恰等于 0.15f 算达标）。
         */
        const val DEFAULT_OPEN_THRESHOLD_RATIO: Float = 0.15f

        /**
         * 速度加成阈值：松手速度绝对值超过该值（px/s）即按同向甩动判定，占比未过阈值
         * 也可收口。
         *
         * 锚点（W21）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:98`
         * `Contract.DISMISS_VELOCITY_PX_PER_SEC = 600f`（严格 `>` 判达标，恰等于 600f
         * 不算达标）。
         */
        const val DEFAULT_FLICK_VELOCITY_PX_PER_SEC: Float = 600f

        /** 初始态：抽屉收起、无在拖手势。 */
        val Initial: DrawerDragState = Idle(DrawerPhase.CLOSED)
    }
}

/**
 * 抽屉拖拽事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [DrawerDragState]；事件分按下、滑动更新、松手判定、
 * 取消四组。归约规则见 [DrawerDragJudger]，纯函数，不碰平台 / 网络 / Compose。
 */
sealed interface DrawerDragEvent {

    /**
     * 按下开始拖拽：登记手势标识与抽屉宽，进拖拽中态。
     *
     * @property gestureId 本次手势唯一标识（同手势重复提交判定基准）
     * @property drawerWidthPx 抽屉完全展开宽度（px，必须 > 0）
     */
    data class DragStart(
        val gestureId: String,
        val drawerWidthPx: Float,
    ) : DrawerDragEvent

    /**
     * 滑动更新：拖拽中连续上报位移与速度；只刷新拖拽中快照，不产生开合结论。
     *
     * @property gestureId 本次手势标识，须与在拖手势一致
     * @property displacementPx 累计位移（沿拉开方向为正）
     * @property velocityPxPerSec 最近帧速度（px/s，符号同位移方向）
     */
    data class DragUpdate(
        val gestureId: String,
        val displacementPx: Float,
        val velocityPxPerSec: Float,
    ) : DrawerDragEvent

    /**
     * 松手判定：按占比阈值与速度加成收口为展开 / 收起 / 回弹；位移先夹到
     * [−width, width] 并回报。
     *
     * @property gestureId 本次手势标识，须与在拖手势一致
     * @property displacementPx 松手累计位移（沿拉开方向为正）
     * @property velocityPxPerSec 松手速度（px/s，符号同位移方向）
     */
    data class DragRelease(
        val gestureId: String,
        val displacementPx: Float,
        val velocityPxPerSec: Float,
    ) : DrawerDragEvent

    /** 拖拽取消：回到无在拖态，相位保持原样，不产生判定结论。 */
    object DragCancel : DrawerDragEvent
}

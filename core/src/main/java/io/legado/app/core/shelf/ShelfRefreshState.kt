package io.legado.app.core.shelf

/**
 * 书架刷新指示器拒绝原因码封闭集合：非法边界输入被显式挡回，记忆仍可信；细节文案进
 * [ShelfRefreshState.Rejected.detail]，原因码供接入层逐字对账 / 埋点 / 单测断言。
 *
 * 为什么用枚举码而不是自由文案：文案可改，原因码必须稳定；码本身不散落魔法字符串。
 */
enum class ShelfRefreshRejectReason {

    /** 下拉距离为负：手势未产生有效下拉位移，拒收，不回退成零距离下拉。 */
    NEGATIVE_DISTANCE,

    /** 阈值配置非正（触发距离 ≤ 0、最大下拉小于触发距离、最短展示时长 < 0）：配置不成立，整态拒收。 */
    NON_POSITIVE_THRESHOLD,

    /** 时刻倒退：事件携带的毫秒时刻早于状态已记录时刻，时钟不可回拨，拒收避免重开计时。 */
    CLOCK_REGRESSION,

    /** 当前状态不接受该事件（如空闲态上报成功、下拉中态上报失败）：显式拒收，不静默吞成空态。 */
    ILLEGAL_TRANSITION,
}

/**
 * 刷新指示器可调阈值与哨兵集中定义；禁在机器体内散落魔法数。
 *
 * 〔W21 兜底取证〕`docs/落文-规格切片/切片-10-书架页.md` 全文为竖排卡片排布与已读 /
 * 未读进度口径，无下拉手势距离条目；`docs/落文-规格切片/切片-15-全局动效铁律.md:7`
 * 仅给加载指示器「三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」，未给触发距离、
 * 最短展示停留时长与下拉夹取上限。下列三项均为工程兜底：
 * - 触发距离取 120px：高于短触滑动噪声、低于整屏高度三分之一；
 * - 最短展示时长取 400ms：短于 200ms 视觉不可辨，长于 600ms 动画循环会与节奏打架；
 * - 最大下拉取 240px：橡皮筋式夹取上限，超出后距离不再增长，防下拉占满整屏。
 * 规格补手势阈值口径后以规格为准并回填本件锚行。
 */
object ShelfRefreshThreshold {

    /** 触发刷新的下拉距离下限（px，兜底值，理由见上）。 */
    const val TRIGGER_DISTANCE_PX: Double = 120.0

    /** 刷新指示器最短展示时长（ms，兜底值，防一闪而过）。 */
    const val MIN_DISPLAY_MS: Long = 400L

    /** 下拉距离夹取上限（px，兜底值，超出按此值回报并计入进度）。 */
    const val MAX_PULL_DISTANCE_PX: Double = 240.0
}

/**
 * 刷新指示器阈值配置快照：距离口径为 px，时长口径为 ms；不可变，机器每次裁决先校验本配置。
 *
 * @param triggerDistancePx 触发刷新的下拉距离下限；必须 > 0
 * @param minDisplayMs 刷新指示器最短展示时长；必须 ≥ 0
 * @param maxPullDistancePx 下拉距离夹取上限；必须不小于触发距离
 */
data class ShelfRefreshConfig(
    val triggerDistancePx: Double,
    val minDisplayMs: Long,
    val maxPullDistancePx: Double,
) {

    companion object {
        /** 默认配置：三项兜底阈值全部取自 [ShelfRefreshThreshold]。 */
        val DEFAULT: ShelfRefreshConfig = ShelfRefreshConfig(
            triggerDistancePx = ShelfRefreshThreshold.TRIGGER_DISTANCE_PX,
            minDisplayMs = ShelfRefreshThreshold.MIN_DISPLAY_MS,
            maxPullDistancePx = ShelfRefreshThreshold.MAX_PULL_DISTANCE_PX,
        )
    }
}

/**
 * 刷新指示器事件封闭集合；机器只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件命名对齐既有 [ShelfAction] 体例（`core/.../shelf/ShelfReducer.kt:9-39`）：事件携带
 * 必要参数，不持有平台类型；时刻一律由入参显式传入毫秒值，机器不读系统时钟。
 */
sealed interface ShelfRefreshEvent {

    /**
     * 下拉距离更新（手势位移增量后的累计下拉距离）。
     *
     * @param distancePx 当前累计下拉距离（px）；负值落 [ShelfRefreshRejectReason.NEGATIVE_DISTANCE]
     * @param nowMs 事件发生时刻（毫秒）；与状态已记时刻比较，倒退落时钟倒退拒收
     */
    data class Pull(val distancePx: Double, val nowMs: Long) : ShelfRefreshEvent

    /** 松手：下拉中未达阈值回空闲；已达阈值的武装态由 [Trigger] 转入刷新中。 */
    data object Release : ShelfRefreshEvent

    /**
     * 触发刷新（下拉达阈值松手或上层主动 / 自动刷新）。
     *
     * @param nowMs 触发时刻（毫秒）；刷新中重复触发幂等，不重启计时
     */
    data class Trigger(val nowMs: Long) : ShelfRefreshEvent

    /**
     * 本轮刷新成功回流。
     *
     * @param nowMs 成功时刻（毫秒）；距开始时刻不足最短展示时长则延后收起并回报剩余
     */
    data class Succeeded(val nowMs: Long) : ShelfRefreshEvent

    /**
     * 本轮刷新失败回流。
     *
     * @param errorCode 失败错误码（非空白）；进错误态并保留，重试编排归上层
     * @param detail 人类可读失败细节，供提示与单测逐字断言；无细节传 null
     */
    data class Failed(val errorCode: String, val detail: String?) : ShelfRefreshEvent

    /**
     * 延后收起计时推进：完成态按当前时刻扣减最短展示剩余，归零后回空闲。
     *
     * @param nowMs 推进时刻（毫秒）；早于开始时刻落时钟倒退拒收
     */
    data class Advance(val nowMs: Long) : ShelfRefreshEvent
}

/**
 * 书架刷新指示器状态封闭集合（不可变快照）；一切迁移只走 [ShelfRefreshMachine]。
 *
 * 〔分工〕本件只管「书架下拉刷新与自动刷新的指示器状态」：下拉距离到触发阈值、刷新中禁止
 * 重复触发、最短展示时长防闪、失败保留错误态；书目数据回流归 [ShelfReducer]，书目生命周期
 * 粗态（含 REFRESHING）归 [ShelfState]，失败重试次数与备用地址切换归 RSS 侧 FeedFailover
 * 机器，本件不引用它们的私有符号。
 *
 * 〔边界口径〕距离为负、阈值非正、时刻倒退、非法迁移均显式成态并带原因；不返回 null、不造
 * 空白壳、不静默降级。延后收起必须回报剩余时长，禁静默直接收起。
 */
sealed interface ShelfRefreshState {

    /** 空闲：无下拉手势、无刷新任务，指示器不可见。 */
    data object Idle : ShelfRefreshState

    /**
     * 下拉中：手势产生有效位移但未达触发阈值。
     *
     * @param requestedPx 手势原始请求距离（px，未夹取）
     * @param clampedPx 夹取到 [ShelfRefreshConfig.maxPullDistancePx] 后的实际距离（px）
     * @param progress 触发进度 0..1（夹取距离 / 触发距离，封顶 1），供指示器按比例绘制
     */
    data class Pulling(
        val requestedPx: Double,
        val clampedPx: Double,
        val progress: Double,
    ) : ShelfRefreshState

    /**
     * 刷新中：指示器展示，本轮任务进行中；重复触发幂等，不重启开始时刻。
     *
     * @param startedAtMs 本轮刷新开始时刻（毫秒，入参显式传入）
     */
    data class Refreshing(val startedAtMs: Long) : ShelfRefreshState

    /**
     * 刷新完成（延后收起）：成功回流时距开始时刻不足最短展示时长，指示器保留到剩余归零。
     *
     * @param startedAtMs 本轮刷新开始时刻（毫秒）
     * @param remainingMs 距最短展示时长归零的剩余毫秒；必须 > 0，归零由 [ShelfRefreshEvent.Advance] 收回空闲
     */
    data class Completed(val startedAtMs: Long, val remainingMs: Long) : ShelfRefreshState

    /**
     * 刷新失败：错误态保留，携带错误码与细节；不自动重试，重试编排归上层机器。
     *
     * @param errorCode 失败错误码（非空白）
     * @param detail 失败细节；无细节为空串
     * @param startedAtMs 本轮刷新开始时刻（毫秒），供上层对账本轮时长
     */
    data class Failed(
        val errorCode: String,
        val detail: String,
        val startedAtMs: Long,
    ) : ShelfRefreshState

    /**
     * 显式拒绝：距离为负 / 阈值非正 / 时刻倒退 / 非法迁移；不静默忽略、不回退默认态。
     *
     * @param reason 拒绝原因码
     * @param detail 人类可读拒收细节，点名距离 / 时刻 / 事件，供提示与单测逐字断言
     */
    data class Rejected(
        val reason: ShelfRefreshRejectReason,
        val detail: String,
    ) : ShelfRefreshState
}

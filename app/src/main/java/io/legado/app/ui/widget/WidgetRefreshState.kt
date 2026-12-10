package io.legado.app.ui.widget

/**
 * WB310 · 桌面小部件刷新节流与空态降级判定状态件（ui/widget 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「一次部件刷新触发该不该重绘」的输入模型、sealed 结论态、触发事件与
 * 集中节流阈值。节流裁决的归约规则归同包 [WidgetRefreshPlanner]；书架条目装填、视图绑定与
 * 部件生命周期归宿主视图层；本件不画 View、不取平台测量值、不读全局配置、不访问系统时钟。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*` / 跨包 `ui.*` 件，可在普通 JVM 单测内
 * 直接构造与断言；非法输入一律落 [WidgetRefreshState.Rejected] 封闭分支，禁 `null`、
 * 禁默认值兜底、禁静默降级。
 *
 * 三类核心语义：
 *  - 最小间隔内重复刷新合并：间隔窗口内再次触发，本次不重绘，归入待刷集合，计为一次合并触发；
 *  - 书架为空降级空态：条目数为 0 时落空态结论，不按内容刷新重绘，也不抛异常；
 *  - 数据未变跳过重绘：数据集指纹与上一轮一致时跳过本次重绘。
 */

/**
 * 刷新节流阈值集中表：间隔口径只在此处定义，规则代码内禁散落魔法数（W21）。
 */
object WidgetRefreshThresholds {

    /**
     * 默认最小刷新间隔（毫秒）：距上一次刷新不足该间隔的触发一律合并进待刷集合。
     *
     * 锚点（W21）：**兜底取值**。规格切片与既有部件件均未给小部件重绘节流间隔；取 60_000L
     * （一分钟）——桌面部件非高频交互面，重绘节流粒度以分钟计即可，过短退化为无节流，过长
     * 则新条目回显滞后。规格后续补间隔条目后回填此处，并同步改单测夹具。
     */
    const val DEFAULT_MIN_INTERVAL_MS: Long = 60_000L
}

/**
 * 拒绝原因码：非法输入各一枚显式码；不存在裸字符串原因、不存在 `null` 兜底、不存在静默降级。
 */
enum class WidgetRefreshRejectReason {

    /** 最小间隔为负：`minIntervalMs < 0`，节流窗口无法闭合，交调用方修正阈值口径。 */
    MIN_INTERVAL_NEGATIVE,

    /** 时钟回拨：当前毫秒早于上一次刷新毫秒，先后序倒挂，间隔无法确定，交调用方核对时钟源。 */
    CLOCK_ROLLBACK,

    /** 条目数为负：`entryCount < 0`，书架条目口径不合法；条目数为 0 属合法空态，不走本码。 */
    ENTRY_COUNT_NEGATIVE,

    /** 触发序列为空：归约入口收到零条触发事件，无输入快照可裁决。 */
    TRIGGER_SEQUENCE_EMPTY,
}

/**
 * 上一次刷新时间的取数口径：首次落地（历史缺失）与已知上一次刷新分别封成封闭分支，
 * 不以可空 `Long?` 表达「缺失」，避免调用面在空值上分叉。
 */
sealed interface WidgetRefreshHistory {

    /** 历史缺失：本部件尚无任何刷新记录，不参与间隔节流，按首轮刷新裁决。 */
    object Missing : WidgetRefreshHistory

    /**
     * 已知上一次刷新。
     *
     * @property lastRefreshMs 上一次刷新距纪元的毫秒值；须非负，且不晚于当前毫秒
     */
    data class Known(val lastRefreshMs: Long) : WidgetRefreshHistory
}

/**
 * 一次刷新触发快照（不可变）：时间、阈值、书架规模与数据集指纹全部由调用方注入；
 * 本件不读取系统时钟、不做 IO，指纹由调用方按条目内容派生后传入。
 *
 * @property history 上一次刷新时间口径（缺失 / 已知）
 * @property nowMs 本次触发距纪元的毫秒值；由调用方注入，裁决本身不调时钟 API
 * @property minIntervalMs 最小刷新间隔（毫秒）；须 ≥ 0
 * @property entryCount 当前书架条目数；0 为合法空态，负值非法
 * @property fingerprint 当前书架内容指纹；与 [previousFingerprint] 比较判未变
 * @property previousFingerprint 上一轮刷新时的书架内容指纹；首轮可传空串
 */
data class WidgetRefreshRequest(
    val history: WidgetRefreshHistory,
    val nowMs: Long,
    val minIntervalMs: Long,
    val entryCount: Int,
    val fingerprint: String,
    val previousFingerprint: String,
)

/**
 * 刷新裁决结论（sealed 五族）：立即刷新 / 间隔内合并 / 空态降级 / 未变跳过 / 拒绝。
 *
 * 接受族一律携带触发本结论的原始请求快照，便于追溯与改输入后重试；拒绝族原样保留
 * 触发拒绝的输入，不补默认值。
 */
sealed interface WidgetRefreshState {

    /**
     * 立即刷新：已过节流间隔且内容有变，宿主可重绘部件。
     *
     * @property elapsedMs 距上一次刷新经过的毫秒；首轮刷新（历史缺失）记 0
     * @property firstLaunch 是否为首轮触发（历史缺失，无间隔节流依据）
     * @property request 触发本结论的原始请求快照
     */
    data class RefreshNow(
        val elapsedMs: Long,
        val firstLaunch: Boolean,
        val request: WidgetRefreshRequest,
    ) : WidgetRefreshState

    /**
     * 间隔内合并：本次触发落在最小间隔窗口内，本次不重绘，与待刷集合合并为一次挂起刷新。
     *
     * @property remainingMs 距可刷新窗口剩余的毫秒数；非负
     * @property coalescedTriggerCount 本次归约中被合并进同一挂起刷新的触发次数；单条触发记 1
     * @property request 触发本结论的原始请求快照
     */
    data class DeferWithinInterval(
        val remainingMs: Long,
        val coalescedTriggerCount: Int,
        val request: WidgetRefreshRequest,
    ) : WidgetRefreshState

    /**
     * 空态降级：书架条目数为 0，不按内容刷新重绘，宿主改挂空态展示，不因空列表崩溃。
     *
     * @property request 触发本结论的原始请求快照
     */
    data class EmptyShelf(val request: WidgetRefreshRequest) : WidgetRefreshState

    /**
     * 未变跳过：当前指纹与上一轮一致，条目内容未变，本次跳过重绘。
     *
     * @property fingerprint 与上一轮一致的内容指纹
     * @property request 触发本结论的原始请求快照
     */
    data class SkippedUnchanged(
        val fingerprint: String,
        val request: WidgetRefreshRequest,
    ) : WidgetRefreshState

    /**
     * 拒绝：输入未通过校验，未产出任何刷新动作结论。
     *
     * @property reason 拒绝原因码
     * @property detail 人读明细（含非法入参原值），供宿主落日志与回退展示
     * @property request 被拒绝的原始输入快照（原样保留，不补默认值）
     */
    data class Rejected(
        val reason: WidgetRefreshRejectReason,
        val detail: String,
        val request: WidgetRefreshRequest,
    ) : WidgetRefreshState
}

/**
 * 刷新裁决事件：唯一入口形态。宿主只发事件、不直接改 [WidgetRefreshState]；归约规则见
 * [WidgetRefreshPlanner]，纯函数，不碰平台 / 网络 / Compose，不取系统时钟。
 */
sealed interface WidgetRefreshEvent {

    /**
     * 发起一次刷新触发：按携带的请求快照走校验 → 空态闸 → 未变闸 → 间隔节流裁决。
     *
     * @property request 刷新触发输入快照
     */
    data class Trigger(val request: WidgetRefreshRequest) : WidgetRefreshEvent
}

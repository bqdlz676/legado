package io.legado.app.core.port

/**
 * 时间轴宿主行为端口（FU-206，纯 JVM 接缝端口，实现可换）。
 *
 * 〔为什么需要它〕D18 / D19 两路时间面共用同一宿主快照：既有 Compose 轴件
 * `app/src/main/java/io/legado/app/ui/components/Timeline.kt:112`
 * `fun InkTimeline(`，既有 View 轴件
 * `app/src/main/java/io/legado/app/ui/widget/InkTimelineView.kt:22`
 * `class InkTimelineView @JvmOverloads constructor(`。两路必须共用同一 Host
 * 条目表 / 选中位 / 缩放档，禁各写一套轴口径。本端口出 [TimelineHostState]
 * 快照与封闭迁移动作，纯 JVM 单测可钉「两路读同一份快照」。
 *
 * 〔职责边界〕
 * - 本件：条目表 / 选中条目 / 缩放档快照 + 迁移动作；不算年份窗口、不画轴线。
 * - 视觉侧：按快照铺节点与箭头；年份分桶 / 最近邻归 core 既有时间轴内核，本件不重算。
 *
 * 〔共用口径〕[TimelineHostState.entries] 是唯一条目源；选中位 [TimelineHostState.selected]
 * 存条目 id，缩放档 [TimelineHostState.scale] 为非负浮点。两路视觉件不得在本地另存
 * 一份条目表或自算缩放。
 *
 * 〔纯度口径〕零 `android.*` / `io.legado.app.ui.*` import；快照不可变。
 */
interface TimelinePort {

    /** 当前时间轴快照；不可变。 */
    fun snapshot(): TimelineHostState

    /** 登记一次迁移动作；实现只记录 / 转发封闭动作，不在本方法内装配节点内容。 */
    fun dispatch(action: TimelineAction)
}

/**
 * 单条时间轴条目（纯数据，不携平台句柄）。
 *
 * @param id 条目稳定标识；选中位按此 id 回指。
 * @param title 节点标题 / 纪年文案。
 * @param year 公历年份；未知年为 `null`（对应既有 `TimelineNode` 无年分支）。
 */
data class TimelineEntry(
    val id: String,
    val title: String,
    val year: Int?,
)

/**
 * 时间轴宿主快照（纯数据，不可变）。
 *
 * @param entries 条目表；唯一条目源，见 [TimelinePort] 共用口径。
 * @param selected 当前选中条目 id；`null` = 未选中。
 * @param scale 缩放档；非负浮点，端口不替调用方归一档位。
 */
data class TimelineHostState(
    val entries: List<TimelineEntry>,
    val selected: String?,
    val scale: Float,
)

/** 时间轴迁移动作封闭集合；迁移规则不在本件执行，只登记意图。 */
sealed interface TimelineAction {

    /** 整体替换条目表；[entries] 为目标全量表。 */
    data class ReplaceEntries(val entries: List<TimelineEntry>) : TimelineAction

    /** 选中条目；[id] 为目标条目 id，`null` 表示取消选中。 */
    data class SelectEntry(val id: String?) : TimelineAction

    /** 推入缩放档；[scale] 为目标非负浮点。 */
    data class ApplyScale(val scale: Float) : TimelineAction
}

/**
 * 内存假件：快照可切换，动作按发生序留痕。非生产实现。
 *
 * @param initial 初始时间轴快照。
 */
class FakeTimelinePort(initial: TimelineHostState) : TimelinePort {

    private var state: TimelineHostState = initial
    private val recorded: MutableList<TimelineAction> = mutableListOf()

    override fun snapshot(): TimelineHostState = state

    override fun dispatch(action: TimelineAction) {
        recorded += action
        when (action) {
            is TimelineAction.ReplaceEntries -> state = state.copy(entries = action.entries)
            is TimelineAction.SelectEntry -> state = state.copy(selected = action.id)
            is TimelineAction.ApplyScale -> state = state.copy(scale = action.scale)
        }
    }

    /** 脚本切换快照；整体替换而非就地改字段。 */
    fun setSnapshot(next: TimelineHostState) {
        state = next
    }

    /** 已登记动作快照（发生序）；只读。 */
    fun recordedActions(): List<TimelineAction> = recorded.toList()
}

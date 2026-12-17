package io.legado.app.port

import io.legado.app.core.port.TimelineAction
import io.legado.app.core.port.TimelineEntry
import io.legado.app.core.port.TimelineHostState
import io.legado.app.core.port.TimelinePort

/**
 * [TimelinePort] 的 app 侧桥接实现：把时间轴宿主快照接到 Compose 轴件与 View 轴件。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/components/Timeline.kt:112`
 *   `fun InkTimeline(`；`:47` `data class TimelineNode(`、`:54`
 *   `data class TimelineModel(` 既有模型；`:112` 为 Compose 轴件挂载点。
 * - `app/src/main/java/io/legado/app/ui/widget/InkTimelineView.kt:22`
 *   `class InkTimelineView @JvmOverloads constructor(` 既有 View 轴件。
 *
 * 〔接线口径〕D18 / D19 两路共用本 Adapter 透出的同一份 [TimelineHostState] 条目表 /
 * 选中位 / 缩放档；本件不替任一路在本地另存轴数据、不重算年份分桶。映射方法按既有
 * 入参槽预留，Compose / View 绑定点留待调用方改造单按 R3 处理，本件不改既有调用行。
 *
 * 〔未命中显式失败〕选中 id 在条目表中查无对应条目时，[selectedEntry] 透出 `null`，
 * 不回落到首条；条目表为空时 [selectedEntry] 同为 `null`，TODO(R3) 接两路视图刷新。
 */
class TimelinePortAdapter(initial: TimelineHostState) : TimelinePort {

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

    /** 映射条目表；只读透出，两路视图读同一全量表。 */
    fun mappedEntries(): List<TimelineEntry> = state.entries.toList()

    /** 映射选中条目；id 查无或未选中时返回 `null`，不回落首条。 */
    fun selectedEntry(): TimelineEntry? = state.entries.firstOrNull { it.id == state.selected }

    /** 映射缩放档；原样透出，不在适配层归一档位。 */
    fun mappedScale(): Float = state.scale

    /** 已登记迁移动作快照（发生序）；只读。 */
    fun recordedActions(): List<TimelineAction> = recorded.toList()
}

package io.legado.app.ui2.settingspage.state

import io.legado.app.core.host.settingsrows.RowKind
import io.legado.app.core.host.settingsrows.RowsEvent
import io.legado.app.core.host.settingsrows.RowsHostState
import io.legado.app.core.host.settingsrows.RowsMark
import io.legado.app.core.host.settingsrows.RowsResult
import io.legado.app.core.host.settingsrows.RowsState
import io.legado.app.core.host.settingsrows.SettingsRowsHost
import io.legado.app.core.host.settingsrows.SettingsRowsStats
import io.legado.app.core.host.settingsrows.SettingRow

/**
 * 设置行检索桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只做 app 侧 [SettingGroup] / [SettingItem] 模型与 core `settingsrows` 事件 / 快照之间的翻译；
 *  - 标题 / 副标题子串匹配、大小写不敏感、空组隐藏等收口规则全部留在 [SettingsRowsHost]，
 *    本桥不复制规则；
 *  - 搜索命中条目按 core 可见行顺序翻译回 app 模型，分组层级由门面侧保留。
 */
class SettingsRowsBridge(
    private val host: SettingsRowsHost = SettingsRowsHost(),
) {

    /** 行 id → 原始条目映射，用于把 core 快照翻译回 app 模型。 */
    private var itemById: Map<String, SettingItem> = emptyMap()

    /** 最近一次宿主回执；初始为空载的 Empty 态快照。 */
    private var lastResult: RowsResult = RowsResult(
        RowsHostState.Empty(RowsState(emptyList(), emptyList(), emptySet(), "")),
        RowsMark.PLAIN,
        consumed = true,
        reason = null,
    )

    /**
     * 全量条目下发：分组顺序与条目顺序即后续命中平铺顺序。
     */
    fun dataReady(groups: List<SettingGroup>) {
        val rows = groups.flatMap { group ->
            group.items.map { item -> item.toRow(group.id) }
        }
        itemById = groups.flatMap { it.items }.associateBy { it.id }
        lastResult = host.accept(RowsEvent.DataReady(groups.map { it.id }, rows))
    }

    /**
     * 提交检索词；空串由 core 视为清空过滤。
     */
    fun search(q: String) {
        lastResult = host.accept(RowsEvent.Search(q))
    }

    /**
     * 当前命中条目（按 core 可见行顺序翻译回 app 模型；未在映射中的 core 行被跳过）。
     */
    fun matches(): List<SettingItem> =
        snapshot().rows.mapNotNull { row -> itemById[row.id] }

    /** 当前宿主收口快照；Failed 态返回空行快照，不外露 core 失败载体。 */
    fun snapshot(): RowsState = when (val state = lastResult.state) {
        is RowsHostState.Ready -> state.snapshot
        is RowsHostState.Degraded -> state.snapshot
        is RowsHostState.Empty -> state.snapshot
        is RowsHostState.Failed -> RowsState(emptyList(), emptyList(), emptySet(), "")
    }

    /** 当前宿主收口态（Ready / Degraded / Empty / Failed）。 */
    fun state(): RowsHostState = lastResult.state

    /** 当前累计统计只读快照。 */
    fun stats(): SettingsRowsStats = host.stats()

    private fun SettingItem.toRow(groupId: String): SettingRow = SettingRow(
        id = id,
        groupId = groupId,
        title = title,
        subtitle = subtitle,
        kind = kind.toRowKind(),
        enabled = true,
    )

    private fun SettingKind.toRowKind(): RowKind = when (this) {
        is SettingKind.Toggle -> RowKind.SWITCH
        is SettingKind.Slider -> RowKind.SLIDER
        is SettingKind.Choice -> RowKind.CHOICE
        is SettingKind.Plain -> RowKind.ACTION
    }
}

package io.legado.app.ui.config.preview

import io.legado.app.core.host.shelfgroup.GroupEvent
import io.legado.app.core.host.shelfgroup.GroupHostState
import io.legado.app.core.host.shelfgroup.GroupKind
import io.legado.app.core.host.shelfgroup.GroupSnapshot
import io.legado.app.core.host.shelfgroup.ShelfBook
import io.legado.app.core.host.shelfgroup.ShelfGroupHost
import io.legado.app.core.host.shelfgroup.ShelfGroupStats
import io.legado.app.core.host.shelfsort.ShelfSortHost
import io.legado.app.core.host.shelfsort.SortEvent
import io.legado.app.core.host.shelfsort.SortHostState
import io.legado.app.core.host.shelfsort.SortKey
import io.legado.app.core.host.shelfsort.SortableBook
import io.legado.app.core.host.shelfsort.ShelfSortStats

/**
 * 书架排序 / 分组规则查看器桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把预览面板的样例书与键位选择翻译成 core `shelfsort` / `shelfgroup` 事件；
 *    排序键位、缺失字段排末尾、分组兜底组等规则全部留在 core Host，本桥不复制第二份。
 *  - [View.sortAppNote] / [View.groupAppNote] 留存 app 既有书架口径说明，并排展示；
 *    本面板只做规则对照，不改既有书架分组 / 排序链路。
 *
 * 持有方式：两个 Host 为桥内部私有字段，构造缝可在测试替换；事件单向流进 [sortHost] /
 * [groupHost]，快照经只读访问器回读，面板不直接改 Host 内部表。
 */
class ShelfArrangePreviewBridge(
    private val sortHost: ShelfSortHost = ShelfSortHost(),
    private val groupHost: ShelfGroupHost = ShelfGroupHost(),
) {

    /** 分组上屏行：组标题 + 组内书名 + 是否显式折叠。 */
    data class GroupRow(
        val title: String,
        val bookNames: List<String>,
        val collapsed: Boolean,
    )

    /**
     * 一帧排序 / 分组对照视图（app 上屏模型，纯数据）。
     *
     * @param sortState core 排序显式四态；null = 尚未投递过数据（面板初始空态）。
     * @param orderedNames core 排序后的书名序列；缺失字段书排在末尾。
     * @param sortMissing 排序键位上字段缺失的书数。
     * @param sortClamped 进度越界被钳制的记录数。
     * @param sortReason 排序 Failed 态人读原因；常规态为 null。
     * @param groupState core 分组显式四态；null = 尚未投递过数据。
     * @param groups 派生分组行（标题 + 组内书名 + 折叠态）。
     * @param fallbackBookIds 字段缺失落入兜底组的书 id。
     * @param groupReason 分组 Failed 态人读原因；常规态为 null。
     * @param sortStats 排序 Host 累计统计只读快照。
     * @param groupStats 分组 Host 累计统计只读快照。
     * @param sortAppNote app 既有排序口径说明（对照侧，不改既有链路）。
     * @param groupAppNote app 既有分组口径说明（对照侧，不改既有链路）。
     */
    data class View(
        val sortState: SortHostState?,
        val orderedNames: List<String>,
        val sortMissing: Int,
        val sortClamped: Int,
        val sortReason: String?,
        val groupState: GroupHostState?,
        val groups: List<GroupRow>,
        val fallbackBookIds: List<String>,
        val groupReason: String?,
        val sortStats: ShelfSortStats,
        val groupStats: ShelfGroupStats,
        val sortAppNote: String,
        val groupAppNote: String,
    )

    private var lastSortState: SortHostState? = null
    private var lastGroupState: GroupHostState? = null
    private var groupBooks: List<ShelfBook> = emptyList()

    /** 载入样例数据：同时喂给排序 Host 与分组 Host；空列表落各自 Empty 态。 */
    fun load(books: List<SortableBook>, groupBooks: List<ShelfBook>): View {
        this.groupBooks = groupBooks
        lastSortState = sortHost.accept(SortEvent.DataReady(books)).state
        lastGroupState = groupHost.accept(GroupEvent.DataReady(groupBooks, emptyList())).state
        return snapshot()
    }

    /** 数据缺失：两个 Host 同落 Failed 终端态；后续非数据事件被 core 驳回不动。 */
    fun dataMissing(reason: String): View {
        lastSortState = sortHost.accept(SortEvent.DataMissing(reason)).state
        lastGroupState = groupHost.accept(GroupEvent.DataMissing(reason)).state
        return snapshot()
    }

    /** 切换排序键位；最近阅读默认降序，其余键位默认升序（core 口径）。 */
    fun setSortKey(key: SortKey): View {
        lastSortState = sortHost.accept(SortEvent.SetKey(key)).state
        return snapshot()
    }

    /** 只翻转排序方向，不改键位。 */
    fun toggleSortOrder(): View {
        lastSortState = sortHost.accept(SortEvent.ToggleOrder).state
        return snapshot()
    }

    /** 切换分组键位：分类 / 作者 / 阅读状态 / 自定义。 */
    fun setGroupKind(kind: GroupKind): View {
        lastGroupState = groupHost.accept(GroupEvent.SwitchKind(kind)).state
        return snapshot()
    }

    /** 复位：排序回 NAME+ASC，分组回分类分组、无折叠；已加载书籍保留（core 口径）。 */
    fun reset(): View {
        lastSortState = sortHost.accept(SortEvent.Reset).state
        lastGroupState = groupHost.accept(GroupEvent.Reset).state
        return snapshot()
    }

    /** 当前对照视图只读快照。 */
    fun snapshot(): View {
        val nameById = groupBooks.associate { it.id to it.name }
        val snapshot: GroupSnapshot? = when (val s = lastGroupState) {
            is GroupHostState.Ready -> s.snapshot
            is GroupHostState.Degraded -> s.snapshot
            is GroupHostState.Empty -> s.snapshot
            is GroupHostState.Failed, null -> null
        }
        val rows = snapshot?.let { snap ->
            snap.groups.map { group ->
                val ids = snap.booksByGroup[group.id].orEmpty()
                GroupRow(
                    title = group.title,
                    bookNames = ids.mapNotNull { nameById[it] },
                    collapsed = group.id in snap.collapsed,
                )
            }
        }.orEmpty()
        val fallbackIds = when (val s = lastGroupState) {
            is GroupHostState.Degraded -> s.fallbackBookIds
            else -> emptyList()
        }
        return View(
            sortState = lastSortState,
            orderedNames = orderedNames(lastSortState),
            sortMissing = missingOf(lastSortState),
            sortClamped = clampedOf(lastSortState),
            sortReason = failedReason(lastSortState),
            groupState = lastGroupState,
            groups = rows,
            fallbackBookIds = fallbackIds,
            groupReason = when (val s = lastGroupState) {
                is GroupHostState.Failed -> s.reason
                else -> null
            },
            sortStats = sortHost.stats(),
            groupStats = groupHost.stats(),
            sortAppNote = SORT_APP_NOTE,
            groupAppNote = GROUP_APP_NOTE,
        )
    }

    private fun orderedNames(state: SortHostState?): List<String> = when (state) {
        is SortHostState.Ready -> state.sorted.map { it.name }
        is SortHostState.Degraded -> state.sorted.map { it.name }
        is SortHostState.Empty -> state.sorted.map { it.name }
        is SortHostState.Failed, null -> emptyList()
    }

    private fun missingOf(state: SortHostState?): Int = when (state) {
        is SortHostState.Ready -> state.missing
        is SortHostState.Degraded -> state.missing
        is SortHostState.Empty -> state.missing
        is SortHostState.Failed, null -> 0
    }

    private fun clampedOf(state: SortHostState?): Int = when (state) {
        is SortHostState.Ready -> state.clamped
        is SortHostState.Degraded -> state.clamped
        is SortHostState.Empty -> state.clamped
        is SortHostState.Failed, null -> 0
    }

    private fun failedReason(state: SortHostState?): String? = when (state) {
        is SortHostState.Failed -> state.reason
        else -> null
    }

    private companion object {
        const val SORT_APP_NOTE = "app 既有口径：Recent 保序、Title 忽略大小写、Progress 降序且同进度按 id；" +
            "core 口径：NAME / RECENT_READ / PROGRESS / SIZE 四键位，缺失字段排末尾且不参与比较，" +
            "progress 越界钳到 0..1。"
        const val GROUP_APP_NOTE = "app 既有口径：按在读 / 未读 / 读完 / 断更四组，空组不输出；" +
            "core 口径：分类 / 作者 / 阅读状态 / 自定义四键，字段缺失落兜底组，空组默认隐藏。"
    }
}

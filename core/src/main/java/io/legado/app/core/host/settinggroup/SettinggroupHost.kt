package io.legado.app.core.host.settinggroup

import io.legado.app.core.host.settinggroup.GroupEntry
import io.legado.app.core.host.settinggroup.GroupEvent
import io.legado.app.core.host.settinggroup.GroupHit
import io.legado.app.core.host.settinggroup.GroupMark
import io.legado.app.core.host.settinggroup.GroupStage
import io.legado.app.core.host.settinggroup.GroupState
import io.legado.app.core.host.settinggroup.SettinggroupStats
import io.legado.app.core.host.settinggroup.SettinggroupStatsRecorder

/**
 * 分组态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：无分组、有分组但命中存在无归属孤儿、数据缺失
 * 是三种交互分流（空架位 vs 正常上屏 + 弱兜底 vs 错误回填），视觉层必须按态区分。
 */
sealed interface GroupHostState {

    /** 分组齐备，命中全部归属到已载入分组。 */
    data class Ready(
        val snapshot: GroupState,
    ) : GroupHostState

    /** 存在无分组归属的孤儿命中；[orphanIds] 给出这些命中标识序列。 */
    data class Degraded(
        val snapshot: GroupState,
        val orphanIds: List<String>,
    ) : GroupHostState

    /** 尚未载入分组；清单为空，链路正常。 */
    data class Empty(
        val snapshot: GroupState,
    ) : GroupHostState

    /** 数据缺失：携带可读原因码，等待下一次载入恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: GroupState,
    ) : GroupHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class GroupMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的分组态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class GroupResult(
    val state: GroupHostState,
    val mark: GroupMark,
    val reasonCode: String,
)

/**
 * 分组折叠状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [GroupEvent.Load] 替换分组清单并清空手动覆盖；[GroupEvent.Filter] 按组内标识交集统计命中。
 * - 命中分组自动展开；无命中分组默认折叠，手动翻转可覆盖自动态。
 * - 命中标识不属于任何已载入分组时记为孤儿命中，落 Degraded 并保留标识序列。
 * - [GroupEvent.Failure] 进入 Failed，携带原因码，后续正常载入可恢复。
 */
class SettinggroupHost {

    private var groups: List<GroupEntry> = emptyList()
    private var hitIds: Set<String> = emptySet()
    private val expandedManual = mutableSetOf<String>()
    private val collapsedManual = mutableSetOf<String>()
    private var orphanIds: List<String> = emptyList()
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: GroupHostState = GroupHostState.Empty(
        GroupState(emptyList(), emptyList(), 0, 0),
    )
    private val recorder = SettinggroupStatsRecorder()

    /** 投递一个分组事件，返回迁移回执。 */
    fun accept(event: GroupEvent): GroupResult {
        recorder.recordEvent()
        return when (event) {
            is GroupEvent.Load -> onLoad(event.groups)
            is GroupEvent.Filter -> onFilter(event.hitEntryIds)
            is GroupEvent.Toggle -> onToggle(event.groupId)
            is GroupEvent.Failure -> onFailure(event.reasonCode)
            is GroupEvent.Clear -> onClear()
            is GroupEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): GroupHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): GroupStage = when (state) {
        is GroupHostState.Ready -> GroupStage.Ready
        is GroupHostState.Degraded -> GroupStage.Degraded
        is GroupHostState.Empty -> GroupStage.Empty
        is GroupHostState.Failed -> GroupStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SettinggroupStats = recorder.snapshot()

    private fun onLoad(loaded: List<GroupEntry>): GroupResult {
        groups = loaded.toList()
        hitIds = emptySet()
        expandedManual.clear()
        collapsedManual.clear()
        orphanIds = emptyList()
        failed = false
        failureCode = ""
        recorder.recordGroupsLoaded(groups.size)
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun onFilter(hitEntryIds: List<String>): GroupResult {
        hitIds = hitEntryIds.toSet()
        val orphans = mutableListOf<String>()
        for (id in hitIds) {
            val belongs = groups.any { it.entryIds.contains(id) }
            if (belongs) {
                recorder.recordHitAssigned()
            } else {
                orphans.add(id)
                recorder.recordOrphan()
            }
        }
        orphanIds = orphans.toList()
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun onToggle(groupId: String): GroupResult {
        val target = groups.firstOrNull { it.groupId == groupId }
        if (target == null) {
            recorder.recordRejected()
            return GroupResult(state, GroupMark.INVALID, "unknownGroup")
        }
        recorder.recordToggle()
        if (effectiveExpanded(target)) {
            collapsedManual.add(groupId)
            expandedManual.remove(groupId)
        } else {
            expandedManual.add(groupId)
            collapsedManual.remove(groupId)
        }
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun onFailure(reasonCode: String): GroupResult {
        failed = true
        failureCode = reasonCode.trim()
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun onClear(): GroupResult {
        groups = emptyList()
        hitIds = emptySet()
        expandedManual.clear()
        collapsedManual.clear()
        orphanIds = emptyList()
        failed = false
        failureCode = ""
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun onReset(): GroupResult {
        groups = emptyList()
        hitIds = emptySet()
        expandedManual.clear()
        collapsedManual.clear()
        orphanIds = emptyList()
        failed = false
        failureCode = ""
        rebuild()
        return GroupResult(state, GroupMark.OK, "")
    }

    private fun effectiveExpanded(g: GroupEntry): Boolean {
        if (collapsedManual.contains(g.groupId)) {
            return false
        }
        if (expandedManual.contains(g.groupId)) {
            return true
        }
        return g.entryIds.any { hitIds.contains(it) }
    }

    private fun rebuild() {
        val hits = groups.map { g ->
            val count = g.entryIds.count { hitIds.contains(it) }
            val expanded = effectiveExpanded(g)
            GroupHit(
                groupId = g.groupId,
                groupTitle = g.groupTitle,
                hitCount = count,
                expanded = expanded,
                visible = expanded,
            )
        }
        val expandedIds = hits.filter { it.expanded }.map { it.groupId }
        val totalHits = hits.sumOf { it.hitCount }
        val collapsedCount = hits.size - expandedIds.size
        recorder.recordExpanded(expandedIds.size)
        recorder.recordCollapsed(collapsedCount)
        val snapshot = GroupState(hits, expandedIds, totalHits, collapsedCount)
        val next = when {
            failed -> GroupHostState.Failed(failureCode, snapshot)
            groups.isEmpty() -> GroupHostState.Empty(snapshot)
            orphanIds.isNotEmpty() -> GroupHostState.Degraded(snapshot, orphanIds)
            else -> GroupHostState.Ready(snapshot)
        }
        state = next
    }
}

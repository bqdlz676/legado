package io.legado.app.core.host.shelfgroup

import io.legado.app.core.host.shelfgroup.GroupEvent
import io.legado.app.core.host.shelfgroup.GroupKind
import io.legado.app.core.host.shelfgroup.GroupSnapshot
import io.legado.app.core.host.shelfgroup.ShelfBook
import io.legado.app.core.host.shelfgroup.ShelfGroup
import io.legado.app.core.host.shelfgroup.ShelfGroupStatsRecorder

/**
 * 分组态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空 map 代替状态：空书籍列表与「数据没回来」是两种
 * 交互兜底（空态插画 vs 失败重试），视觉层必须按态分流，不能靠集合为空猜。
 */
sealed interface GroupHostState {

    /** 数据齐备，无书落入兜底组。 */
    data class Ready(
        val snapshot: GroupSnapshot,
    ) : GroupHostState

    /** 有书因字段缺失落入兜底组；[fallbackBookIds] 给出落兜底的书 id。 */
    data class Degraded(
        val snapshot: GroupSnapshot,
        val fallbackBookIds: List<String>,
    ) : GroupHostState

    /** 零书：列表为空，但数据链路正常。 */
    data class Empty(
        val snapshot: GroupSnapshot,
    ) : GroupHostState

    /** 数据缺失：携带可读原因，等待下一次 DataReady 恢复。 */
    data class Failed(
        val reason: String,
    ) : GroupHostState
}

/** 事件回执标记：OK 正常通过；INVALID 引用了不存在的组 / 书，状态不动。 */
enum class GroupMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的分组态
 * @param mark 判定标记；INVALID 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class GroupResult(
    val state: GroupHostState,
    val mark: GroupMark,
    val reason: String?,
)

/** 兜底组描述：内置常量 id + 展示标题，避免与真实分组键撞名。 */
private data class Fallback(
    val id: String,
    val title: String,
)

/**
 * 书架分组状态机（纯 JVM，无渲染；为什么这样做：分组键位、兜底归桶与折叠集合收口在本类，
 * 视觉层只发事件不就地拼分组规则，避免同一套书在壳层各分一套；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移口径：
 * - 派生组（分类 / 作者）组序按标题字典序；自定义组按输入序，兜底组附末尾。
 * - 字段缺失落兜底组：不丢书、不抛异常；缺失字段不参与分组键比较。
 * - 空组默认隐藏；[GroupSnapshot.collapsed] 只存显式折叠的 id。
 * - Failed 态为终端语义：除 DataReady / DataMissing 外的事件一律驳回不动。
 */
class ShelfGroupHost {

    private var books: List<ShelfBook> = emptyList()
    private var customGroups: List<ShelfGroup> = emptyList()
    private var kind: GroupKind = GroupKind.CATEGORY
    private var collapsed: Set<String> = emptySet()
    private var overrides: Map<String, String> = emptyMap()
    private var state: GroupHostState = GroupHostState.Empty(
        GroupSnapshot(emptyList(), emptyMap(), emptySet()),
    )
    private val recorder = ShelfGroupStatsRecorder()

    /** 投递一个分组事件，返回迁移回执。 */
    fun accept(event: GroupEvent): GroupResult {
        recorder.recordEvent()
        return when (event) {
            is GroupEvent.DataReady -> onDataReady(event)
            is GroupEvent.DataMissing -> onDataMissing(event.reason)
            is GroupEvent.SwitchKind -> onSwitchKind(event.kind)
            is GroupEvent.Collapse -> onCollapse(event.id)
            is GroupEvent.Expand -> onExpand(event.id)
            is GroupEvent.MoveBook -> onMoveBook(event.bookId, event.targetGroupId)
            is GroupEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): ShelfGroupStats = recorder.snapshot()

    private fun onDataReady(event: GroupEvent.DataReady): GroupResult {
        books = event.books
        customGroups = event.groups
        overrides = emptyMap()
        collapsed = emptySet()
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    private fun onDataMissing(reason: String): GroupResult {
        state = GroupHostState.Failed(reason)
        return GroupResult(state, GroupMark.OK, reason)
    }

    private fun onSwitchKind(kind: GroupKind): GroupResult {
        failedGuard()?.let { return it }
        this.kind = kind
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    private fun onCollapse(id: String): GroupResult {
        failedGuard()?.let { return it }
        if (id !in currentGroupIds()) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return GroupResult(state, GroupMark.INVALID, "组 $id 不存在，无法折叠")
        }
        collapsed = collapsed + id
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    private fun onExpand(id: String): GroupResult {
        failedGuard()?.let { return it }
        collapsed = collapsed - id
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    private fun onMoveBook(bookId: String, targetGroupId: String): GroupResult {
        failedGuard()?.let { return it }
        if (books.none { it.id == bookId }) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return GroupResult(state, GroupMark.INVALID, "书 $bookId 不存在")
        }
        if (targetGroupId !in currentGroupIds()) {
            recorder.recordInvalid()
            recorder.recordRejected()
            return GroupResult(state, GroupMark.INVALID, "目标组 $targetGroupId 不存在")
        }
        overrides = overrides + (bookId to targetGroupId)
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    private fun onReset(): GroupResult {
        kind = GroupKind.CATEGORY
        collapsed = emptySet()
        overrides = emptyMap()
        rebuild()
        return GroupResult(state, GroupMark.OK, null)
    }

    /** Failed 态拦截：除数据事件外一律驳回；返回 null 表示不在 Failed 态。 */
    private fun failedGuard(): GroupResult? {
        if (state !is GroupHostState.Failed) return null
        recorder.recordInvalid()
        recorder.recordRejected()
        return GroupResult(state, GroupMark.INVALID, "数据缺失态，事件被驳回")
    }

    private fun rebuild() {
        val snapshot = buildSnapshot()
        val fallbackIds = fallbackBookIds()
        val next = when {
            books.isEmpty() -> GroupHostState.Empty(snapshot)
            fallbackIds.isNotEmpty() -> GroupHostState.Degraded(snapshot, fallbackIds)
            else -> GroupHostState.Ready(snapshot)
        }
        if (next is GroupHostState.Degraded && state !is GroupHostState.Degraded) {
            recorder.recordDegraded()
        }
        state = next
    }

    private fun fallback(): Fallback = when (kind) {
        GroupKind.CATEGORY -> Fallback("__group__uncategorized", "未分类")
        GroupKind.AUTHOR -> Fallback("__group__unknown_author", "佚名")
        GroupKind.READ_STATE -> Fallback("__group__unlabeled_state", "未标注")
        GroupKind.CUSTOM -> Fallback("__group__custom_fallback", "未分组")
    }

    private fun keyOf(book: ShelfBook): String = when (kind) {
        GroupKind.CATEGORY -> book.category ?: fallback().id
        GroupKind.AUTHOR -> book.author ?: fallback().id
        // 当前书记录未携带阅读进度字段，阅读状态键位暂并入「未标注」兜底桶；
        // 待进度字段接入后在此拆分在读 / 未读 / 读完，本状态机迁移口径不变。
        GroupKind.READ_STATE -> fallback().id
        GroupKind.CUSTOM -> book.groupId ?: fallback().id
    }

    private fun isMissing(book: ShelfBook): Boolean = when (kind) {
        GroupKind.CATEGORY -> book.category == null
        GroupKind.AUTHOR -> book.author == null
        GroupKind.READ_STATE -> false
        GroupKind.CUSTOM -> false
    }

    private fun fallbackBookIds(): List<String> =
        books.filter { isMissing(it) }.map { it.id }

    private fun currentGroupIds(): Set<String> = currentSnapshot()
        ?.groups.orEmpty().map { it.id }.toSet()

    private fun currentSnapshot(): GroupSnapshot? = when (state) {
        is GroupHostState.Ready -> (state as GroupHostState.Ready).snapshot
        is GroupHostState.Degraded -> (state as GroupHostState.Degraded).snapshot
        is GroupHostState.Empty -> (state as GroupHostState.Empty).snapshot
        is GroupHostState.Failed -> null
    }

    private fun titleOf(id: String, groupsById: Map<String, ShelfGroup>): String {
        if (id == fallback().id) return fallback().title
        groupsById[id]?.let { return it.title }
        return id
    }

    private fun buildSnapshot(): GroupSnapshot {
        val groupsById: Map<String, ShelfGroup> = if (kind == GroupKind.CUSTOM) {
            customGroups.associateBy { it.id }
        } else {
            emptyMap()
        }
        val buckets = LinkedHashMap<String, MutableList<String>>()
        // 先按原序落未被移动的书，再把移动覆盖的书追加到目标组末尾，保留原组内顺序。
        for (book in books) {
            if (book.id in overrides) continue
            buckets.getOrPut(keyOf(book)) { mutableListOf() }.add(book.id)
        }
        for (book in books) {
            val target = overrides[book.id] ?: continue
            buckets.getOrPut(target) { mutableListOf() }.add(book.id)
        }
        val orderedIds: List<String> = when (kind) {
            GroupKind.CUSTOM -> customGroups.map { it.id }
                .filter { buckets.containsKey(it) }
                .let { order ->
                    val fb = fallback().id
                    if (buckets.containsKey(fb)) order + fb else order
                }
            else -> buckets.keys.sortedBy { titleOf(it, groupsById) }
        }
        val groupList = orderedIds.map { id -> ShelfGroup(id, titleOf(id, groupsById), kind) }
        val byGroup = orderedIds.associateWith { buckets[it].orEmpty().toList() }
        val collapsedNow = collapsed.intersect(orderedIds)
        return GroupSnapshot(groupList, byGroup, collapsedNow)
    }
}

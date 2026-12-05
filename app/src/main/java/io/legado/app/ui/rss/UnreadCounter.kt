package io.legado.app.ui.rss

/**
 * 订阅未读计数与分组链路台账迁移纯函数（[UnreadLedger] 台账 × [UnreadGroupEvent] 七类事件）。
 *
 * 为什么存在：把「新条到达 / 标记已读 / 全部已读 / 重命名 / 删组 / 跨组移动 / 复位」的迁移规则
 * 从 ViewModel 抽成无状态纯函数：同一 `(ledger, event)` 两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态，可在单测里逐分支推演。台账不可变，每次迁移产出新台账，不改入参。
 *
 * 〔迁移口径〕
 * - 递增：`ArticleArrived` 源未读 +1，源未登记则登记归属；
 * - 递减：`ArticleRead` 源未读 -1，已为 0 幂等保留，负数守卫不写回；
 * - 清零：`MarkAllRead` 全部未读置 0，归属表保留；
 * - 重命名：`RenameGroup` 旧组计数与归属整体搬到新组，计数保留；目标冲突落失败态；
 * - 删组：`RemoveGroup` 连同组内计数与归属移除，他组归属保留；
 * - 跨组移动：`MoveSource` 原子转移，计数随源走，旧组不留副本；
 * - 截断：超 [UnreadLimits.MAX_UNREAD_DISPLAY] 封顶展示并标截断，台账保留完整值；
 * - 重复已读幂等：已读事件对 0 计数源重复触发，台账不变。
 */
object UnreadCounter {

    /**
     * 迁移入口：纯函数，返回迁移后的台账与对应状态；不修改入参台账。
     *
     * @param ledger 迁移前台账
     * @param event 待处理事件
     * @return 迁移结果（新台账 + 状态）；非法 / 失败分支保留迁移前台账与分组快照
     */
    fun apply(ledger: UnreadLedger, event: UnreadGroupEvent): UnreadCounterResult = when (event) {
        is UnreadGroupEvent.ArticleArrived -> onArrived(ledger, event)
        is UnreadGroupEvent.ArticleRead -> onRead(ledger, event)
        is UnreadGroupEvent.MarkAllRead -> onMarkAllRead(ledger)
        is UnreadGroupEvent.RenameGroup -> onRename(ledger, event)
        is UnreadGroupEvent.RemoveGroup -> onRemoveGroup(ledger, event)
        is UnreadGroupEvent.MoveSource -> onMove(ledger, event)
        is UnreadGroupEvent.Reset -> UnreadCounterResult(UnreadLedger(), UnreadGroupState.NoUnread)
    }

    /**
     * 展示口径封顶：未读数超 [UnreadLimits.MAX_UNREAD_DISPLAY] 返回「上限+」文案（如 99+），
     * 否则返回原值文案；纯函数，不改变台账完整计数。
     *
     * @param count 台账完整未读数（未封顶口径）
     * @return 角标展示文案；超限为 `上限+`，否则为原值数字串
     */
    fun displayLabel(count: Int): String =
        if (count > UnreadLimits.MAX_UNREAD_DISPLAY) {
            "${UnreadLimits.MAX_UNREAD_DISPLAY}+"
        } else {
            count.toString()
        }

    /** 新条到达：源未读 +1；源未登记则登记归属，重复到达幂等累加。 */
    private fun onArrived(ledger: UnreadLedger, event: UnreadGroupEvent.ArticleArrived): UnreadCounterResult {
        if (event.sourceId.isBlank()) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_SOURCE, "源标识为空，未登记未读计数")
        }
        val group = normalizeGroup(event.groupKey)
        val current = ledger.sourceUnread[event.sourceId] ?: 0
        val groups = ledger.sourceGroups[event.sourceId]?.let { it + group } ?: setOf(group)
        val groupUnread = ledger.sourceGroupUnread[event.sourceId] ?: emptyMap()
        val nextGroupUnread = groupUnread + (group to (groupUnread[group] ?: 0) + 1)
        val next = ledger.copy(
            sourceUnread = ledger.sourceUnread + (event.sourceId to current + 1),
            sourceGroups = ledger.sourceGroups + (event.sourceId to groups),
            sourceGroupUnread = ledger.sourceGroupUnread + (event.sourceId to nextGroupUnread),
        )
        return succeed(next)
    }

    /** 标记已读：源未读 -1；已为 0 幂等保留；未登记源落非法态，不写回负数。 */
    private fun onRead(ledger: UnreadLedger, event: UnreadGroupEvent.ArticleRead): UnreadCounterResult {
        if (event.sourceId.isBlank()) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_SOURCE, "源标识为空，无可标记已读的源")
        }
        if (!ledger.sourceUnread.containsKey(event.sourceId) && !ledger.sourceGroups.containsKey(event.sourceId)) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_SOURCE, "源 ${event.sourceId} 未登记，标记已读被拒绝")
        }
        val group = normalizeGroup(event.groupKey)
        val current = ledger.sourceUnread[event.sourceId] ?: 0
        if (current <= 0) {
            // 幂等重复已读：台账原样保留，不下扣到负数。
            return succeed(ledger)
        }
        val nextCount = current - 1
        val groupUnread = ledger.sourceGroupUnread[event.sourceId] ?: emptyMap()
        val nextGroupUnread = groupUnread +
            (group to maxOf(0, (groupUnread[group] ?: 0) - 1))
        val nextUnread = if (nextCount == 0) {
            ledger.sourceUnread - event.sourceId
        } else {
            ledger.sourceUnread + (event.sourceId to nextCount)
        }
        val nextGroupUnreadMap = if (nextCount == 0) {
            ledger.sourceGroupUnread - event.sourceId
        } else {
            ledger.sourceGroupUnread + (event.sourceId to nextGroupUnread)
        }
        return succeed(ledger.copy(sourceUnread = nextUnread, sourceGroupUnread = nextGroupUnreadMap))
    }

    /** 全部已读：未读计数清零，源归属表保留；空台账直接落无未读态。 */
    private fun onMarkAllRead(ledger: UnreadLedger): UnreadCounterResult {
        val next = ledger.copy(sourceUnread = emptyMap(), sourceGroupUnread = emptyMap())
        return succeed(next)
    }

    /** 分组重命名：旧组计数与归属整体搬到新组，计数保留；目标键冲突落失败态不覆盖。 */
    private fun onRename(ledger: UnreadLedger, event: UnreadGroupEvent.RenameGroup): UnreadCounterResult {
        if (event.oldKey.isBlank() || event.newKey.isBlank()) {
            return reject(ledger, UnreadInvalidCode.BLANK_GROUP_KEY, "重命名字段含空白分组键")
        }
        val oldGroup = normalizeGroup(event.oldKey)
        val newGroup = normalizeGroup(event.newKey)
        if (!groupExists(ledger, oldGroup)) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_GROUP, "旧分组 $oldGroup 不存在，无法重命名")
        }
        if (oldGroup == newGroup) {
            return reject(ledger, UnreadInvalidCode.SAME_GROUP_MOVE, "重命名起止组相同，无需迁移")
        }
        if (groupExists(ledger, newGroup)) {
            return fail(ledger, UnreadFailureCode.GROUP_CONFLICT, "目标分组 $newGroup 已存在，未覆盖既有计数")
        }
        val nextGroups = ledger.sourceGroups.mapValues { (_, groups) ->
            if (oldGroup in groups) (groups - oldGroup) + newGroup else groups
        }
        val nextGroupUnread = ledger.sourceGroupUnread.mapValues { (_, groupMap) ->
            val count = groupMap[oldGroup] ?: 0
            if (count == 0) groupMap else {
                (groupMap - oldGroup) + (newGroup to count)
            }
        }
        return succeed(ledger.copy(sourceGroups = nextGroups, sourceGroupUnread = nextGroupUnread))
    }

    /** 分组删除：连同该组计数与归属移除；源在其他组的归属与计数保留。 */
    private fun onRemoveGroup(ledger: UnreadLedger, event: UnreadGroupEvent.RemoveGroup): UnreadCounterResult {
        if (event.groupKey.isBlank()) {
            return reject(ledger, UnreadInvalidCode.BLANK_GROUP_KEY, "待删除分组键为空白")
        }
        val group = normalizeGroup(event.groupKey)
        if (!groupExists(ledger, group)) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_GROUP, "分组 $group 不存在，无计数可移除")
        }
        val nextUnread = mutableMapOf<String, Int>()
        val nextGroups = mutableMapOf<String, Set<String>>()
        val nextGroupUnread = mutableMapOf<String, Map<String, Int>>()
        ledger.sourceGroups.forEach { (sourceId, groups) ->
            if (group !in groups) {
                nextGroups[sourceId] = groups
                ledger.sourceUnread[sourceId]?.let { nextUnread[sourceId] = it }
                ledger.sourceGroupUnread[sourceId]?.let { nextGroupUnread[sourceId] = it }
            } else {
                val kept = groups - group
                val groupMap = ledger.sourceGroupUnread[sourceId] ?: emptyMap()
                val removedInGroup = groupMap[group] ?: 0
                val current = ledger.sourceUnread[sourceId] ?: 0
                val nextSourceCount = current - removedInGroup
                val nextGroupMap = groupMap - group
                if (kept.isNotEmpty() && nextSourceCount > 0) {
                    nextGroups[sourceId] = kept
                    nextUnread[sourceId] = nextSourceCount
                    if (nextGroupMap.isNotEmpty()) nextGroupUnread[sourceId] = nextGroupMap
                }
                // 仅挂该组的源：归属与计数随组一并移除，不留空壳条目。
            }
        }
        return succeed(ledger.copy(
            sourceUnread = nextUnread,
            sourceGroups = nextGroups,
            sourceGroupUnread = nextGroupUnread,
        ))
    }

    /** 跨组移动：源从旧组原子转移到新组，未读计数随源走；旧组不留副本。 */
    private fun onMove(ledger: UnreadLedger, event: UnreadGroupEvent.MoveSource): UnreadCounterResult {
        if (event.sourceId.isBlank()) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_SOURCE, "移动源标识为空")
        }
        if (event.fromGroup.isBlank() || event.toGroup.isBlank()) {
            return reject(ledger, UnreadInvalidCode.BLANK_GROUP_KEY, "移动起止分组键含空白")
        }
        if (!ledger.sourceGroups.containsKey(event.sourceId)) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_SOURCE, "源 ${event.sourceId} 未登记，无法跨组移动")
        }
        val from = normalizeGroup(event.fromGroup)
        val to = normalizeGroup(event.toGroup)
        if (from == to) {
            return reject(ledger, UnreadInvalidCode.SAME_GROUP_MOVE, "移动起止组相同，属非法自转移")
        }
        val currentGroups = ledger.sourceGroups.getValue(event.sourceId)
        if (from !in currentGroups) {
            return reject(ledger, UnreadInvalidCode.UNKNOWN_GROUP, "源 ${event.sourceId} 不在分组 $from 中")
        }
        val nextGroups = ledger.sourceGroups +
            (event.sourceId to (currentGroups - from) + to)
        val groupMap = ledger.sourceGroupUnread[event.sourceId] ?: emptyMap()
        val movedCount = groupMap[from] ?: 0
        val nextGroupMap = (groupMap - from) + (to to movedCount)
        val nextGroupUnread = ledger.sourceGroupUnread + (event.sourceId to nextGroupMap)
        return succeed(ledger.copy(sourceGroups = nextGroups, sourceGroupUnread = nextGroupUnread))
    }

    /** 归一分组键：空白标签归入默认桶；首尾空白裁掉，避免同组两名。 */
    private fun normalizeGroup(key: String): String {
        val trimmed = key.trim()
        return trimmed.ifBlank { UnreadLimits.DEFAULT_GROUP_KEY }
    }

    /** 台账中是否存在该分组键（任一股归属集合包含即存在）。 */
    private fun groupExists(ledger: UnreadLedger, group: String): Boolean =
        ledger.sourceGroups.values.any { group in it }

    /** 迁移成功：由台账推导对应状态（无未读 / 有未读 / 超上限截断）。 */
    private fun succeed(ledger: UnreadLedger): UnreadCounterResult =
        UnreadCounterResult(ledger, deriveState(ledger))

    /** 计数非法：保留迁移前台账，状态携带非法码、说明与迁移前分组快照。 */
    private fun reject(
        ledger: UnreadLedger,
        code: UnreadInvalidCode,
        reason: String,
    ): UnreadCounterResult {
        val state = UnreadGroupState.Invalid(
            invalidCode = code,
            reason = reason,
            retainedBuckets = deriveBuckets(ledger),
        )
        return UnreadCounterResult(ledger, state)
    }

    /** 失败：保留迁移前台账，状态携带失败码、说明与失败前分组快照。 */
    private fun fail(
        ledger: UnreadLedger,
        code: UnreadFailureCode,
        reason: String,
    ): UnreadCounterResult {
        val state = UnreadGroupState.Failed(
            failureCode = code,
            reason = reason,
            retainedBuckets = deriveBuckets(ledger),
        )
        return UnreadCounterResult(ledger, state)
    }

    /**
     * 由台账穷尽推导五态中的正常三态（无未读 / 有未读 / 超上限截断）；非法 / 失败态由
     * [reject] / [fail] 直接构造。纯函数，不修改台账。
     *
     * @param ledger 待推导台账
     * @return 台账分类后的状态（正常三态之一）
     */
    fun deriveState(ledger: UnreadLedger): UnreadGroupState {
        val buckets = deriveBuckets(ledger)
        val totalUnread = buckets.values.sumOf { it.unreadCount }
        val distinctUnreadSources = ledger.sourceUnread.values.count { it > 0 }
        val totalSources = ledger.sourceGroups.size
        if (totalUnread == 0) {
            return UnreadGroupState.NoUnread
        }
        val cappedGroups = buckets.values.filter { it.capped }.map { it.key }.toSet()
        return if (totalUnread > UnreadLimits.MAX_UNREAD_DISPLAY || cappedGroups.isNotEmpty()) {
            UnreadGroupState.Capped(
                buckets = buckets,
                totalUnread = totalUnread,
                distinctUnreadSources = distinctUnreadSources,
                totalSources = totalSources,
                cappedGroups = cappedGroups,
            )
        } else {
            UnreadGroupState.HasUnread(
                buckets = buckets,
                totalUnread = totalUnread,
                distinctUnreadSources = distinctUnreadSources,
                totalSources = totalSources,
            )
        }
    }

    /** 推导分组计数表：按归属集合聚合源数与未读数；空归属组不落表。 */
    private fun deriveBuckets(ledger: UnreadLedger): Map<String, UnreadGroupBucket> {
        val groupToSources = mutableMapOf<String, MutableSet<String>>()
        ledger.sourceGroups.forEach { (sourceId, groups) ->
            groups.forEach { group ->
                groupToSources.getOrPut(group) { mutableSetOf() } += sourceId
            }
        }
        return groupToSources.mapValues { (group, sources) ->
            val unread = sources.sumOf {
                ledger.sourceGroupUnread[it]?.get(group) ?: 0
            }
            UnreadGroupBucket(
                key = group,
                sourceCount = sources.size,
                unreadCount = unread,
                capped = unread > UnreadLimits.MAX_UNREAD_DISPLAY,
            )
        }
    }
}

/**
 * 迁移结果：新台账 + 对应状态；非法 / 失败分支台账为迁移前台账，状态携带保留快照。
 *
 * @property ledger 迁移后台账；非法 / 失败分支原样保留迁移前台账
 * @property state 台账推导后的状态（五态之一）
 */
data class UnreadCounterResult(
    val ledger: UnreadLedger,
    val state: UnreadGroupState,
)

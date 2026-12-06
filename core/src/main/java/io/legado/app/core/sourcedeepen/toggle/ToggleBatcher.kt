package io.legado.app.core.sourcedeepen.toggle

/**
 * 规则批量启停器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：按来源 / 分组 / 显式 id 归集哪些规则、去重与越界剔除、计数回报，
 * 是给定库存表与选择条件后的纯规则归集；不接视图、不持久化、不读时钟、不打日志。
 *
 * 〔确定性口径〕
 * - 混选并集：显式 id ∪ 来源命中 ∪ 分组命中；归集顺序为显式 id → 来源命中（库存序）
 *   → 分组命中（库存序），同 id 首次出现位置保留，重复条目压掉并留痕。
 * - 越界剔除：显式 id 在库存中不存在，不报错、不捏造，剔除进 missingIds 留痕。
 * - 目标态：ENABLE 目标启用，DISABLE 目标停用；已处于目标态的记 noop，不改写。
 * - 快照隔离：回执只给应用目标态后的副本，入参库存对象不被修改。
 */
object ToggleBatcher {

    /**
     * 主入口：库存表 + 选择条件 → 封闭批量启停结果。
     *
     * 校验顺序（先库存后选择，命中即返回互斥态）：
     * 1. 库存空表 → [TogglePlan.Empty]；
     * 2. 库存空白 / 重复 id → [TogglePlan.InvalidParameter]；
     * 3. 选择条件含空白显式 id → [TogglePlan.InvalidParameter]；
     * 4. 通过校验 → 归集、去重、越界剔除、出计数回报。
     */
    fun apply(inventory: List<ToggleRule>, selection: ToggleSelection): TogglePlan {
        if (inventory.isEmpty()) {
            return TogglePlan.Empty("入参库存为空，出空回执而非崩溃")
        }

        val badInventoryIds = collectBadInventoryIds(inventory)
        if (badInventoryIds.isNotEmpty()) {
            return TogglePlan.InvalidParameter(
                reason = "库存存在空白 id 或重复 id，无法确定性回查，未进入归集",
                badIds = badInventoryIds,
            )
        }

        val badSelectionIds = selection.ids.filter { it.isBlank() }
        if (badSelectionIds.isNotEmpty()) {
            return TogglePlan.InvalidParameter(
                reason = "选择条件含空白显式 id，无法确定性回查",
                badIds = badSelectionIds.map { "<空id>" }.distinct().sorted(),
            )
        }

        val byId = inventory.associateBy { it.id }
        val explicitIds = selection.ids.map { it.trim() }
        val explicitSet = explicitIds.toSet()
        val sourceTokens = selection.sources.map { it.trim() }.filter { it.isNotEmpty() }
        val groupTokens = selection.groups.map { it.trim() }.filter { it.isNotEmpty() }

        // 归集序列：显式 id 优先，再按库存序补来源命中、分组命中。
        val sequence = ArrayList<String>()
        sequence.addAll(explicitIds)
        inventory.filter { it.source in sourceTokens }.forEach { sequence.add(it.id) }
        inventory.filter { it.group in groupTokens }.forEach { sequence.add(it.id) }

        val matchedIds = ArrayList<String>()
        val missingIds = ArrayList<String>()
        val duplicateIds = ArrayList<String>()
        val seen = LinkedHashSet<String>()
        val missingSeen = LinkedHashSet<String>()

        for (id in sequence) {
            if (!byId.containsKey(id)) {
                // 越界 id：只对显式请求口径留痕；来源 / 分组命中天然在库存内，不会到此。
                if (id in explicitSet && missingSeen.add(id)) {
                    missingIds.add(id)
                }
                continue
            }
            if (!seen.add(id)) {
                if (!duplicateIds.contains(id)) duplicateIds.add(id)
                continue
            }
            matchedIds.add(id)
        }

        val targetEnabled = selection.action == ToggleAction.ENABLE
        val snapshot = matchedIds.map { id ->
            byId.getValue(id).copy(enabled = targetEnabled)
        }
        val changedIds = matchedIds.filter { byId.getValue(it).enabled != targetEnabled }
        val noopIds = matchedIds.filter { byId.getValue(it).enabled == targetEnabled }

        val counts = ToggleCounts(
            requestedExplicit = selection.ids.size,
            matched = matchedIds.size,
            changed = changedIds.size,
            noop = noopIds.size,
            missing = missingIds.size,
            duplicate = duplicateIds.size,
        )

        return TogglePlan.Success(
            action = selection.action,
            snapshot = snapshot,
            matchedIds = matchedIds.toList(),
            changedIds = changedIds,
            noopIds = noopIds,
            missingIds = missingIds.toList(),
            duplicateIds = duplicateIds.toList(),
            counts = counts,
        )
    }

    /** 收集库存坏 id：空白串与重复出现的 id；去重升序留痕。 */
    private fun collectBadInventoryIds(rules: List<ToggleRule>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = LinkedHashSet<String>()
        for (rule in rules) {
            if (rule.id.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[rule.id] ?: 0
            seen[rule.id] = count + 1
            if (count == 1) bad.add(rule.id)
        }
        return bad.sorted()
    }
}

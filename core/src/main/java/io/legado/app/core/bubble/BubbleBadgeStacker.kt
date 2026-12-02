package io.legado.app.core.bubble

/**
 * 气泡角标优先级堆叠 / 超量合并纯函数裁决器（core 侧纯 JVM：只做分组、排序与状态推进，
 * 不引 Android / androidx / ui 类型，不抛检查异常，所有边界进 [BubbleBadgeState] sealed 分支）。
 *
 * 〔口径〕
 * - 排序：优先级降序；同优先级按来源码字典序升序；排序稳定，同输入两次堆叠结果一致。
 * - 合并：同来源码计数求和；优先级取组内最大值；显示名取组内字典序最小的非空名。
 * - 可见：计数 0 不上屏；可见上限 [BubbleBadgeBudget.VISIBLE_LIMIT]，其余合成一条总括并写明被合并数。
 * - 截断：分组超 [BubbleBadgeBudget.MAX_GROUPS] 的尾部直接丢弃，落 [BubbleBadgeState.Capped]。
 * - 拒绝：负计数 / 空来源码落 [BubbleBadgeState.Rejected]，不静默降级。
 *
 * 〔纯函数承诺〕不持有可变状态、不读时钟、不联网；同输入同输出，重复堆叠同一集合结果一致。
 */
object BubbleBadgeStacker {

    /**
     * 堆叠入口：对一组原始角标出初始状态。
     *
     * 校验顺序：负计数闸 → 空来源码闸 → 零计数过滤 → 同来源合并 → 稳定排序 → 上限分流。
     *
     * @param raw 待堆叠原始条目；本函数不改入参
     * @return [BubbleBadgeState.Empty] / [BubbleBadgeState.Stacked] / [BubbleBadgeState.Merged] /
     *   [BubbleBadgeState.Capped] / [BubbleBadgeState.Rejected] 五选一封闭结论
     */
    fun stack(raw: List<BubbleBadge>): BubbleBadgeState {
        // 边界一：负计数不是合法量级，拒绝堆叠，带回触发条目来源码。
        for (badge in raw) {
            if (badge.count < 0) {
                return BubbleBadgeState.Rejected(
                    reason = BadgeRejectReason.NEGATIVE_COUNT,
                    detail = "来源 ${badge.sourceCode.ifBlank { "（空码）" }} 计数为 ${badge.count}，负计数拒绝堆叠",
                    offendingCode = badge.sourceCode.ifBlank { null },
                )
            }
        }

        // 边界二：空来源码无法做合并与字典序决胜，拒绝堆叠。
        for (badge in raw) {
            if (badge.sourceCode.isBlank()) {
                return BubbleBadgeState.Rejected(
                    reason = BadgeRejectReason.BLANK_SOURCE_CODE,
                    detail = "存在空 / 纯空白来源码条目（计数 ${badge.count}），拒绝堆叠",
                    offendingCode = null,
                )
            }
        }

        // 零计数不上屏；全部为零计数时落无角标态，不补占位条目。
        val valid = raw.filter { it.count > 0 }
        if (valid.isEmpty()) return BubbleBadgeState.Empty

        val groups = mergeGroups(valid)
        val sorted = groups.sortedWith(
            compareByDescending<Group> { it.priority }
                .thenBy { it.code },
        )
        val sourceMergedCount = valid.size - sorted.size

        // 未超可见上限：直接堆叠，无总括条。
        if (sorted.size <= BubbleBadgeBudget.VISIBLE_LIMIT) {
            return BubbleBadgeState.Stacked(
                visible = sorted.map { toBadge(it) },
                sourceMergedCount = sourceMergedCount,
            )
        }

        val visible = sorted.take(BubbleBadgeBudget.VISIBLE_LIMIT)
        val folded = sorted.drop(BubbleBadgeBudget.VISIBLE_LIMIT)

        // 未超硬截断线：折叠部分合成一条总括，被合并数可核。
        if (sorted.size <= BubbleBadgeBudget.MAX_GROUPS) {
            val summary = summaryBadge(folded)
            return BubbleBadgeState.Merged(
                visible = visible.map { toBadge(it) },
                summary = summary,
                mergedCount = folded.size,
                sourceMergedCount = sourceMergedCount,
            )
        }

        // 超硬截断线：保留上限内折叠组进总括，尾部丢弃并标 capped。
        val kept = folded.take(BubbleBadgeBudget.MAX_GROUPS - BubbleBadgeBudget.VISIBLE_LIMIT)
        val dropped = folded.drop(kept.size)
        val summary = summaryBadge(kept)
        return BubbleBadgeState.Capped(
            visible = visible.map { toBadge(it) } + summary,
            droppedCount = dropped.size,
            capped = true,
        )
    }

    /**
     * 清除单条：按来源码从当前上屏集合剔除后重新走堆叠管线。
     *
     * 空码 / 码不存在 / 无角标态 / 拒绝态原样返回（幂等）；总括条不单独保留，剔除后随重算生成。
     */
    fun dismiss(state: BubbleBadgeState, sourceCode: String): BubbleBadgeState {
        if (sourceCode.isBlank()) return state
        val current = when (state) {
            is BubbleBadgeState.Empty,
            is BubbleBadgeState.Rejected,
            -> return state

            is BubbleBadgeState.Stacked -> state.visible
            is BubbleBadgeState.Merged -> state.visible + state.summary
            is BubbleBadgeState.Capped ->
                state.visible.filter { it.sourceCode != BubbleBadgeBudget.SUMMARY_SOURCE_CODE }
        }
        if (current.none { it.sourceCode == sourceCode }) return state

        val retained = current
            .filter { it.sourceCode != sourceCode }
            .map { it.toInput() }
        return stack(retained)
    }

    /** 全清：回到无角标态，不留残余角标；拒绝态一并复位。 */
    fun clearAll(state: BubbleBadgeState): BubbleBadgeState = BubbleBadgeState.Empty

    // ---- 内部实现 ----

    /** 内部合并分组：来源码 / 显示名 / 优先级 / 命中计数；不对外暴露。 */
    private data class Group(
        val code: String,
        val label: String,
        val priority: Int,
        val count: Int,
    )

    /** 按来源码合并：计数求和，优先级取组内最大，显示名取字典序最小的非空名；保留首现顺序供稳定排序。 */
    private fun mergeGroups(valid: List<BubbleBadge>): List<Group> {
        val byCode = LinkedHashMap<String, MutableList<BubbleBadge>>()
        valid.forEach { badge -> byCode.getOrPut(badge.sourceCode) { mutableListOf() }.add(badge) }
        return byCode.map { (code, items) ->
            val label = items
                .filter { it.sourceLabel.isNotBlank() }
                .minByOrNull { it.sourceLabel }
                ?.sourceLabel
                ?: code
            Group(
                code = code,
                label = label,
                priority = items.maxOf { it.priority },
                count = items.sumOf { it.count },
            )
        }
    }

    /** 分组转上屏条目：计数 1 用来源名，>1 按「来源名 +N」口径。 */
    private fun toBadge(group: Group): StackedBadge {
        val displayText = if (group.count > 1) {
            "${group.label} +${group.count}"
        } else {
            group.label
        }
        return StackedBadge(
            sourceCode = group.code,
            sourceLabel = group.label,
            priority = group.priority,
            count = group.count,
            displayText = displayText,
        )
    }

    /** 折叠组转总括条：计数为折叠组命中计数之和，文案按模板写明被合并条目数。 */
    private fun summaryBadge(folded: List<Group>): StackedBadge {
        return StackedBadge(
            sourceCode = BubbleBadgeBudget.SUMMARY_SOURCE_CODE,
            sourceLabel = "其余",
            priority = folded.maxOf { it.priority },
            count = folded.sumOf { it.count },
            displayText = BubbleBadgeBudget.SUMMARY_TEXT_TEMPLATE.format(folded.size),
        )
    }

    /** 上屏条目回填为原始条目，供清除单条后重算堆叠。 */
    private fun StackedBadge.toInput(): BubbleBadge = BubbleBadge(
        sourceCode = sourceCode,
        sourceLabel = sourceLabel,
        priority = priority,
        count = count,
        text = displayText,
    )
}

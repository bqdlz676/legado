package io.legado.app.ui.backup

/**
 * 备份条目排除规则与容量预估判定器：给定条目类别 / 尺寸序列、类别规则集与整包字节上限，
 * 纯函数产出保留 / 排除清单、按类别字节合计与超容量超出量。状态模型、阈值常量与结论类型见
 * [BackupFilterState]。
 *
 * 〔纯度承诺〕不读时钟、不联网、不写文件系统、不起线程、不就地改动入参列表；同一输入两次调用
 * 结果逐项一致，不依赖 hash 序。本件不 import `android.*` / `androidx.*`，同包类型直接引用。
 *
 * 〔判定序·前序命中即落对应 sealed 分支，不再后移〕
 *  1. 条目列表为空 → [BackupFilterResult.EmptyInput]；
 *  2. 整包字节上限 ≤0 → [BackupFilterResult.InvalidCapacityLimit]；
 *  3. 规则集类别空名 / 重复登记 → [BackupFilterResult.EmptyCategoryName] /
 *     [BackupFilterResult.DuplicateCategory]；
 *  4. 条目类别空名 / 尺寸为负 → [BackupFilterResult.EmptyCategoryName] /
 *     [BackupFilterResult.InvalidEntrySize]；
 *  5. 黑名单先剔、白名单后筛；双命中按确定序黑名单优先并留痕；
 *  6. 保留集为空 → [BackupFilterResult.EmptyAfterFilter]；
 *  7. 保留总量超上限 → [BackupFilterResult.OverCapacity]（回报超出量）；
 *  8. 以上全部通过 → [BackupFilterResult.Accepted]。
 */
object BackupFilterPlanner {

    /**
     * 筛选与预估主入口。
     *
     * @param entries 待备份条目列表；空列表落 [BackupFilterResult.EmptyInput]。
     * @param rules 类别规则集；白 / 黑名单空表表示该规则不启用。
     * @param capacityLimit 整包预估字节上限；≤0 落 [BackupFilterResult.InvalidCapacityLimit]。
     */
    fun plan(
        entries: List<BackupFilterEntry>,
        rules: BackupFilterRuleSet = BackupFilterRuleSet(),
        capacityLimit: Long = BackupFilterLimits.DEFAULT_PACKAGE_BYTES_LIMIT,
    ): BackupFilterResult {
        // ① 空输入：无条目可筛选，不解释为已筛出空集。
        if (entries.isEmpty()) {
            return BackupFilterResult.EmptyInput("总条目为空：条目列表为空，无可筛选内容")
        }

        // ② 上限闸：非正上限无法判定超量，不按默认上限兜底。
        if (capacityLimit <= 0) {
            return BackupFilterResult.InvalidCapacityLimit(
                reason = "整包字节上限非法：limit=$capacityLimit，必须为正整数",
                limit = capacityLimit,
            )
        }

        // ③ 规则集闸：白 / 黑名单分别查空名与重复登记。
        checkRuleNames(rules.allowedCategories, "白名单")?.let { return it }
        checkRuleNames(rules.excludedCategories, "黑名单")?.let { return it }
        val allowedSet = rules.allowedCategories.map { it.trim() }.toSet()
        val excludedSet = rules.excludedCategories.map { it.trim() }.toSet()

        // ④ 条目闸：类别空名与负体积分别落对应拒绝态，不按 0 或默认类别静默兜底。
        val blankLabels = entries
            .filter { it.category.trim().isEmpty() }
            .map { it.label }
        if (blankLabels.isNotEmpty()) {
            return BackupFilterResult.EmptyCategoryName(
                reason = "条目类别名为空：存在空白类别名条目，类别不能为空白",
                offendingLabels = blankLabels,
            )
        }
        val negativeLabels = entries
            .filter { it.byteSize < 0 }
            .map { it.label }
        if (negativeLabels.isNotEmpty()) {
            return BackupFilterResult.InvalidEntrySize(
                reason = "条目大小为负：负体积不是合法条目，不按 0 静默兜底",
                offendingLabels = negativeLabels,
            )
        }

        // ⑤ 规则匹配：黑名单先剔，白名单后筛；双命中黑名单优先，notes 留痕。
        val notes = mutableListOf<String>()
        val kept = mutableListOf<BackupFilterEntry>()
        val excluded = mutableListOf<BackupFilterEntry>()
        for (entry in entries) {
            val category = entry.category.trim()
            val inBlack = category in excludedSet
            val whiteEnabled = allowedSet.isNotEmpty()
            val inWhite = whiteEnabled && category in allowedSet
            if (inBlack && inWhite) {
                notes += "类别「$category」同时命中白名单与黑名单：按确定序黑名单优先，" +
                    "条目「${entry.label}」排除"
            }
            when {
                inBlack -> excluded += entry
                whiteEnabled && !inWhite -> excluded += entry
                else -> kept += entry
            }
        }

        // ⑥ 筛选后空集：全部被排除，不解释为通过的空方案。
        val excludedBytes = excluded.sumOf { it.byteSize }
        if (kept.isEmpty()) {
            return BackupFilterResult.EmptyAfterFilter(
                reason = "全部条目被规则排除：保留集为空，未静默保留任何条目",
                excludedCount = excluded.size,
                excludedBytes = excludedBytes,
            )
        }

        // ⑦ 按类别汇总（保首次出现顺序），再走整包容量闸。
        val totals = LinkedHashMap<String, Long>()
        for (entry in kept) {
            val category = entry.category.trim()
            totals[category] = (totals[category] ?: 0L) + entry.byteSize
        }
        val byCategory = totals.map { CategoryByteTotal(it.key, it.value) }
        val keptBytes = kept.sumOf { it.byteSize }

        if (keptBytes > capacityLimit) {
            return BackupFilterResult.OverCapacity(
                reason = "超容量：保留条目预估 $keptBytes 字节，超过整包上限 $capacityLimit 字节，" +
                    "未静默截断或丢弃条目",
                kept = kept,
                excluded = excluded,
                byCategory = byCategory,
                keptBytes = keptBytes,
                limit = capacityLimit,
                excessBytes = keptBytes - capacityLimit,
                notes = notes,
            )
        }

        // ⑧ 通过：保留 / 排除清单与类别合计齐备。
        return BackupFilterResult.Accepted(
            kept = kept,
            excluded = excluded,
            byCategory = byCategory,
            keptBytes = keptBytes,
            excludedBytes = excludedBytes,
            notes = notes,
        )
    }

    /**
     * 规则名单校验：先查空白类别名，再查同名单内重复登记；任一命中即落对应 sealed 分支。
     *
     * @param names 名单类别表。
     * @param slot 名单位中文名（白名单 / 黑名单），仅用于拒绝态留痕。
     * @return 拒绝态结论；校验通过返回 `null`。
     */
    private fun checkRuleNames(names: List<String>, slot: String): BackupFilterResult? {
        val trimmed = names.map { it.trim() }
        val blanks = trimmed.indices
            .filter { trimmed[it].isEmpty() }
            .map { "$slot#$it" }
        if (blanks.isNotEmpty()) {
            return BackupFilterResult.EmptyCategoryName(
                reason = "规则集类别名为空：$slot 存在空白类别名，类别不能为空白",
                offendingLabels = blanks,
            )
        }
        val duplicates = trimmed
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return BackupFilterResult.DuplicateCategory(
                reason = "类别重复登记：$slot 内同名类别出现多次，名单不允许重复登记",
                duplicates = duplicates,
            )
        }
        return null
    }
}

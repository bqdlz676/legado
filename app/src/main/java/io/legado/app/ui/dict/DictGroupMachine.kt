package io.legado.app.ui.dict

/**
 * 词典按来源分组与跨源同名冲突留痕的纯函数迁移器（[DictGroupState] 出口 × [DictGroupEvent] 两类）。
 *
 * 为什么存在：把「整轮花名册 → 按内置 / 外置分两组 → 跨源同名逐对留痕 → 组内稳定排序 → 边界显式拒绝」
 * 的迁移规则从 ViewModel 抽成无状态纯函数：同一批条目两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态、不就地改动入参，可在单测里逐分支推演。校验未过显式拒绝（带原因），不抛异常、
 * 不静默出空、不静默丢条目。
 *
 * 〔分组口径〕
 * - 分两组：[DictSource.BUILTIN] 与 [DictSource.EXTERNAL] 各一组；只含一类来源时出 [DictGroupState.SingleGroup]，
 *   不为空组占位；两源均非空才出 [DictGroupState.Grouped] 或 [DictGroupState.Conflicted]；
 * - 同名冲突：名称归一（去空白、小写）后跨源重名即列出冲突对；冲突只留痕，不阻断分组、不替上层取舍；
 *   同源同名不报冲突；
 * - 组内排序：归一名称字典序升序，平局按 id 字典序兜底；组间次序固定内置在前、外置在后；
 * - 确定序：比较全部走显式 `compareBy`，输出序只由归一名称、id 与来源决定，不依赖集合 hash 序；
 * - 幂等：同一输入两次迁移结果逐字段一致；重复喂入同一名单不产生附加状态。
 *
 * 〔分工〕本件只做分组、冲突留痕与计数；包间启用与优先级归 [DictPackSwitcher]，版本比较归
 * [DictVersionComparator]，释义内命中定位归 [DictHitLocator]；本件不解析词库、不碰查询结果层。
 */
object DictGroupMachine {

    /**
     * 整轮分组入口：纯函数，按 [entries] 重算分组态；不修改入参清单与条目字段。
     *
     * @param entries 全量词典条目花名册（顺序任意，入口内按确定性键重排）
     * @return 重算后的 [DictGroupState]；校验未过返回 [DictGroupState.Rejected]
     */
    fun group(entries: List<DictGroupEntry>): DictGroupState {
        validate(entries)?.let { return it }

        val builtin = entries.filter { it.source == DictSource.BUILTIN }
            .sortedWith(compareEntry)
        val external = entries.filter { it.source == DictSource.EXTERNAL }
            .sortedWith(compareEntry)
        val conflicts = conflictsOf(builtin, external)
        val totalEntryCount = entries.sumOf { it.entryCount }

        return when {
            builtin.isEmpty() -> DictGroupState.SingleGroup(
                group = DictGroup(DictSource.EXTERNAL, external),
                count = external.size,
                totalEntryCount = totalEntryCount,
            )

            external.isEmpty() -> DictGroupState.SingleGroup(
                group = DictGroup(DictSource.BUILTIN, builtin),
                count = builtin.size,
                totalEntryCount = totalEntryCount,
            )

            conflicts.isEmpty() -> DictGroupState.Grouped(
                groups = groupsOf(builtin, external),
                builtinCount = builtin.size,
                externalCount = external.size,
                totalEntryCount = totalEntryCount,
            )

            else -> DictGroupState.Conflicted(
                groups = groupsOf(builtin, external),
                builtinCount = builtin.size,
                externalCount = external.size,
                totalEntryCount = totalEntryCount,
                conflicts = conflicts,
            )
        }
    }

    /**
     * 事件迁移入口：纯函数；复位回空闲，其余按事件走整轮分组。
     *
     * @param state 当前状态（本迁移器无状态，保留入参仅为事件归约口径对齐）
     * @param event 待处理事件
     * @return 迁移后的状态
     */
    fun reduce(state: DictGroupState, event: DictGroupEvent): DictGroupState = when (event) {
        is DictGroupEvent.Group -> group(event.entries)
        is DictGroupEvent.Reset -> DictGroupState.Idle
    }

    // ---- 私有不变量 ----

    /** 组内排序键：归一名称字典序，平局按 id 字典序；不依赖 hash 序。 */
    private val compareEntry = compareBy<DictGroupEntry>(
        { normalizeName(it.name) },
        { it.id },
    )

    /** 名称归一：去首尾空白后小写；大小写与首尾空白不参与重名判定。 */
    private fun normalizeName(raw: String): String = raw.trim().lowercase()

    /**
     * 校验花名册：空清单 / 空白 id / id 重复 / 名称为空 / 名称超上限 / 条目数为负 / 条数超上限；
     * 通过返回 `null`，未过返回 [DictGroupState.Rejected]。
     */
    private fun validate(entries: List<DictGroupEntry>): DictGroupState.Rejected? {
        if (entries.isEmpty()) {
            return rejected(DictGroupRejectReason.EMPTY_INPUT, "条目清单为空", entries)
        }

        val blankId = entries.firstOrNull { it.id.isBlank() }
        if (blankId != null) {
            return rejected(DictGroupRejectReason.BLANK_ID, "存在为空的 id", entries)
        }

        val duplicateId = entries.groupBy { it.id }
            .entries
            .firstOrNull { (_, list) -> list.size > 1 }
            ?.key
        if (duplicateId != null) {
            val count = entries.count { it.id == duplicateId }
            return rejected(
                DictGroupRejectReason.DUPLICATE_ID,
                "id=$duplicateId 重复 $count 次",
                entries,
            )
        }

        val blankName = entries.firstOrNull { it.name.isBlank() }
        if (blankName != null) {
            return rejected(
                DictGroupRejectReason.EMPTY_NAME,
                "id=${blankName.id} 名称为空",
                entries,
            )
        }

        val longName = entries.firstOrNull { it.name.trim().length > DictGroupLimits.MAX_NAME_LENGTH }
        if (longName != null) {
            return rejected(
                DictGroupRejectReason.NAME_TOO_LONG,
                "id=${longName.id} 名称 ${longName.name.trim().length} 字符，" +
                    "超上限 ${DictGroupLimits.MAX_NAME_LENGTH}",
                entries,
            )
        }

        val negativeCount = entries.firstOrNull { it.entryCount < 0 }
        if (negativeCount != null) {
            return rejected(
                DictGroupRejectReason.NEGATIVE_ENTRY_COUNT,
                "id=${negativeCount.id} 条目数 ${negativeCount.entryCount} 为负",
                entries,
            )
        }

        if (entries.size > DictGroupLimits.MAX_DICT_COUNT) {
            return rejected(
                DictGroupRejectReason.OVER_CAP,
                "词典数 ${entries.size} 超上限 ${DictGroupLimits.MAX_DICT_COUNT}",
                entries,
            )
        }

        return null
    }

    /** 装配分组清单：组间次序固定内置在前、外置在后。 */
    private fun groupsOf(
        builtin: List<DictGroupEntry>,
        external: List<DictGroupEntry>,
    ): List<DictGroup> = listOf(
        DictGroup(DictSource.BUILTIN, builtin),
        DictGroup(DictSource.EXTERNAL, external),
    )

    /**
     * 计算跨源同名冲突：按归一名称把内置侧与外置侧配对，同名两侧逐一成冲突对；
     * 同源同名不在此处留痕。配对结果按归一名称、内置 id、外置 id 显式排序，不依赖 hash 序。
     */
    private fun conflictsOf(
        builtin: List<DictGroupEntry>,
        external: List<DictGroupEntry>,
    ): List<DictNameConflict> {
        val externalByName = external.groupBy { normalizeName(it.name) }
        return builtin.flatMap { builtinEntry ->
            externalByName[normalizeName(builtinEntry.name)].orEmpty().map { externalEntry ->
                DictNameConflict(
                    normalizedName = normalizeName(builtinEntry.name),
                    builtinId = builtinEntry.id,
                    externalId = externalEntry.id,
                )
            }
        }.sortedWith(
            compareBy(
                { it.normalizedName },
                { it.builtinId },
                { it.externalId },
            ),
        )
    }

    /** 装配拒绝态：原因、说明与原始花名册一并回带。 */
    private fun rejected(
        reason: DictGroupRejectReason,
        message: String,
        entries: List<DictGroupEntry>,
    ): DictGroupState.Rejected =
        DictGroupState.Rejected(reason = reason, message = message, rejected = entries)
}

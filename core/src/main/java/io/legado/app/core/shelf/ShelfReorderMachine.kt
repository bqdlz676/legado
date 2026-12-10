package io.legado.app.core.shelf

/**
 * 书架分组拖拽重排裁决器（纯函数，归功能侧 core）。
 *
 * 〔职责〕把一条拖拽事件裁决成 [ShelfReorderState]：组内条目拖到目标下标返回新序列；
 * 目标下标越界钳制到 [0, size-1] 并回报；跨组移动必须显式带目标组键且经授权；条目不存在、
 * 重复 id 拒收；拖到自身下标返回原位；组内其余条目相对序不变。
 *
 * 〔与策略排序的区别〕本件是「用户手动重排」：只挪动手势指定的那一条，其余条目保持既有
 * 相对序；[ShelfOrderPolicy.sort] 是「策略排序」：按时间 / 书名 / 作者等键整体重排，并列按
 * id 兜底。两者口径不同，不得互相替代（冲突矩阵见交付报告 §未验证项与交接）。
 *
 * 〔为什么归 core〕裁决规则是零 android / 零 ui 依赖的纯 JVM 规则，与 [ShelfReducer] 同类，
 * 可在纯 JVM 下单测；视觉侧只发事件、不就地改顺序，规则全部收口在这里。
 *
 * 〔不可变承诺〕输入 Map / List 不被改写；进入结果的序列都经 `toList()` 快照复制；同一输入
 * 两次裁决结果逐位一致；结果只依赖输入列表的显式次序，不依赖 Map / Set 的 hash 迭代序；
 * 无 IO、无 clock、无随机、无可变全局。
 */
object ShelfReorderMachine {

    /**
     * 裁决主入口：当前分组书目 + 拖拽事件 → 下一个裁决结果（纯函数，不改写入参）。
     *
     * @param groups 当前分组书目：组键 -> 组内条目快照；组内次序即当前展示次序
     * @param event 拖拽事件；组内拖拽 [ShelfReorderEvent.DragItem.targetGroupKey] 传 null
     * @param allowCrossGroup 是否授权跨组移动；未授权时目标组与原组不同直接拒收
     */
    fun reorder(
        groups: Map<String, List<ShelfReorderItem>>,
        event: ShelfReorderEvent.DragItem,
        allowCrossGroup: Boolean = false,
    ): ShelfReorderState {
        val id = event.itemId
        if (id.isBlank()) {
            return reject(
                ShelfReorderRejectReason.UNKNOWN_ITEM,
                "拖拽条目 id 为空白，拒绝裁决",
            )
        }
        val duplicates = findDuplicateIds(groups)
        if (duplicates.isNotEmpty()) {
            return reject(
                ShelfReorderRejectReason.DUPLICATE_ID,
                "书目含重复 id：${duplicates.joinToString(", ")}，无法唯一定位条目",
            )
        }
        val located = locate(groups, id)
            ?: return reject(
                ShelfReorderRejectReason.UNKNOWN_ITEM,
                "条目「$id」不在当前分组书目内，拒绝拖拽",
            )

        val targetKey = event.targetGroupKey?.trim().orNull()
        return when {
            targetKey == null -> reorderInGroup(groups, located, event.targetIndex)
            targetKey == located.groupKey -> reorderInGroup(groups, located, event.targetIndex)
            !allowCrossGroup -> reject(
                ShelfReorderRejectReason.CROSS_GROUP_UNAUTHORIZED,
                "条目「$id」原组「${located.groupKey}」与目标组「$targetKey」不一致且未授权跨组移动",
            )
            targetKey !in groups -> reject(
                ShelfReorderRejectReason.CROSS_GROUP_UNAUTHORIZED,
                "目标分组「$targetKey」不存在于当前书目，条目「$id」拒绝移入",
            )
            else -> moveAcrossGroup(groups, located, targetKey, event.targetIndex)
        }
    }

    /**
     * 显式跨组移动入口：必须带非空白目标组键，空白 / 缺失落 [ShelfReorderRejectReason.MISSING_TARGET_GROUP_KEY]。
     *
     * 为什么独立入口：跨组是改归属的动作，手势层不能靠默认值猜目标组；键缺失时必须显式拒收，
     * 不许回退成组内拖拽。本入口恒以授权口径裁决，授权与否仍由主入口 [reorder] 兜底。
     */
    fun moveAcrossGroup(
        groups: Map<String, List<ShelfReorderItem>>,
        itemId: String,
        targetGroupKey: String?,
        targetIndex: Int,
    ): ShelfReorderState {
        if (targetGroupKey.isNullOrBlank()) {
            return reject(
                ShelfReorderRejectReason.MISSING_TARGET_GROUP_KEY,
                "跨组移动缺少目标分组键，条目「$itemId」拒绝移动",
            )
        }
        return reorder(
            groups = groups,
            event = ShelfReorderEvent.DragItem(
                itemId = itemId,
                targetGroupKey = targetGroupKey,
                targetIndex = targetIndex,
            ),
            allowCrossGroup = true,
        )
    }

    /** 组内重排：原位直返；越界先钳制再落位；其余条目相对序不变。 */
    private fun reorderInGroup(
        groups: Map<String, List<ShelfReorderItem>>,
        located: Located,
        requestedIndex: Int,
    ): ShelfReorderState {
        val list = groups.getValue(located.groupKey)
        val size = list.size
        if (requestedIndex == located.index) {
            return ShelfReorderState.KeptInPlace(located.index)
        }
        val clamped = requestedIndex.coerceIn(0, size - 1)
        val remaining = list.filterNot { it.id == located.id }
        val insertAt = clamped.coerceAtMost(remaining.size)
        val moved = located.item.copy(groupIndex = insertAt)
        val sequence = (remaining.toMutableList().apply { add(insertAt, moved) })
            .mapIndexed { index, entry -> entry.copy(groupIndex = index) }
        return if (clamped != requestedIndex) {
            ShelfReorderState.Clamped(requestedIndex, clamped, sequence)
        } else {
            ShelfReorderState.Reordered(sequence)
        }
    }

    /** 跨组移动：从原组移除、插入目标组钳制下标；目标组新序列下标重算，原组其余条目相对序不变。 */
    private fun moveAcrossGroup(
        groups: Map<String, List<ShelfReorderItem>>,
        located: Located,
        targetKey: String,
        requestedIndex: Int,
    ): ShelfReorderState {
        val targetList = groups.getValue(targetKey)
        val targetSize = targetList.size
        val clamped = requestedIndex.coerceIn(0, targetSize - 1)
        val insertAt = clamped.coerceAtMost(targetList.size)
        val moved = located.item.copy(groupKey = targetKey, groupIndex = insertAt)
        val targetMutable = targetList.toMutableList()
        targetMutable.add(insertAt, moved)
        val sequence = targetMutable.mapIndexed { index, entry -> entry.copy(groupIndex = index) }
        return if (clamped != requestedIndex) {
            ShelfReorderState.Clamped(requestedIndex, clamped, sequence)
        } else {
            ShelfReorderState.Reordered(sequence)
        }
    }

    /** 条目定位结果：组键、组内下标与条目快照；未命中由主入口落 [ShelfReorderRejectReason.UNKNOWN_ITEM]。 */
    private data class Located(val id: String, val groupKey: String, val index: Int, val item: ShelfReorderItem)

    /** 按 id 在各组内顺序查找；返回首个命中位置。重复 id 已在入口先拒收，命中即唯一。 */
    private fun locate(groups: Map<String, List<ShelfReorderItem>>, id: String): Located? {
        for ((groupKey, list) in groups) {
            val index = list.indexOfFirst { it.id == id }
            if (index != ShelfReorderThreshold.INDEX_NOT_FOUND) {
                return Located(id, groupKey, index, list[index])
            }
        }
        return null
    }

    /** 重复 id 检测：全书架按 id 归组，出现次数大于 1 的 id 按字典序返回（不依赖 hash 序）。 */
    private fun findDuplicateIds(groups: Map<String, List<ShelfReorderItem>>): List<String> =
        groups.values.flatten().groupBy { it.id }
            .filterValues { entries -> entries.size > 1 }
            .keys.sorted()

    /** 组装显式拒绝态；细节纯文本，不带平台异常类型。 */
    private fun reject(reason: ShelfReorderRejectReason, detail: String): ShelfReorderState.Rejected =
        ShelfReorderState.Rejected(reason, detail)

    /** 空白串归一为 null；组键空白与 null 同口径（组内拖拽）。 */
    private fun String?.orNull(): String? = this?.takeIf { it.isNotBlank() }
}

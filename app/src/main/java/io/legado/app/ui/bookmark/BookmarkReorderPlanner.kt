package io.legado.app.ui.bookmark

/**
 * 书签平铺列表拖拽重排裁决器（纯函数，零 android / 零 ui 类型依赖）。
 *
 * 〔职责〕把一次「标识列表 + 源下标 + 目标下标」手势裁决成 [BookmarkReorderState]：
 * 摘出源条目后按目标槽位插回，其余条目保持原相对序；源小于夹取槽位时插入位减一；
 * 新序列长度与输入一致、下标自 0 连续回填；目标下标越过末尾夹取到末位并独立留痕；
 * 空列表、重复标识、负下标、源下标越界显式拒收。
 *
 * 〔与相邻件分工〕既有 `core/shelf/ShelfReorderMachine.kt` 按条目 id 定位且支持跨组，
 * 既有 `core/ink/InkLayerMachine.kt` 按层 id 定位且越界位次直接拒收；本件是平铺单列表的
 * 下标对下标裁决，不做身份找回、不分组、不鉴权跨组，三件口径不同，互不引用私有符号。
 *
 * 〔不可变承诺〕输入 List 不被改写；进入结果的序列都经快照复制；同一输入两次裁决逐位一致；
 * 结果只依赖输入列表的显式次序，不依赖 Map / Set 的 hash 迭代序；无 IO、无 clock、无随机、
 * 无可变全局。
 */
object BookmarkReorderPlanner {

    /**
     * 裁决主入口：标识列表 + 拖拽下标对 → 下一个裁决结果（纯函数，不改写入参）。
     *
     * @param identifiers 当前书签标识快照，次序即当前展示次序；空列表 / 含重复标识拒收
     * @param sourceIndex 被拖拽条目下标；为负或越过末尾拒收
     * @param targetIndex 拟落位下标；为负拒收，越过末尾夹取到末位并留痕
     * @return 各 [BookmarkReorderState] 分支之一；拒绝态保留手势原值回显
     */
    fun plan(
        identifiers: List<String>,
        sourceIndex: Int,
        targetIndex: Int,
    ): BookmarkReorderState {
        if (identifiers.isEmpty()) {
            return reject(
                BookmarkReorderRejectReason.EMPTY_LIST,
                "书签列表为空，无可移动条目，拒绝重排",
                sourceIndex,
                targetIndex,
            )
        }

        val duplicates = findDuplicateIds(identifiers)
        if (duplicates.isNotEmpty()) {
            return reject(
                BookmarkReorderRejectReason.DUPLICATE_ID,
                "书签标识重复：${duplicates.joinToString(", ")}，无法唯一定位被拖拽条目",
                sourceIndex,
                targetIndex,
            )
        }

        if (sourceIndex < 0) {
            return reject(
                BookmarkReorderRejectReason.SOURCE_NEGATIVE,
                "源下标 ${sourceIndex} 为负，不在列表下标区间内",
                sourceIndex,
                targetIndex,
            )
        }

        if (targetIndex < 0) {
            return reject(
                BookmarkReorderRejectReason.TARGET_NEGATIVE,
                "目标下标 ${targetIndex} 为负，不在列表下标区间内",
                sourceIndex,
                targetIndex,
            )
        }

        val size = identifiers.size
        if (sourceIndex >= size) {
            return reject(
                BookmarkReorderRejectReason.SOURCE_OUT_OF_RANGE,
                "源下标 ${sourceIndex} 越过末尾（列表 ${size} 条，合法区间 0..${size - 1}）",
                sourceIndex,
                targetIndex,
            )
        }

        if (sourceIndex == targetIndex) {
            return BookmarkReorderState.KeptInPlace(
                index = sourceIndex,
                order = identifiers.toList(),
            )
        }

        val clampedTarget = targetIndex.coerceIn(0, size - 1)
        // 摘出源条目后插回：源小于夹取槽位时插入位减一，其余条目保持原相对序。
        val insertAt = if (sourceIndex < clampedTarget) clampedTarget - 1 else clampedTarget
        val moved = identifiers[sourceIndex]
        val rest = identifiers.filterIndexed { index, _ -> index != sourceIndex }
        val order = ArrayList<String>(size)
        order.addAll(rest)
        order.add(insertAt, moved)

        val trace = BookmarkReorderTrace(
            sourceIndex = sourceIndex,
            requestedTargetIndex = targetIndex,
            clampedTargetIndex = clampedTarget,
            finalTargetIndex = insertAt,
            clamped = clampedTarget != targetIndex,
        )

        return if (trace.clamped) {
            BookmarkReorderState.Clamped(order = order.toList(), trace = trace)
        } else {
            BookmarkReorderState.Reordered(order = order.toList(), trace = trace)
        }
    }

    /**
     * 重复标识归集：同一标识出现次数大于 1 即重复；重复标识按字典序返回，不依赖 hash 序。
     * 重复导致被拖拽条目无法唯一定位，整批拒收，不在内部按首现位置兜底。
     */
    private fun findDuplicateIds(identifiers: List<String>): List<String> {
        val count = LinkedHashMap<String, Int>()
        for (id in identifiers) {
            count[id] = count.getOrDefault(id, 0) + 1
        }
        return count.entries
            .filter { entry -> entry.value > 1 }
            .map { entry -> entry.key }
            .sorted()
    }

    /** 组装显式拒绝态；细节纯文本，不带平台异常类型。 */
    private fun reject(
        reason: BookmarkReorderRejectReason,
        detail: String,
        sourceIndex: Int,
        targetIndex: Int,
    ): BookmarkReorderState.Rejected =
        BookmarkReorderState.Rejected(reason, detail, sourceIndex, targetIndex)
}

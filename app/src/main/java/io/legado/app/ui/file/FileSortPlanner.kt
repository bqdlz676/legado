package io.legado.app.ui.file

/**
 * 文件列表多键排序纯函数规划器（功能内核，零 android / androidx import）。
 *
 * 排序层级（自上而下，上层并列才交下层）：
 * 1. 目录优先：目录恒居文件之前；目录组内与文件组内各自按主键 → 次键排。
 * 2. 主键：按 [FileSortRequest.primaryKey] 与方向比较。
 * 3. 次键：主键并列时按次键与次键方向比较；未设次键则跳过。
 * 4. 稳定次序：主键次键全部并列时按原输入下标升序，不依赖排序算法本身的稳定性。
 *
 * 纯度承诺：不读时钟（参考时刻由请求注入）、不抛运行时异常、不就地改动入参列表；
 * 同一输入两次调用结果逐项一致。
 */
object FileSortPlanner {

    /**
     * 条目上限：单批参与排序的条目数硬顶。
     *
     * 锚点：同 UI 层先例 `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt:25`
     * `MAX_ENTRIES = 200`；`app/src/main/java/io/legado/app/ui/file/` 既有两件
     * （`FileManageViewModel` / `FilePickerViewModel`）均未设条目上限常量，本件取同量级 200。
     */
    const val MAX_ENTRIES = 200

    /**
     * 规划入口：校验 → 多键稳定排序，出封闭结论。
     *
     * 校验顺序：空列表 → 主键名解析 → 次键名解析 → 主次键重复 → 负大小 → 未来时间；
     * 任一闸不过即终结，不再进入排序分支。
     */
    fun plan(entries: List<FileSortEntry>, request: FileSortRequest): FileSortResult {
        if (entries.isEmpty()) return FileSortResult.EmptyList

        if (entries.size > MAX_ENTRIES) {
            return FileSortResult.OverCapacity(entryCount = entries.size, limit = MAX_ENTRIES)
        }

        val primary = FileSortKey.fromName(request.primaryKey) ?: return FileSortResult.InvalidKey(
            keyName = request.primaryKey,
            reason = "主键「${request.primaryKey}」不在三键枚举内（名称/大小/修改时间）",
        )

        val secondary = request.secondaryKey?.let { name ->
            FileSortKey.fromName(name) ?: return FileSortResult.InvalidKey(
                keyName = name,
                reason = "次键「$name」不在三键枚举内（名称/大小/修改时间）",
            )
        }

        if (secondary != null && secondary == primary) {
            return FileSortResult.DuplicateKey(primary = primary, secondary = secondary)
        }

        entries.firstOrNull { it.size < 0 }?.let { bad ->
            return FileSortResult.InvalidSize(entryName = bad.name, size = bad.size)
        }

        entries.firstOrNull { it.modifiedAt > request.referenceTime }?.let { bad ->
            return FileSortResult.InvalidFutureTime(
                entryName = bad.name,
                modifiedAt = bad.modifiedAt,
                referenceTime = request.referenceTime,
            )
        }

        val indexed = entries.withIndex()
            .map { (index, entry) -> IndexedEntry(index = index, entry = entry) }
        val comparator = Comparator<IndexedEntry> { x, y ->
            dirCompare(x.entry, y.entry)
                .ifZero { compareKey(x.entry, y.entry, primary, request.primaryDirection) }
                .ifZero {
                    secondary?.let { compareKey(x.entry, y.entry, it, request.secondaryDirection) } ?: 0
                }
                .ifZero { x.index.compareTo(y.index) }
        }
        return FileSortResult.Sorted(indexed.sortedWith(comparator).map { it.entry })
    }

    /** 目录优先比较：目录恒在前；同类返回 0，交主键层级。 */
    private fun dirCompare(a: FileSortEntry, b: FileSortEntry): Int = when {
        a.isDirectory == b.isDirectory -> 0
        a.isDirectory -> -1
        else -> 1
    }

    /** 单键比较分发：按键类型走文本 / 大小 / 时间三条比较支路。 */
    private fun compareKey(a: FileSortEntry, b: FileSortEntry, key: FileSortKey, dir: FileSortDirection): Int =
        when (key) {
            FileSortKey.NAME -> compareName(a.name, b.name, dir)
            FileSortKey.SIZE -> applyDir(a.size.compareTo(b.size), dir)
            FileSortKey.MODIFIED_TIME -> applyDir(a.modifiedAt.compareTo(b.modifiedAt), dir)
        }

    /**
     * 名称比较：空白恒排末位；双侧空白并列交下层。非空白按 UTF-16 代码单元字典序，
     * 纯 JVM 下确定可复现，不依赖区域敏感排序。
     */
    private fun compareName(a: String, b: String, dir: FileSortDirection): Int {
        val aBlank = a.isBlank()
        val bBlank = b.isBlank()
        if (aBlank && bBlank) return 0
        if (aBlank) return 1
        if (bBlank) return -1
        return applyDir(a.compareTo(b), dir)
    }

    /** 方向反转：降序时把比较结果取负；升序原样返回。 */
    private fun applyDir(cmp: Int, dir: FileSortDirection): Int =
        if (dir == FileSortDirection.ASC) cmp else -cmp

    /** 比较链短路：当前层非零即采用，为零才交下一层。 */
    private inline fun Int.ifZero(next: () -> Int): Int = if (this == 0) next() else this

    /** 带原输入下标的中间记录：稳定次序兜底以此为准，不依赖排序算法稳定性。 */
    private data class IndexedEntry(val index: Int, val entry: FileSortEntry)
}

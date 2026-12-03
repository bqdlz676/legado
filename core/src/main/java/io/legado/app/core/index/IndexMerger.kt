package io.legado.app.core.index

import io.legado.app.core.index.IndexMergeState.IndexMergeEntry
import io.legado.app.core.index.IndexMergeState.IndexMergeEvent
import io.legado.app.core.index.IndexMergeState.IndexMergeGroup
import io.legado.app.core.index.IndexMergeState.IndexMergeRejectReason
import io.legado.app.core.index.IndexMergeState.IndexMergeResult

/**
 * 名物索引同音同形条目归并与代表项裁决纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批 [IndexMergeEntry]，并组、代表项三键裁决、组内 / 组间稳定排序、
 * 六类边界拒绝都是封闭规则判定；本件不做分词、不读时钟、不读写存储、不起线程，不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。持久化与渲染归后置接线层。
 *
 * 〔归并顺序，固定不变〕
 * 1. 空输入闸：条目表为空 → [IndexMergeRejectReason.EMPTY_INPUT]。
 * 2. 键重复闸：同批内部键重复 → [IndexMergeRejectReason.DUPLICATE_KEY]，重复键 detail 列全。
 * 3. 拼音键空闸：拼音键 trim 后为空 → [IndexMergeRejectReason.EMPTY_PINYIN_KEY]。
 * 4. 条目数闸：条数超 [IndexMergeState.MAX_MERGE_ENTRIES] → [IndexMergeRejectReason.OVER_ENTRY_LIMIT]。
 * 5. 显示名空闸：显示名 trim 后为空 → [IndexMergeRejectReason.EMPTY_DISPLAY_NAME]。
 * 6. 并组：拼音键（trim）相等且显示名首字（trim 后首字符）相等为一组；不同首字不并。
 * 7. 代表项裁决：出现次数升序 → 显示名长度升序 → 键名字典序升序；三键全等保首现序（稳定）。
 * 8. 排序：组内被并入键按键名升序；组按代表键升序；组数超 [IndexMergeState.MAX_MERGE_GROUPS]
 *    → [IndexMergeRejectReason.OVER_GROUP_LIMIT]。
 *
 * 〔纯函数约束〕不就地改动入参表与入参条目；同输入两次调用结论逐字段一致（幂等）；
 * 不依赖 map 遍历序或 hash 序，所有产出顺序都由显式比较器定；不抛运行时异常，
 * 非法输入一律落封闭 [IndexMergeResult] 分支。
 */
object IndexMerger {

    /** 复合分组键分隔符：取不在拼音字母与汉字内的单位分隔符 U+001F，避免拼音键与首字拼接撞键。 */
    private const val GROUP_KEY_SEPARATOR: String = "\u001F"

    /**
     * 批量归并：一批条目经空表 / 重复键 / 拼音空 / 条目超限 / 显示名空闸后，并组裁决，
     * 返回封闭两态之一。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出组快照均为不可变，由接线层决定如何落表。
     */
    fun merge(input: List<IndexMergeEntry>): IndexMergeResult {
        val events = mutableListOf<IndexMergeEvent>()

        // 闸一：空输入。
        if (input.isEmpty()) {
            events += IndexMergeEvent.InputEmpty
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.EMPTY_INPUT,
                message = "条目表为空，无任何可归并条目",
                detail = "入参条目数为 0",
                events = events.toList(),
            )
        }

        // 闸二：内部键重复；重复键按字典序列全，禁静默去重留一条。
        val duplicateKeys = input.asSequence()
            .groupingBy { it.key }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        if (duplicateKeys.isNotEmpty()) {
            duplicateKeys.forEach { events += IndexMergeEvent.DuplicateKey(it) }
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.DUPLICATE_KEY,
                message = "条目键重复，同批内部键不得重复",
                detail = "重复键：$duplicateKeys",
                events = events.toList(),
            )
        }

        // 闸三：拼音键 trim 后为空。
        val blankPinyinKeys = input.filter { it.pinyinKey.trim().isEmpty() }.map { it.key }.sorted()
        if (blankPinyinKeys.isNotEmpty()) {
            blankPinyinKeys.forEach { events += IndexMergeEvent.PinyinKeyBlank(it) }
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.EMPTY_PINYIN_KEY,
                message = "存在拼音键为空的条目，无读音分组依据",
                detail = "空拼音键条目：$blankPinyinKeys",
                events = events.toList(),
            )
        }

        // 闸四：条目数超上限。
        if (input.size > IndexMergeState.MAX_MERGE_ENTRIES) {
            events += IndexMergeEvent.EntryOverLimit(input.size, IndexMergeState.MAX_MERGE_ENTRIES)
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.OVER_ENTRY_LIMIT,
                message = "条目数超归并上限",
                detail = "条目数 ${input.size}，上限 ${IndexMergeState.MAX_MERGE_ENTRIES}",
                events = events.toList(),
            )
        }

        // 闸五：显示名 trim 后为空。
        val blankDisplayKeys = input.filter { it.displayName.trim().isEmpty() }.map { it.key }.sorted()
        if (blankDisplayKeys.isNotEmpty()) {
            blankDisplayKeys.forEach { events += IndexMergeEvent.DisplayNameBlank(it) }
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.EMPTY_DISPLAY_NAME,
                message = "存在显示名为空的条目，无展示与首字依据",
                detail = "空显示名条目：$blankDisplayKeys",
                events = events.toList(),
            )
        }

        // 闸六：按「拼音键 + 显示名首字」复合键并组；LinkedHashMap 仅保内部遍历序，
        // 最终组序与组内序都由显式比较器定，不依赖 map 序。
        val grouped = LinkedHashMap<String, MutableList<IndexMergeEntry>>()
        for (entry in input) {
            val firstChar = entry.displayName.trim().first().toString()
            val groupKey = entry.pinyinKey.trim() + GROUP_KEY_SEPARATOR + firstChar
            grouped.getOrPut(groupKey) { mutableListOf() } += entry
        }

        // 闸七：代表项三键裁决 + 组内被并入键稳定升序。
        val rawGroups = grouped.map { (_, members) ->
            val representative = members.minWith(representativeComparator)
            val memberKeys = members
                .filterNot { it.key == representative.key }
                .map { it.key }
                .sorted()
            IndexMergeGroup(representative = representative, memberKeys = memberKeys)
        }

        // 闸八：组按代表键字典序稳定升序；组数超上限整体拒绝。
        val groups = rawGroups.sortedBy { it.representative.key }
        if (groups.size > IndexMergeState.MAX_MERGE_GROUPS) {
            events += IndexMergeEvent.GroupOverLimit(groups.size, IndexMergeState.MAX_MERGE_GROUPS)
            return IndexMergeResult.Rejected(
                reason = IndexMergeRejectReason.OVER_GROUP_LIMIT,
                message = "归并组数超上限",
                detail = "组数 ${groups.size}，上限 ${IndexMergeState.MAX_MERGE_GROUPS}",
                events = events.toList(),
            )
        }

        groups.forEach { group ->
            events += IndexMergeEvent.GroupMerged(group.representative.key, group.memberKeys.size)
        }
        return IndexMergeResult.Merged(
            groups = groups,
            entryCount = input.size,
            events = events.toList(),
        )
    }

    /**
     * 代表项裁决比较器：出现次数升序 → 显示名长度升序 → 键名字典序升序；
     * 三键全等时由 `minWith` 保留入参首现序（稳定），不引入额外乱序。
     */
    private val representativeComparator: Comparator<IndexMergeEntry> =
        compareBy<IndexMergeEntry> { it.occurrence }
            .thenBy { it.displayName.trim().length }
            .thenBy { it.key }
}

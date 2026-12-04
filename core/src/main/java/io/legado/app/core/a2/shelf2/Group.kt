package io.legado.app.core.a2.shelf2

/**
 * 分组指派：一本书落到一个组名。
 *
 * 为什么指派是一条一条进来的：书架导入、批量改组、单本拖组三种入口来源不同，
 * 本层在收口处统一裁决，而不是假设上层已经去过重。
 *
 * @param bookId 书唯一标识
 * @param groupName 组名；null 或纯空白判 invalid，归入未分组
 */
data class GroupAssignment(
    val bookId: String,
    val groupName: String?,
)

/**
 * 分组结果：自定义组表（按首次出现序）+ 未分组清单 + 两项计数。
 *
 * @param groups 组名 -> 书 id 清单；组内去重，顺序按指派先后
 * @param ungrouped 未分组书 id 清单；去重
 * @param dupGroupCount 同书被再次指派到组的次数；只留首个组，其余记 dup
 * @param invalidCount 组名空白判 invalid 的指派次数
 */
data class GroupResult(
    val groups: Map<String, List<String>>,
    val ungrouped: List<String>,
    val dupGroupCount: Long,
    val invalidCount: Long,
)

/** 分组裁决器：把一批指派收口成组表；不持有书架条目本身。 */
object BookGrouping {

    /**
     * 收口一批指派。
     *
     * 口径：
     * 1. 组名 null 或 trim 后为空 → invalid，书进未分组清单；
     * 2. 同一本书已在某个组里时，后续指派一律记 dupGroup，只保留首个组；
     * 3. 同组内重复指派同一本书也记 dup，清单不重复收录；
     * 4. 组表与未分组清单都保持首次出现顺序，便于上层稳定渲染。
     */
    fun assign(assignments: List<GroupAssignment>): GroupResult {
        val groups = LinkedHashMap<String, MutableList<String>>()
        val ungrouped = mutableListOf<String>()
        val groupOf = LinkedHashMap<String, String>()
        var dupGroup = 0L
        var invalid = 0L

        for (assignment in assignments) {
            val name = assignment.groupName?.trim().orEmpty()
            if (name.isEmpty()) {
                invalid++
                if (!ungrouped.contains(assignment.bookId)) {
                    ungrouped.add(assignment.bookId)
                }
                continue
            }

            val previous = groupOf[assignment.bookId]
            if (previous == null) {
                groupOf[assignment.bookId] = name
                val bucket = groups.getOrPut(name) { mutableListOf() }
                if (!bucket.contains(assignment.bookId)) {
                    bucket.add(assignment.bookId)
                }
            } else {
                dupGroup++
            }
        }

        val frozenGroups = groups.mapValues { it.value.toList() }
        return GroupResult(
            groups = frozenGroups,
            ungrouped = ungrouped.toList(),
            dupGroupCount = dupGroup,
            invalidCount = invalid,
        )
    }

    /** 未分组的固定组名：上层展示侧用它对齐「未分组」入口，不在各处写死字符串。 */
    const val UNGROUPED: String = "__ungrouped__"
}

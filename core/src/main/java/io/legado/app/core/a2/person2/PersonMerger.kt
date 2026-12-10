package io.legado.app.core.a2.person2

/**
 * 人物聚合核心件：人物条目按标识 / 别名归并、出场次数累加与稳定排序都在这里裁定。
 *
 * 为什么存在：上层人物卡片只关心「同一人物最后剩哪条、出场多少次」，归并口径必须由
 * 功能侧纯函数统一，避免各列表把同一人物的别名条目重复铺开。本件不查远端、不读会话
 * 状态，同一输入两次调用分组顺序逐序一致。
 */
object PersonMerger {

    /** 人物条目（不可变纯数据）。 */
    data class PersonEntry(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val appearances: Int,
        val faction: String,
    )

    /** 聚合回执三态。 */
    sealed interface MergeOutcome {

        /** 归并成功：合并后的人物表，顺序稳定。 */
        data class Assumed(val merged: List<PersonEntry>) : MergeOutcome

        /** 部分条目缺标识 / 缺名已剔除，回执带上剔除条数与剩余合并结果。 */
        data class Clamped(
            val merged: List<PersonEntry>,
            val droppedCount: Int,
        ) : MergeOutcome

        /** 整批输入非法：返回空表兜底，不抛异常、不返 null。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
            val fallback: List<PersonEntry>,
        ) : MergeOutcome
    }

    /**
     * 把一批条目按标识归并；同标识条目别名取并集、出场次数相加，结果按出场降序、姓名升序排序。
     *
     * 纯函数：不读随机源、不读时钟；条目缺标识或姓名时先剔除，一条有效条目都不剩时
     * 返回 [MergeOutcome.Invalid]。
     */
    fun merge(items: List<PersonEntry>): MergeOutcome {
        if (items.isEmpty()) {
            return MergeOutcome.Invalid(
                field = "items",
                rawValue = "",
                fallback = emptyList(),
            )
        }
        val valid = mutableListOf<PersonEntry>()
        var dropped = 0
        for (item in items) {
            if (item.id.isBlank() || item.name.isBlank()) {
                dropped += 1
                continue
            }
            valid.add(item)
        }
        if (valid.isEmpty()) {
            return MergeOutcome.Invalid(
                field = "items",
                rawValue = "all-invalid",
                fallback = emptyList(),
            )
        }
        val byId: Map<String, List<PersonEntry>> = valid.groupBy { it.id }
        val merged = byId.values.map { group ->
            group.reduce { acc, entry -> mergeTwo(acc, entry) }
        }
        val sorted = stableSort(merged)
        return if (dropped > 0) {
            MergeOutcome.Clamped(merged = sorted, droppedCount = dropped)
        } else {
            MergeOutcome.Assumed(merged = sorted)
        }
    }

    /**
     * 合并两条同标识条目：出场次数相加，别名取并集，阵营保留出场较多那条的阵营。
     * 为什么在核心件内：去重合并是归并的第二支路，与分组共用同一批条目类型。
     */
    fun mergeDuplicates(left: PersonEntry, right: PersonEntry): PersonEntry = mergeTwo(left, right)

    /**
     * 稳定排序：出场次数降序在前，同出场按姓名升序；排序不改变等权条目之外的语义。
     */
    fun stableSort(items: List<PersonEntry>): List<PersonEntry> {
        return items.sortedWith(
            compareByDescending<PersonEntry> { it.appearances }.thenBy { it.name },
        )
    }

    /**
     * 取出场次数最高的代表人物；空表返回 null 式空回执由调用方兜底，本件不猜人物。
     */
    fun topCharacter(items: List<PersonEntry>): PersonEntry? {
        if (items.isEmpty()) return null
        return stableSort(items).first()
    }

    /**
     * 出场总人次：合法条目出场次数之和；空表返回 0，不做除零与负数累加。
     */
    fun totalAppearances(items: List<PersonEntry>): Int {
        if (items.isEmpty()) return 0
        return items.filter { it.appearances >= 0 }.sumOf { it.appearances }
    }

    /** 两条条目合并的内部口径：别名去重保序，阵营按出场多者保留。 */
    private fun mergeTwo(left: PersonEntry, right: PersonEntry): PersonEntry {
        val mergedAppearances = left.appearances + right.appearances
        val mergedAliases = (left.aliases + right.aliases).distinct()
        val faction = if (left.appearances >= right.appearances) left.faction else right.faction
        return PersonEntry(
            id = left.id,
            name = left.name,
            aliases = mergedAliases,
            appearances = mergedAppearances,
            faction = faction,
        )
    }
}

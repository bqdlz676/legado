package io.legado.app.core.host.relicmerge

/**
 * 同名器物归并宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 归一化 = 异体字映射替换 → 剥离前后修饰语；归一后同名条目并为一组。
 * - 组内出处数累加；原始称谓去重后按首次出现顺序留存。
 * - 记录编号或称谓空白、出处数为负，判非法，落 [RelicmergeState.Failed]。
 * - 仅靠剥离修饰语才并到一组的，记入 [RelicmergeState.Degraded.modifierMerged]。
 */
sealed interface RelicmergeState {

    /** 正常出器物组，无修饰语勉强归并的组。 */
    data class Ready(
        val groups: List<MergedEntry>,
    ) : RelicmergeState

    /** 出器物组，但存在仅靠修饰语剥离才合并的组；[modifierMerged] 为这类组数。 */
    data class Degraded(
        val groups: List<MergedEntry>,
        val modifierMerged: Int,
    ) : RelicmergeState

    /** 待归并记录为空，链路正常但无对象。 */
    data object Empty : RelicmergeState

    /** 入参非法：携带可读原因，等待下一次归并恢复。 */
    data class Failed(
        val reason: String,
    ) : RelicmergeState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [RelicmergeState] 一一对应。 */
enum class RelicmergeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 归并宿主：一次 [merge] 调用迁移一次状态；统计只读累计，不参与归并判定。
 */
class RelicmergeHost {

    private var stats: RelicmergeStats = RelicmergeStats.Empty

    private var state: RelicmergeState = RelicmergeState.Empty

    /**
     * 归并 [records]。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun merge(records: List<MergeRecord>): RelicmergeState {
        stats = stats.bumpMerge()
        val invalid = records.firstOrNull {
            it.id.isBlank() || it.rawName.isBlank() || it.sourceCount < 0
        }
        if (invalid != null) {
            state = RelicmergeState.Failed("record id/rawName/sourceCount invalid")
            stats = stats.bumpMiss()
            return state
        }
        if (records.isEmpty()) {
            state = RelicmergeState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val groups = LinkedHashMap<String, MutableList<MergeRecord>>()
        for (record in records) {
            val key = normalize(record.rawName)
            groups.getOrPut(key) { mutableListOf() }.add(record)
        }
        val built = groups.map { (key, members) ->
            EntryWithMembers(buildEntry(key, members), members.map { it.rawName })
        }
        val entries = built.map { it.entry }
        val modifierMerged = built.count { it.members.size > 1 && hasModifierMerge(it.members) }
        state = if (modifierMerged == 0) {
            RelicmergeState.Ready(entries)
        } else {
            RelicmergeState.Degraded(entries, modifierMerged)
        }
        stats = stats.bumpHit(entries.size)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): RelicmergeState = state

    /** 当前宿主显式状态。 */
    fun stage(): RelicmergeStage = when (state) {
        is RelicmergeState.Ready -> RelicmergeStage.Ready
        is RelicmergeState.Degraded -> RelicmergeStage.Degraded
        is RelicmergeState.Empty -> RelicmergeState.Empty
        is RelicmergeState.Failed -> RelicmergeStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): RelicmergeStats = stats

    private fun buildEntry(key: String, members: List<MergeRecord>): MergedEntry {
        val distinctNames = members.map { it.rawName }.distinct()
        val total = members.sumOf { it.sourceCount }
        return MergedEntry(
            key = key,
            canonicalName = members.first().rawName,
            members = distinctNames,
            sourceCount = total,
        )
    }

    private fun hasModifierMerge(rawNames: List<String>): Boolean {
        val variantNorms = rawNames.map { variantOnly(it) }
        return variantNorms.distinct().size > 1
    }

    private fun normalize(raw: String): String {
        val variant = variantOnly(raw)
        return variant.trim { it in MODIFIER_CHARS }
    }

    private fun variantOnly(raw: String): String = raw.map { VARIANT_MAP[it] ?: it }.joinToString("")

    private data class EntryWithMembers(
        val entry: MergedEntry,
        val members: List<String>,
    )

    companion object {
        /** 异体字 → 规范字映射；条目只收常用器物异写。 */
        private val VARIANT_MAP = mapOf(
            '臺' to '台',
            '鉢' to '钵',
            '盃' to '杯',
            '璿' to '璇',
        )

        /** 前后可剥离的修饰语字表；只收新旧大小类描述前缀，材料字保留在名内。 */
        private val MODIFIER_CHARS = setOf(
            '古', '旧', '新', '大', '小', '素',
        )
    }
}

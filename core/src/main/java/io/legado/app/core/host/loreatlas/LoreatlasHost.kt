package io.legado.app.core.host.loreatlas

/**
 * 人物志索引宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 姓名与每个非空白字号各挂一条索引；词内先后按人物首次出现顺序保留。
 * - 同一词条下，朝代或出处不同即判为不同人，记一次重名碰撞；条目附 `朝代@出处` 消歧键。
 * - 同朝代同出处的重复记录视为同人，不另计碰撞。
 * - 编号 / 姓名 / 朝代 / 出处空白，判非法，落 [LoreatlasState.Failed]。
 * - 存在重名碰撞时落 [LoreatlasState.Degraded]。
 */
sealed interface LoreatlasState {

    /** 正常出条目，无重名碰撞。 */
    data class Ready(
        val entries: List<AtlasEntry>,
    ) : LoreatlasState

    /** 出条目，但存在重名碰撞词条；[collisions] 为这类词条数。 */
    data class Degraded(
        val entries: List<AtlasEntry>,
        val collisions: Int,
    ) : LoreatlasState

    /** 待索引人物为空，链路正常但无对象。 */
    data object Empty : LoreatlasState

    /** 入参非法：携带可读原因，等待下一次索引恢复。 */
    data class Failed(
        val reason: String,
    ) : LoreatlasState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [LoreatlasState] 一一对应。 */
enum class LoreatlasStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 索引宿主：一次 [index] 调用迁移一次状态；统计只读累计，不参与索引判定。
 */
class LoreatlasHost {

    private var stats: LoreatlasStats = LoreatlasStats.Empty

    private var state: LoreatlasState = LoreatlasState.Empty

    /**
     * 索引 [persons]。[nowMs] 为入参时刻，透传统计，不读系统钟。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun index(persons: List<AtlasPerson>, nowMs: Long): LoreatlasState {
        stats = stats.bumpProbe(nowMs)
        val invalid = persons.firstOrNull {
            it.id.isBlank() || it.name.isBlank() || it.dynasty.isBlank() || it.source.isBlank()
        }
        if (invalid != null) {
            state = LoreatlasState.Failed("person id/name/dynasty/source invalid")
            stats = stats.bumpMiss()
            return state
        }
        if (persons.isEmpty()) {
            state = LoreatlasState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val termMembers = LinkedHashMap<String, MutableList<AtlasPerson>>()
        for (person in persons) {
            termMembers.getOrPut(person.name) { mutableListOf() }.add(person)
            for (style in person.styleNames) {
                if (style.isBlank()) continue
                termMembers.getOrPut(style) { mutableListOf() }.add(person)
            }
        }
        val entries = mutableListOf<AtlasEntry>()
        var collisions = 0
        for ((term, members) in termMembers) {
            val distinctKeys = members.map { personKey(it) }.distinct()
            val colliding = distinctKeys.size > 1
            if (colliding) collisions += 1
            for (person in members) {
                val disambiguation = if (colliding) "${person.dynasty}@${person.source}" else ""
                entries += AtlasEntry(
                    lookupTerm = term,
                    personId = person.id,
                    name = person.name,
                    styleName = if (term == person.name) "" else term,
                    dynasty = person.dynasty,
                    source = person.source,
                    disambiguation = disambiguation,
                )
            }
        }
        state = if (collisions == 0) {
            LoreatlasState.Ready(entries)
        } else {
            LoreatlasState.Degraded(entries, collisions)
        }
        stats = stats.bumpHit(entries.size)
        if (collisions > 0) stats = stats.bumpCollision(collisions)
        return state
    }

    /** 当前状态只读副本。 */
    fun state(): LoreatlasState = state

    /** 当前宿主显式状态。 */
    fun stage(): LoreatlasStage = when (state) {
        is LoreatlasState.Ready -> LoreatlasStage.Ready
        is LoreatlasState.Degraded -> LoreatlasStage.Degraded
        is LoreatlasState.Empty -> LoreatlasStage.Empty
        is LoreatlasState.Failed -> LoreatlasStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): LoreatlasStats = stats

    private fun personKey(person: AtlasPerson): String =
        person.dynasty + KEY_SEPARATOR + person.source

    companion object {
        /** 同人键分隔符；朝代与出处均已在入参校验中非空，不会误拆。 */
        private const val KEY_SEPARATOR = "§"
    }
}

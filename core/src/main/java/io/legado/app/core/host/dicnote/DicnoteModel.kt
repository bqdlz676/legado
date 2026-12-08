package io.legado.app.core.host.dicnote

/**
 * 查词笔记归档模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：查过的词按书 / 章与时间归到条目；同书同章同词重复查词合并，次数累加，
 * 首见时刻保留、最近时刻刷新。时刻一律由外部 [nowMs] 注入，本包不读系统时钟。
 */

/**
 * 一条笔记条目。
 *
 * @property word 词面；归档去重按归一键（词面 + 书 + 章）判定。
 * @property bookId 所属书标识。
 * @property chapterId 所属章标识；全书归档可传空串。
 * @property firstSeenMs 首见时刻（毫秒，外部时钟注入）。
 * @property lastSeenMs 最近一次查词时刻（毫秒，外部时钟注入）。
 * @property count 累计查词次数；重复查词在此累加。
 */
data class NoteEntry(
    val word: String,
    val bookId: String,
    val chapterId: String,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val count: Int,
)

/**
 * 笔记归档事件回执集合（预留，尚未接线：当前 Host 经 archive/list 直接方法归档列举，未走本事件集合）。
 * 为什么动作与回执分开承载：Archive 描述入参、Listing 描述查询条件，链路两端各取所需不混读。
 */
sealed interface NoteEvent {

    /** 一次归档：词面 [word]、书 [bookId]、章 [chapterId]、时刻 [nowMs]。 */
    data class Archive(
        val word: String,
        val bookId: String,
        val chapterId: String,
        val nowMs: Long,
    ) : NoteEvent

    /** 一次列举：按书 [bookId] 过滤；[chapterId] 为 null 时不限章。 */
    data class Listing(
        val bookId: String,
        val chapterId: String?,
    ) : NoteEvent
}

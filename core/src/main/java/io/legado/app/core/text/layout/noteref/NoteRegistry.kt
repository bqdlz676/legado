package io.legado.app.core.text.layout.noteref

/**
 * 一条注号锚在正文侧的登记信息。
 *
 * @property noteId 注条目回查键，全书唯一；重复登记以首次为准。
 * @property chapterIndex 锚所在章序（0 起）。
 * @property anchorOrdinal 锚在本章正文中的出现次序（0 起），与注区录入序无关。
 * @property number 本次分配的注号；重复登记条目不覆盖首次号。
 * @property duplicated 本次返回是否为重复登记；表内留存条目标记恒为 false，
 *   重复发生次数走 [NoteRegistry.duplicatedCount]，避免把首次条目污染成重复件。
 */
data class NoteEntry(
    val noteId: String,
    val chapterIndex: Int,
    val anchorOrdinal: Int,
    val number: Int,
    val duplicated: Boolean,
)

/**
 * noteId → 正文锚登记表。
 *
 * 为什么按 noteId 去重：同一注被多处引用时，正文侧可能重复命中同一注条目，
 * 但编号与锚位置只认首次登记；重复件留痕进统计，供上层查解析重复投递。
 */
class NoteRegistry {

    private val entries = LinkedHashMap<String, NoteEntry>()

    /** 重复登记发生次数（含同一 noteId 的第二、三…次投递）。 */
    var duplicatedCount: Int = 0
        private set

    /**
     * 登记一条正文锚。
     *
     * @return 首次登记返回留存条目；重复登记返回首次条目的副本，[NoteEntry.duplicated] 为 true。
     */
    fun register(
        noteId: String,
        chapterIndex: Int,
        anchorOrdinal: Int,
        number: Int,
    ): NoteEntry {
        val existing = entries[noteId]
        if (existing != null) {
            duplicatedCount += 1
            return existing.copy(duplicated = true)
        }
        val entry = NoteEntry(
            noteId = noteId,
            chapterIndex = chapterIndex,
            anchorOrdinal = anchorOrdinal,
            number = number,
            duplicated = false,
        )
        entries[noteId] = entry
        return entry
    }

    /** 按 noteId 取留存条目；未登记返回 null，不抛。 */
    fun get(noteId: String): NoteEntry? = entries[noteId]

    /** 留存条目数（去重后的注数）。 */
    fun size(): Int = entries.size

    /** 留存条目快照，按首次登记次序；只读副本，改它不回写登记表。 */
    fun all(): List<NoteEntry> = entries.values.toList()
}

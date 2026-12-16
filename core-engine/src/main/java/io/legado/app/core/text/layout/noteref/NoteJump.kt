package io.legado.app.core.text.layout.noteref

/**
 * 注区一侧落点：点正文注号后跳到的注文位置。
 *
 * @property pageOrdinal 注区所在页序（全书连续页序）。
 * @property noteOrdinal 注条在本页注区内的次序（0 起）。
 */
data class NoteAnchor(val pageOrdinal: Int, val noteOrdinal: Int)

/**
 * 正文一侧落点：从注区返回正文原位的位置。
 *
 * @property pageOrdinal 正文锚所在页序（全书连续页序）。
 * @property lineOrdinal 锚所在正文行序（0 起，页内）。
 */
data class BodyAnchor(val pageOrdinal: Int, val lineOrdinal: Int)

/**
 * 正文 ↔ 注区双向定位。
 *
 * 两侧映射由排布层重排后注入（本层不做几何分页）；映射缺失时查询返回 null，
 * 不抛空指针、不臆造落点。计数器只在命中时累加，供统计跳转成功数。
 *
 * @param noteAreaIndex noteId → 注区落点映射。
 * @param bodyAnchorIndex noteId → 正文锚落点映射。
 */
class NoteJump(
    noteAreaIndex: Map<String, NoteAnchor>,
    bodyAnchorIndex: Map<String, BodyAnchor>,
) {
    private val noteAreaIndex: Map<String, NoteAnchor> = noteAreaIndex.toMap()
    private val bodyAnchorIndex: Map<String, BodyAnchor> = bodyAnchorIndex.toMap()

    /** 双向跳转累计成功次数（命中一次计一次）。 */
    var jumpSuccessCount: Int = 0
        private set

    /** 正文 → 注区成功次数。 */
    var noteJumpSuccessCount: Int = 0
        private set

    /** 注区 → 正文成功次数。 */
    var backJumpSuccessCount: Int = 0
        private set

    /** 取注区落点；未登记 noteId 返回 null。 */
    fun jumpToNote(noteId: String): NoteAnchor? =
        noteAreaIndex[noteId]?.also {
            noteJumpSuccessCount += 1
            jumpSuccessCount += 1
        }

    /** 取正文原位落点；未登记 noteId 返回 null。 */
    fun jumpBack(noteId: String): BodyAnchor? =
        bodyAnchorIndex[noteId]?.also {
            backJumpSuccessCount += 1
            jumpSuccessCount += 1
        }
}

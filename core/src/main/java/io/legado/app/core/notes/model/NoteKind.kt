package io.legado.app.core.notes.model

/**
 * 笔记四类：划线圈注、想法、疑问、考据。
 *
 * 〔为何收敛成枚举〕分组、计数、上色三处都要按类分流；散字符串标签会写错字，
 * 也无法在编译期兜住漏写的类别，故四类全部落进枚举。
 */
enum class NoteKind {

    /** 划线圈注：仅圈出原文片段，批注可空。 */
    MARK,

    /** 想法：阅读时随记的个人感想。 */
    THOUGHT,

    /** 疑问：待回查的存疑处。 */
    QUESTION,

    /** 考据：出典、校勘、书证类笔记。 */
    RESEARCH;

    companion object {
        /** 四类固定次序：分桶与计数按此序落位，不随入参次序漂移。 */
        val ORDERED: List<NoteKind> = NoteKind.entries.toList()
    }
}

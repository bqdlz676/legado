package io.legado.app.core.notes.model

/**
 * 墨色标识：只存调色板索引 0..[COUNT-1]，不存 ARGB 色值。
 *
 * 〔为何只存索引〕色值由上层主题在展示时注入；本层若把死色值落进笔记记录，
 * 换肤时旧色值会残留在历史笔记里，故记录层只留档位编号。
 *
 * @property index 墨色板档位；合法区间 0 起、共 [COUNT] 档。
 */
data class NoteColor(val index: Int) {

    /** 索引是否在墨色板内；越界索引不进正式展示，交由上层判废。 */
    val isValid: Boolean get() = index in 0 until COUNT

    companion object {
        /** 墨色板档位数：与四类笔记对应，但不强制一一绑定。 */
        const val COUNT: Int = 4

        /** 由入参构造；越界索引先钳到合法档，是否原本越界由 [NoteColor.isValid] 回查。 */
        fun of(index: Int): NoteColor = NoteColor(index.coerceIn(0, COUNT - 1))
    }
}

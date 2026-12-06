package io.legado.app.core.notes.ref

/**
 * 笔记到原文位置的稳定引用串：版本 + 章序 + 半开区间，可编码 / 回解析。
 *
 * 〔版本字段〕分章规则或区间口径将来可能调整；引用串带 [version]，旧版本引用
 * 由上层按版本分流重映射。本层只负责打包与解析，不做格式迁移。
 *
 * @property version 引用格式版本号；当前为 [CURRENT_VERSION]。
 * @property chapterIndex 章序（0 起）。
 * @property charStart 起始下标（含）。
 * @property charEnd 结束下标（不含）。
 */
data class NoteRef(
    val version: Int,
    val chapterIndex: Int,
    val charStart: Int,
    val charEnd: Int,
) {

    /** 编码后的稳定引用串；格式 `notes:v<version>:ch<chapter>:<start>-<end>`。 */
    fun encode(): String =
        "notes:v$version:ch$chapterIndex:${charStart}-$charEnd"

    companion object {

        /** 当前引用格式版本。 */
        const val CURRENT_VERSION: Int = 1

        private const val PREFIX: String = "notes:v"

        /** 便捷构造：落当前版本。 */
        fun of(chapterIndex: Int, charStart: Int, charEnd: Int): NoteRef =
            NoteRef(CURRENT_VERSION, chapterIndex, charStart, charEnd)

        /**
         * 回解析引用串；格式不符、段数不足、下标非数时返回 null，不抛异常。
         * 解析成功不代表区间合法，合法性交定位片段与自检层判定。
         */
        fun parse(ref: String): NoteRef? {
            if (!ref.startsWith(PREFIX)) return null
            val parts = ref.split(':')
            if (parts.size != 4) return null
            val version = parts[1].removePrefix("v").toIntOrNull() ?: return null
            val chapter = parts[2].removePrefix("ch").toIntOrNull() ?: return null
            val range = parts[3].split('-')
            if (range.size != 2) return null
            val start = range[0].toIntOrNull() ?: return null
            val end = range[1].toIntOrNull() ?: return null
            return NoteRef(version, chapter, start, end)
        }
    }
}

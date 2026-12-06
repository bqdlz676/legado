package io.legado.app.core.notes.tag.model

/**
 * 标签：显示名保留首见写法，归并键负责等同判定。
 *
 * 〔为何分两个名字〕同一标签可能被写成全角 / 半角、带空格、大小不一；展示要还回读者
 * 首见的原样，归并则必须先归一化再比，否则「楚辞」「楚 辞」「Ｃｈｕ」会被判成三个标签。
 *
 * @property displayName 展示用写法，去首尾空白后原样保留；内部空格不抹除。
 * @property mergeKey 归并键：去空白、不分大小写、全角归一为半角后比较。
 */
data class NoteTag(
    val displayName: String,
    val mergeKey: String,
) {

    /** 等同判定只看归并键，不看展示写法。 */
    fun sameAs(other: NoteTag): Boolean = mergeKey == other.mergeKey

    companion object {

        /** 单标签最长字数；超长由解析层截断并留痕。 */
        const val MAX_LENGTH: Int = 24

        /**
         * 归并键归一：全角 ASCII / 全角空格先折半角，再剔除一切空白，最后转小写。
         * 纯空白串归一后为空串，解析层据此剔除，不进集合。
         */
        fun normalize(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                val half = toHalfWidth(ch)
                if (!Character.isWhitespace(half)) sb.append(half)
            }
            return sb.toString().lowercase()
        }

        /** 全角 ASCII（U+FF01…U+FF5E）折半角；全角空格 U+3000 折普通空格；余者原样。 */
        private fun toHalfWidth(ch: Char): Char = when {
            ch.toInt() in 0xFF01..0xFF5E -> Char(ch.toInt() - 0xFEE0)
            ch == '　' -> ' '
            else -> ch
        }

        /** 便捷构造：展示名去首尾空白，归并键走 [normalize]。 */
        fun of(raw: String): NoteTag {
            val display = raw.trim()
            return NoteTag(displayName = display, mergeKey = normalize(display))
        }
    }
}

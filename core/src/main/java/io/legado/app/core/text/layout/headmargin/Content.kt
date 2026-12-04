package io.legado.app.core.text.layout.headmargin

/**
 * 单页书眉题名内容：按方位决定取哪几层题名，缺层在本件留痕，不向正文层猜补。
 *
 * 〔取文口径〕
 *  - [HeadSide.HEAD] 页眉：书名 + 卷名；卷名缺省只出书名，标 [volumeMissing]。
 *  - [HeadSide.FOOT] 页脚：卷名 + 章名；章名缺省只出卷名，标 [chapterMissing]。
 *  - 书名 / 卷名 / 章名三者全空：标 [empty]，文本恒为空串——不许把空串当成「已填好的
 *    题名」往下传。
 *
 * 〔同卷一致性〕题名是纯函数：同一份入参两次调用逐字相同。[volumeKey] 锁住「书名 + 卷名」，
 * 同一卷内翻页两次取文必须一致；若上层喂进来的同卷书眉文字漂移，归 [Stable] 告警，不在
 * 本件内互改。
 */
data class Content(
    /** 本页书眉方位。 */
    val side: HeadSide,
    /** 拼接后的题名文本；[empty] 时恒为空串。 */
    val text: String,
    /** 卷名缺省：页眉只出了书名（或页脚卷名本身就空）。 */
    val volumeMissing: Boolean,
    /** 章名缺省：页脚只出了卷名。 */
    val chapterMissing: Boolean,
    /** 三层题名全空：本页无题名可出。 */
    val empty: Boolean,
    /** 卷内一致性锁：书名 + 卷名归一后的键，供翻页比对同卷是否漂移。 */
    val volumeKey: String,
) {

    companion object {

        /** 题名段之间的分隔：全宽空格，传统版心题名两端留气口。 */
        private const val SEPARATOR = "　"

        /**
         * 裁出本页书眉题名。
         *
         * @param bookTitle 书名；入参先去空白再拼接。
         * @param volumeTitle 卷名；去空白为空标 [volumeMissing]。
         * @param chapterTitle 章名；去空白为空标 [chapterMissing]。
         * @param side 书眉方位：页眉取书名 + 卷名，页脚取卷名 + 章名。
         */
        fun content(
            bookTitle: String,
            volumeTitle: String,
            chapterTitle: String,
            side: HeadSide,
        ): Content {
            val book = bookTitle.trim()
            val volume = volumeTitle.trim()
            val chapter = chapterTitle.trim()

            val allBlank = book.isEmpty() && volume.isEmpty() && chapter.isEmpty()
            val volumeMissing = volume.isEmpty()
            val chapterMissing = chapter.isEmpty()

            val parts = when (side) {
                HeadSide.HEAD -> listOf(book, volume).filter { it.isNotEmpty() }
                HeadSide.FOOT -> listOf(volume, chapter).filter { it.isNotEmpty() }
            }
            val text = if (allBlank) "" else parts.joinToString(SEPARATOR)

            return Content(
                side = side,
                text = text,
                volumeMissing = volumeMissing,
                chapterMissing = chapterMissing,
                empty = allBlank,
                volumeKey = "$book|$volume",
            )
        }

        /** 两次取文是否落在同一卷（书名 + 卷名相同）。 */
        fun sameVolume(a: Content, b: Content): Boolean = a.volumeKey == b.volumeKey

        /**
         * 同卷一致性断言：同卷内两次题名必须逐字相同；跨卷不约束（换卷本就该换书眉）。
         * 返回 false 即同卷漂移，交上层告警，本层不改写任一侧文字。
         */
        fun consistent(a: Content, b: Content): Boolean =
            a.volumeKey != b.volumeKey || a.text == b.text
    }
}

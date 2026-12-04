package io.legado.app.core.text.layout.splitpoint

/**
 * 整书分卷的一章：序号与字数。
 *
 * 〔口径〕本件只是不可变纯数据，不读正文、不算切点；章序号 <0 判 [invalid] 并由切分层
 * 跳过；字数 <0 归 0 标 [clamped] 并标 [emptyChapter]——空章可以留在章表里，但字数
 * 权重为 0，不参与均分。
 *
 * @property chapterIndex 章序号；<0 判 [invalid]，切分层跳过。
 * @property charCount 章字数；<0 钳回 0，[clamped] 留痕。
 * @property invalid 入参非法（序号 <0 或字数 <0）。
 * @property clamped 字数由负值钳回 0。
 * @property emptyChapter 字数为 0（含钳回 0 与原本 0）；空章不参与均分权重。
 */
data class Chapter(
    val chapterIndex: Int,
    val charCount: Int,
    val invalid: Boolean,
    val clamped: Boolean,
    val emptyChapter: Boolean,
) {

    /** 序号 <0：整章退出切分，不进有效章表。 */
    val dropped: Boolean get() = chapterIndex < 0

    companion object {

        /**
         * 由申请值拼章：先判序号，再钳字数留痕。
         *
         * @param chapterIndex 章序号；<0 标 [invalid] 并置 [dropped]。
         * @param charCount 章字数；<0 钳回 0，标 [clamped] 与 [emptyChapter]。
         */
        fun of(chapterIndex: Int, charCount: Int): Chapter {
            val indexInvalid = chapterIndex < 0
            val countClamped = charCount < 0
            val normalized = if (countClamped) 0 else charCount
            return Chapter(
                chapterIndex = chapterIndex,
                charCount = normalized,
                invalid = indexInvalid || countClamped,
                clamped = countClamped,
                emptyChapter = normalized == 0,
            )
        }
    }
}

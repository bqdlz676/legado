package io.legado.app.core.text.layout.plateref

/**
 * 正文引用：正文章节内一段文字指向某张图版。
 *
 * 〔坐标口径〕章序 + 章内字偏移 + 区间字数，三者只定位正文落点；
 * 图版侧位置由 [Plate] 登记，本类不持有版面几何。
 *
 * @property plateId 指向的图版稳定键；空串判 [invalid]。
 * @property chapterIndex 章序号（0 起）；<0 判 [invalid]。
 * @property charOffset 章内字偏移（0 起）；<0 钳到 0 并标 [clamped]。
 * @property spanLen 引用区间字数（≥1）；≤0 回落 1，保证单字引用也能被点中。
 * @property clamped 字偏移因负值被钳到 0 过一次。
 */
data class Ref(
    val plateId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val spanLen: Int,
    val clamped: Boolean = false,
    val lengthInvalid: Boolean = false,
) {

    /** 空键、负章序、偏移被钳或字数非法：坐标不可信，仍留表内供上层提示，不静默丢。 */
    val invalid: Boolean
        get() = plateId.isEmpty() || chapterIndex < 0 || clamped || lengthInvalid

    companion object {

        /**
         * 归一化构造：负偏移钳 0 标 [clamped]；非正字数回落 1。
         *
         * 为什么字数兜底不丢：单字引用也要能被点中，长度坏了不代表这条引用不存在；
         * 偏移为负说明坐标来源越界，钳到章首并留标记，重排后由上层按稳定键重建。
         */
        fun parse(plateId: String, chapterIndex: Int, charOffset: Int, spanLen: Int): Ref {
            var offset = charOffset
            var clamped = false
            if (offset < 0) {
                offset = 0
                clamped = true
            }
            val lengthInvalid = spanLen <= 0
            val len = if (lengthInvalid) 1 else spanLen
            return Ref(plateId, chapterIndex, offset, len, clamped, lengthInvalid)
        }
    }
}

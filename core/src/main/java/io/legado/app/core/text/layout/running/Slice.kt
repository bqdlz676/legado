package io.legado.app.core.text.layout.running

/**
 * 页眉槽位：横排左右、竖排上下；[START] / [END] 是一对相对方位，具体指向随书写方向解析。
 */
enum class RunningSlot {
    START, END
}

/**
 * 页眉分区结果：书名与卷次在页眉两端的落槽、奇偶镜像留痕。
 *
 * 〔口径〕横排奇数页（右页）书名在左、卷次在右；偶数页（左页）两端互换，标 [mirrored]。
 * 竖排槽位语义转成上下：[RunningSlot.START] 为上、[RunningSlot.END] 为下，互换规则不变。
 * 本件只给槽位，不填文字、不算坐标。
 */
data class Slice(
    /** 书名落槽。 */
    val bookTitleSlot: RunningSlot,
    /** 卷次落槽。 */
    val volumeSlot: RunningSlot,
    /** 钳后页号（1 基）。 */
    val pageIndex: Int,
    /** 总页数。 */
    val totalPages: Int,
    /** 竖排标记：槽位按上下解析。 */
    val vertical: Boolean,
    /** 总页数非法（≤0），分区不可信。 */
    val invalid: Boolean,
    /** 页号越界，已钳到首末页。 */
    val clamped: Boolean,
    /** 偶数页：相对奇页基线两端互换。 */
    val mirrored: Boolean,
) {

    companion object {

        /**
         * 按页号给页眉两端分区。
         *
         * @param band 页带规格（取竖排标记）。
         * @param pageIndex 页号（1 基）；越界钳到首末页标 [Slice.clamped]。
         * @param totalPages 总页数；≤0 判 [Slice.invalid]。
         */
        fun slice(band: RunningBand, pageIndex: Int, totalPages: Int): Slice {
            if (totalPages <= 0) {
                return Slice(
                    bookTitleSlot = RunningSlot.START,
                    volumeSlot = RunningSlot.END,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    vertical = band.vertical,
                    invalid = true,
                    clamped = false,
                    mirrored = false,
                )
            }

            val clamped = pageIndex < 1 || pageIndex > totalPages
            val safeIndex = pageIndex.coerceIn(1, totalPages)
            val even = safeIndex % 2 == 0
            // 奇页基线：书名 START、卷次 END；偶页镜像互换。
            val book = if (even) RunningSlot.END else RunningSlot.START
            val volume = if (even) RunningSlot.START else RunningSlot.END

            return Slice(
                bookTitleSlot = book,
                volumeSlot = volume,
                pageIndex = safeIndex,
                totalPages = totalPages,
                vertical = band.vertical,
                invalid = false,
                clamped = clamped,
                mirrored = even,
            )
        }
    }
}

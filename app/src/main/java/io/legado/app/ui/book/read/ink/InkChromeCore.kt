package io.legado.app.ui.book.read.ink

/**
 * 页眉页脚四段装配纯逻辑（对账 H01 / H02 / H05）。
 *
 * 职责：把书名 / 章节名 / 页码 / 进度（含剩余时长）四段输入收口为可上屏的标签与空态裁决；
 * 窄槽取舍 / 截断位仍交既有 core `pageheader` / `pagefooter` Host（经
 * `PageHeaderBridge` / `PageFooterBridge` 接线），本件不抄第二份排版规则。
 *
 * 空态口径（与 core pagefooter 一致）：
 *  - 书名 / 章节名为纯空白 → 落空串，壳层槽位不占位；
 *  - 总页数 ≤ 0 或当前页 ≤ 0 → 页码落空串；
 *  - 剩余分钟 ≤ 0 → 剩余时长落空串；
 *  - 进度百分比永远有值（0..100 夹取）；章 / 页未就绪（总页 ≤ 0 或当前页 ≤ 0）时
 *    页脚整行按空态收口，不出孤立的 `0%` 进度段（口径对齐 core pagefooter 的 Empty 态）。
 *
 * 本件不持有 View / Context / 时钟，普通 JVM 单测可构造。
 */
object InkChromeCore {

    /** 页码标签：`x / y`（1 基）；总页 ≤ 0 或当前页 ≤ 0 落空串。 */
    fun pageLabel(currentPage1: Int, totalPages: Int): String {
        if (totalPages <= 0 || currentPage1 <= 0) return ""
        val current = currentPage1.coerceIn(1, totalPages)
        return "$current / $totalPages"
    }

    /**
     * 进度百分比标签：入参已是 [InkPageProgressCore.percent] 经 [InkProgressFormat.percentOf]
     * 收口后的 0..100 整数，这里只做边界夹取与模板包装，不再回走 Float（Int→Float→Int
     * 二次穿越会多出一条取整缝）；数值口径仍归 [InkProgressFormat]。
     */
    fun progressLabel(percent: Int): String = "${percent.coerceIn(0, 100)}%"

    /** 剩余时长标签：分钟 ≤ 0 落空串；出 `剩 N 分钟`。 */
    fun remainLabel(remainMinutes: Int): String {
        if (remainMinutes <= 0) return ""
        return "剩 ${remainMinutes} 分钟"
    }

    /** 槽位文本清洗：null / 纯空白 → 空串；否则去首尾空白。 */
    fun cleanSlot(raw: String?): String = raw?.trim().orEmpty()

    /**
     * 四段汇总；任一段空白由壳层槽位丢弃，不拼占位符、不留空格分隔残迹。
     */
    fun assemble(
        bookName: String?,
        chapterName: String?,
        currentPage1: Int,
        totalPages: Int,
        percent: Int,
        remainMinutes: Int,
    ): InkChromeSegments {
        val chapterReady = totalPages > 0 && currentPage1 > 0
        return InkChromeSegments(
            bookName = cleanSlot(bookName),
            chapterName = cleanSlot(chapterName),
            pageLabel = pageLabel(currentPage1, totalPages),
            progressLabel = progressLabel(percent),
            remainLabel = remainLabel(remainMinutes),
            chapterReady = chapterReady,
        )
    }
}

/**
 * 页眉页脚四段快照（不可变纯数据）。
 *
 * @property bookName 书名段（页眉左）；空白表示槽位可丢弃。
 * @property chapterName 章节名段（页眉中）；空白表示槽位可丢弃。
 * @property pageLabel 页码段（页脚左，`x / y`）；空串表示页未就绪。
 * @property progressLabel 进度段（页脚中，`nn%`）。
 * @property remainLabel 剩余时长段（页脚右）；空串表示无剩余估算。
 * @property chapterReady 章 / 页是否已就绪（总页 > 0 且当前页 > 0）；未就绪时页脚整行落空态。
 */
data class InkChromeSegments(
    val bookName: String = "",
    val chapterName: String = "",
    val pageLabel: String = "",
    val progressLabel: String = "",
    val remainLabel: String = "",
    val chapterReady: Boolean = false,
) {
    /** 页眉是否有任一可见段。 */
    val headerVisible: Boolean get() = bookName.isNotEmpty() || chapterName.isNotEmpty()

    /** 页脚是否有任一可见段；章未就绪时整行隐藏，不按孤立进度段判可见。 */
    val footerVisible: Boolean get() = chapterReady &&
        (pageLabel.isNotEmpty() || progressLabel.isNotEmpty() || remainLabel.isNotEmpty())
}

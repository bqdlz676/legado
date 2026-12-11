package io.legado.app.ui.book.read.ink

/**
 * 无障碍朗读文案（长计划 N-044）——纯字符串装配，不碰 Compose / View。
 *
 * 为什么单独抽：TalkBack 念出来的每一句都是「产品的声音」，且必须与视觉口径严格一致：
 *  - 页序对用户是 **1 起**（底部进度也写「3/12」），内部 0 起不得外泄；
 *  - 章名缺失时不许念「《null》第 1 页」，只能退化成「第 1 页，共 12 页」；
 *  - 总页数 0（空章 / 排版失败）不许念「共 0 页」，因为那不是「读到第 0 页」而是「这页没有内容」。
 *
 * 不写「向左 / 向右滑」这类方向口令：方向在不同形态与新手势下会变，
 * 念错一句比不念更糟——翻页手势的口令由壳层按当前形态给出，本件只负责页序与进度。
 */
object InkA11y {

    const val A11Y_RETRY = "重试载入这一章"

    /** 页签读法：`《章名》第 3 页，共 12 页`。 */
    fun pageDescription(chapterTitle: String?, pageIndex: Int, pageCount: Int): String {
        val count = pageCount.coerceAtLeast(0)
        val title = chapterTitle?.trim().orEmpty()
        if (count <= 0) {
            return if (title.isEmpty()) "这一章还没有内容" else "《$title》还没有内容"
        }
        val shownIndex = pageIndex.coerceIn(0, count - 1) + 1
        val body = "第 $shownIndex 页，共 $count 页"
        return if (title.isEmpty()) body else "《$title》$body"
    }

    /** 翻页后的短播报：只报页序，不重复章名（连翻时会吵）。 */
    fun announcePage(pageIndex: Int, pageCount: Int): String {
        val count = pageCount.coerceAtLeast(0)
        if (count <= 0) return "这一章还没有内容"
        return "第 ${pageIndex.coerceIn(0, count - 1) + 1} 页，共 $count 页"
    }

    /** 进度读法：`已读 42%`；入参按 0f..1f，越界与 NaN 夹取。 */
    fun progressDescription(progress: Float): String {
        val safe = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
        return "已读 ${(safe * 100).toInt()}%"
    }
}

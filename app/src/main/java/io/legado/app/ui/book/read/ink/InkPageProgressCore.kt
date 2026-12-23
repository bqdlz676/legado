package io.legado.app.ui.book.read.ink

/**
 * 章内页码 / 进度 / 剩余时长纯计算（对账 H03、H02 时长段）。
 *
 * 字数口径：复用既有 `TextPage.charSize`（页文本长度）求和得到剩余字数，
 * 不在本件新造字数统计函数；剩余时长按基线阅读速率折算，速率为壳层基线常量，
 * 偏好化速率接线留待后续批次（见阻塞清单2）。
 *
 * 本件不持有 View / 章模型，入参只收原始数值与字数清单，普通 JVM 单测可构造。
 */
object InkPageProgressCore {

    /** 中文阅读基线速率（字 / 分钟）；仅用于剩余时长估算，不写偏好。 */
    const val BASELINE_CHARS_PER_MIN = 400

    /**
     * 章内剩余字数：当前页（0 基）之后各页字数求和；当前页本身不计入剩余。
     * 页数清单为空 / 当前页越界 → 0。
     */
    fun remainingChars(pageCharSizes: List<Int>, currentIndex0: Int): Int {
        if (pageCharSizes.isEmpty()) return 0
        val start = (currentIndex0 + 1).coerceIn(0, pageCharSizes.size)
        return pageCharSizes.subList(start, pageCharSizes.size).sum()
    }

    /**
     * 剩余分钟：剩余字数 / 基线速率，向上取整；无剩余或速率非法 → 0。
     */
    fun remainMinutes(
        remainingChars: Int,
        charsPerMin: Int = BASELINE_CHARS_PER_MIN,
    ): Int {
        if (remainingChars <= 0 || charsPerMin <= 0) return 0
        return (remainingChars + charsPerMin - 1) / charsPerMin
    }

    /**
     * 章内进度百分比 0..100：
     *  - 无章（总页 0）→ 0；
     *  - 单页 → 100；
     *  - 多页按页序号 / (总页 - 1) 折算。
     *
     * 取整规则（NaN 兜底 / 越界夹取 / 四舍五入）收口 [InkProgressFormat.percentOf]，本件不再
     * 内联第二份 roundToInt，避免 Int 页序路径与 Float 进度路径各写一套口径而分叉。
     */
    fun percent(currentIndex0: Int, totalPages: Int): Int {
        if (totalPages <= 0) return 0
        if (totalPages == 1) return 100
        val frac = currentIndex0.toFloat() / (totalPages - 1)
        return InkProgressFormat.percentOf(frac)
    }

    /** 1 基页码；总页 ≤ 0 → 0；越界夹到 [1, totalPages]。 */
    fun pageNumber1(currentIndex0: Int, totalPages: Int): Int {
        if (totalPages <= 0) return 0
        return (currentIndex0 + 1).coerceIn(1, totalPages)
    }
}

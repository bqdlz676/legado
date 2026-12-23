package io.legado.app.core.shelf.spine.height

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * 书脊高度门面 · 页数 / 字数 → 对数压平脊高（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出脊高数值与档位；脊条绘制、地形隆起归 mound 包，纹理颗粒归 grain 包。
 *
 * 口径顺序：非法闸（页数 / 字数为负）→ 空书闸（blank 或等效体量 ≤ 0 给最小高）→
 * 等效页数折算（页数优先，缺省按字数折算）→ 对数压平 → 上下限钳制 → 分档。
 * 任一非法维度落 [SpineHeightResult.InsufficientData]，禁 `null` 兜底、禁静默降级。
 */
object SpineHeightCalculator {

    /**
     * 算单本书脊高。
     * @param book 输入快照。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun compute(book: SpineHeightBook): SpineHeightResult {
        // 非法闸：页数为负说明上层口径错乱；不按 0 页静默兜底，交回数据不足分支。
        if (book.pageCount < 0) {
            return SpineHeightResult.InsufficientData(
                "页数 ${book.pageCount}（负），体量口径非法；须上层回传非负页数",
            )
        }
        // 非法闸：字数为负同理；字数只作页数缺省口径，负值同样不可参与折算。
        if (book.charCount < 0) {
            return SpineHeightResult.InsufficientData(
                "字数 ${book.charCount}（负），体量口径非法；须上层回传非负字数",
            )
        }

        // 等效页数：页数 >0 优先；否则按字数 / 每页字数折算，不足一页按小数保留给对数曲线。
        val effectivePages = when {
            book.pageCount > 0 -> book.pageCount.toFloat()
            else -> book.charCount.toFloat() / SpineHeightConstants.CHARS_PER_PAGE.toFloat()
        }

        // 空书闸：blank 标记或等效体量 ≤0 都给最小脊高；空书不进对数推演，避免 ln(1+0) 压出零高。
        if (book.blank || effectivePages <= 0f) {
            return SpineHeightResult.Computed(
                SpineHeightValue(
                    id = book.id,
                    spineHeight = SpineHeightConstants.MIN_SPINE_HEIGHT,
                    effectivePages = 0f,
                    tier = SpineHeightTier.LOW,
                    blank = true,
                ),
            )
        }

        // 对数压平：ln(1+页数) / ln(1+基准页数) 得 0..1 满档比；对数收窄超长书的体量差，
        // 避免千页书相对百页书在脊高上被线性放大十几倍。
        val logInput = 1f + effectivePages
        val logReference = 1f + SpineHeightConstants.REFERENCE_PAGES
        val ratio = ln(logInput) / ln(logReference)
        // 钳制满档比：数值误差或基准口径漂移都不得让比超出 0..1。
        val clampedRatio = min(1f, max(0f, ratio))

        // 线性映射到脊高区间，再按上下限钳制一道；双钳制保证结果恒在闭区间内。
        val rawHeight = SpineHeightConstants.MIN_SPINE_HEIGHT +
            (SpineHeightConstants.MAX_SPINE_HEIGHT - SpineHeightConstants.MIN_SPINE_HEIGHT) * clampedRatio
        val spineHeight = min(SpineHeightConstants.MAX_SPINE_HEIGHT, max(SpineHeightConstants.MIN_SPINE_HEIGHT, rawHeight))

        // 分档：低档 / 中档 / 高档；档位只供视觉分组，不反写高度。
        val tier = when {
            spineHeight <= SpineHeightConstants.LOW_BOUND -> SpineHeightTier.LOW
            spineHeight > SpineHeightConstants.TALL_BOUND -> SpineHeightTier.TALL
            else -> SpineHeightTier.MID
        }

        return SpineHeightResult.Computed(
            SpineHeightValue(
                id = book.id,
                spineHeight = spineHeight,
                effectivePages = effectivePages,
                tier = tier,
                blank = false,
            ),
        )
    }

    /**
     * 批量逐本计算；输入列表本身不被改写（纯函数）。
     * @return 与输入等长的结果序列，次序保持；非法书逐条落数据不足，不整批丢弃。
     */
    fun computeAll(books: List<SpineHeightBook>): List<SpineHeightResult> =
        books.map { compute(it) }
}

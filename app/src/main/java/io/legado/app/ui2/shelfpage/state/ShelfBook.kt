package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一在构造入口 [invoke] 一次完成，不抛异常：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0；
 *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]，避免书脊渲染成一条线。
 *
 * 主构造器声明为 private：直接构造会绕过归一，对外只暴露 [invoke] 入口。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度 0f..1f。
 * @param unread 未读章数，负数收敛 0。
 * @param spineWidthDp 书脊宽度（dp 语义），下限 [MIN_SPINE_WIDTH_DP]。
 */
data class ShelfBook private constructor(
    val id: String,
    val title: String,
    val author: String,
    val coverSeed: Long,
    val progress: Float,
    val unread: Int,
    val spineWidthDp: Float,
) {

    companion object {
        /** 书脊宽度下限（dp）：低于这个值竖排书名不可读。 */
        const val MIN_SPINE_WIDTH_DP = 24f

        /**
         * 对外构造入口：先归一再生实例，调用点仍按命名参数传原始值。
         *
         * @param progress 原始进度，非有限值回落 0f，其余夹到 0f..1f。
         * @param unread 原始未读章数，负数收敛 0。
         * @param spineWidthDp 原始书脊宽度，不低于 [MIN_SPINE_WIDTH_DP]。
         */
        operator fun invoke(
            id: String,
            title: String,
            author: String,
            coverSeed: Long,
            progress: Float,
            unread: Int,
            spineWidthDp: Float,
        ): ShelfBook = ShelfBook(
            id = id,
            title = title,
            author = author,
            coverSeed = coverSeed,
            progress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f,
            unread = unread.coerceAtLeast(0),
            spineWidthDp = spineWidthDp.coerceAtLeast(MIN_SPINE_WIDTH_DP),
        )
    }
}

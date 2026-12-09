package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一收口在 [Companion.of] 工厂里完成，业务侧一律走 `of()`；主构造只接收已归一
 * 数据与反序列化结果，不在属性初始化时改写参数：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0；
 *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]，避免书脊渲染成一条线。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度 0f..1f（已归一）。
 * @param unread 未读章数（已收敛不为负）。
 * @param spineWidthDp 书脊宽度（dp 语义，已不低于下限）。
 */
data class ShelfBook(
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
         * 业务侧唯一入口：先把边界夹取归一，再构造 [ShelfBook]。
         *
         *  - [progress] 非有限值（NaN / 无穷）回落 0f，其余夹到 0f..1f；
         *  - [unread] 负数收敛为 0；
         *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]。
         */
        fun of(
            id: String,
            title: String,
            author: String,
            coverSeed: Long,
            progress: Float,
            unread: Int,
            spineWidthDp: Float,
        ): ShelfBook {
            val normalizedProgress = when {
                !progress.isFinite() -> 0f
                else -> progress.coerceIn(0f, 1f)
            }
            val normalizedUnread = unread.coerceAtLeast(0)
            val normalizedSpineWidth = spineWidthDp.coerceAtLeast(MIN_SPINE_WIDTH_DP)
            return ShelfBook(
                id = id,
                title = title,
                author = author,
                coverSeed = coverSeed,
                progress = normalizedProgress,
                unread = normalizedUnread,
                spineWidthDp = normalizedSpineWidth,
            )
        }
    }
}

package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一在类属性初始化时完成，不抛异常：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0；
 *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]，避免书脊渲染成一条线。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度 0f..1f。
 * @param unread 未读章数，负数收敛 0。
 * @param spineWidthDp 书脊宽度（dp 语义），下限 [MIN_SPINE_WIDTH_DP]。
 */
data class ShelfBook(
    val id: String,
    val title: String,
    val author: String,
    val coverSeed: Long,
    progress: Float,
    unread: Int,
    spineWidthDp: Float,
) {

    /** 阅读进度，0f..1f；NaN / 无穷回落 0f。 */
    val progress: Float = when {
        !progress.isFinite() -> 0f
        else -> progress.coerceIn(0f, 1f)
    }

    /** 未读章数，不为负。 */
    val unread: Int = unread.coerceAtLeast(0)

    /** 书脊宽度（dp），不低于下限。 */
    val spineWidthDp: Float = spineWidthDp.coerceAtLeast(MIN_SPINE_WIDTH_DP)

    companion object {
        /** 书脊宽度下限（dp）：低于这个值竖排书名不可读。 */
        const val MIN_SPINE_WIDTH_DP = 24f
    }
}

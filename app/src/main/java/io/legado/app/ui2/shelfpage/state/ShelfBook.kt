package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一在属性读取时完成，不抛异常：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0；
 *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]，避免书脊渲染成一条线。
 *
 * 注：书脊渲染宽度已改由 [ShelfSpineTokens.spineWidthDp] 按屏宽现算（0.28 屏宽 + 下限兜底），
 * 本字段仅为构造兼容保留，画面层不再读取它；后续清构造参数时一并移除。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度原始入参；对外读 [progress] 为归一后值。
 * @param unread 未读章数原始入参；对外读 [unread] 为收敛后值。
 * @param spineWidthDp 书脊宽度（dp 语义）原始入参；对外读 [spineWidthDp] 为取下限后值。
 */
data class ShelfBook private constructor(
    val id: String,
    val title: String,
    val author: String,
    val coverSeed: Long,
    private val rawProgress: Float,
    private val rawUnread: Int,
    private val rawSpineWidthDp: Float,
) {

    /** 阅读进度，0f..1f；NaN / 无穷回落 0f。 */
    val progress: Float get() = when {
        !rawProgress.isFinite() -> 0f
        else -> rawProgress.coerceIn(0f, 1f)
    }

    /** 未读章数，不为负。 */
    val unread: Int get() = rawUnread.coerceAtLeast(0)

    /** 书脊宽度（dp），不低于下限。 */
    val spineWidthDp: Float get() = rawSpineWidthDp.coerceAtLeast(MIN_SPINE_WIDTH_DP)

    companion object {
        /** 书脊宽度下限（dp）：转发 [ShelfSpineTokens.MIN_SPINE_WIDTH_DP]，不抄第二份字面量。 */
        const val MIN_SPINE_WIDTH_DP: Float = ShelfSpineTokens.MIN_SPINE_WIDTH_DP

        /** 公开构造入口：入参原样存档，归一在属性读取时完成；命名 / 位置参数与既有调用点兼容。 */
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
            rawProgress = progress,
            rawUnread = unread,
            rawSpineWidthDp = spineWidthDp,
        )
    }
}

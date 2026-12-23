package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一在属性读取时完成，不抛异常：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0。
 *
 * 书脊渲染宽度由 [ShelfSpineTokens.spineWidthDp] 按屏宽现算（0.28 屏宽 + 下限兜底），
 * 本快照不再携带脊宽字段，画面层也不读取第二份宽度值。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度原始入参；对外读 [progress] 为归一后值。
 * @param unread 未读章数原始入参；对外读 [unread] 为收敛后值。
 */
// 构造器对外可见：非公开主构造会经由生成的 copy() 暴露，触发告警；归一仍在属性读取时完成。
data class ShelfBook constructor(
    val id: String,
    val title: String,
    val author: String,
    val coverSeed: Long,
    private val rawProgress: Float,
    private val rawUnread: Int,
) {

    /** 阅读进度，0f..1f；NaN / 无穷回落 0f。 */
    val progress: Float get() = when {
        !rawProgress.isFinite() -> 0f
        else -> rawProgress.coerceIn(0f, 1f)
    }

    /** 未读章数，不为负。 */
    val unread: Int get() = rawUnread.coerceAtLeast(0)

    companion object {
        /** 公开构造入口：入参原样存档，归一在属性读取时完成；命名 / 位置参数与既有调用点兼容。 */
        operator fun invoke(
            id: String,
            title: String,
            author: String,
            coverSeed: Long,
            progress: Float,
            unread: Int,
        ): ShelfBook = ShelfBook(
            id = id,
            title = title,
            author = author,
            coverSeed = coverSeed,
            rawProgress = progress,
            rawUnread = unread,
        )
    }
}

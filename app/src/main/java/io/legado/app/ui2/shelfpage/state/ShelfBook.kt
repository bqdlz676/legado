package io.legado.app.ui2.shelfpage.state

/**
 * 书架单条书籍快照。纯数据、零 Compose 依赖，便于单测与序列化。
 *
 * 边界归一在类属性初始化时完成，不抛异常：
 *  - [progress] 夹到 0f..1f；非有限值（NaN / 无穷）回落 0f；
 *  - [unread] 负数收敛为 0；
 *  - [spineWidthDp] 不低于 [MIN_SPINE_WIDTH_DP]，避免书脊渲染成一条线。
 *
 * 实现口径：progress / unread / spineWidthDp 三个形参先收原始值，归一结果落在
 * 类体只读属性上；data class 主构造形参必须全部带 val/var，故这里用普通类并
 * 显式提供 [copy]（语义同 data class 生成副本，归一在新副本构造时再走一遍）。
 *
 * @param id 稳定书籍 id，选中态与开书事件都以它为准。
 * @param title 书名，竖排书脊逐字渲染。
 * @param author 作者，书脊副信息，后续详情层消费。
 * @param coverSeed 封面确定性噪声种子，禁 Random，保证同书同封面。
 * @param progress 阅读进度 0f..1f。
 * @param unread 未读章数，负数收敛 0。
 * @param spineWidthDp 书脊宽度（dp 语义），下限 [MIN_SPINE_WIDTH_DP]。
 */
class ShelfBook(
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

    /** 副本构造：参数缺省取当前归一后的值；传入的原始值在新对象上再走一次归一。 */
    fun copy(
        id: String = this.id,
        title: String = this.title,
        author: String = this.author,
        coverSeed: Long = this.coverSeed,
        progress: Float = this.progress,
        unread: Int = this.unread,
        spineWidthDp: Float = this.spineWidthDp,
    ): ShelfBook = ShelfBook(id, title, author, coverSeed, progress, unread, spineWidthDp)

    companion object {
        /** 书脊宽度下限（dp）：低于这个值竖排书名不可读。 */
        const val MIN_SPINE_WIDTH_DP = 24f
    }
}

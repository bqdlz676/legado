package io.legado.app.ui2.shelfpage.state

/**
 * 书脊分支四段链：生产者 → 持久化快照 → 渲染消费者 → 执行前校验。
 *
 *  - [RawSpineEntry]：生产者上游未归一的原始条目（数据库 / 书卷流映射进来的裸数据）；
 *  - [ShelfSpineValidator]：执行前准入校验，不合规条目不进快照，不抛异常；
 *  - [ShelfSpineShelf]：持久化快照，归一后不可变列表，视图只读；
 *  - [ShelfSpineProducer]：生产者，原始条目经校验准入后映射成 [ShelfBook] 快照。
 *
 * 边界兜底：空输入 / 全不合规输入产出空快照，空快照在渲染层不画任何书脊、不吞槽位。
 */

/** 书脊条目原始入参（生产者上游；未做进度 / 宽度归一，归一在 [ShelfBook] 属性读取时完成）。 */
data class RawSpineEntry(
    val id: String,
    val title: String,
    val author: String,
    val coverSeed: Long,
    val progress: Float,
    val unread: Int,
    val spineWidthDp: Float,
)

/**
 * 执行前校验（纯 JVM，不依赖 Compose）。
 *
 * 准入口径：id 非空、书名非空、进度为有限值；宽度下限由 [ShelfBook.spineWidthDp] 读取时兜底。
 * 校验只返回布尔，不落库、不改状态；剔除动作由生产者完成。
 */
object ShelfSpineValidator {

    /** 原始条目准入：id / 书名非空白，进度有限。 */
    fun rawWellFormed(raw: RawSpineEntry): Boolean =
        raw.id.isNotBlank() &&
            raw.title.isNotBlank() &&
            raw.progress.isFinite()

    /** 归一后快照条目复检：书名非空、进度有限、脊宽不低于下限。 */
    fun isWellFormed(book: ShelfBook): Boolean =
        book.id.isNotBlank() &&
            book.title.isNotBlank() &&
            book.progress.isFinite() &&
            book.spineWidthDp >= ShelfBook.MIN_SPINE_WIDTH_DP
}

/**
 * 持久化快照：生产者归一后的不可变书脊列表。
 *
 * 视图（消费者）只读 [books]，不直接改内部表；空快照 [isEmpty] 为 true，渲染层据此不落书脊。
 */
data class ShelfSpineShelf(val books: List<ShelfBook>) {

    /** 快照是否为空：空快照不产出任何书脊槽位。 */
    val isEmpty: Boolean get() = books.isEmpty()

    companion object {
        /** 空快照：避免「跑过一趟但无收口」的歧义。 */
        val Empty: ShelfSpineShelf = ShelfSpineShelf(emptyList())
    }
}

/**
 * 生产者：原始条目 → 校验准入 → 归一快照（四段链第一段）。
 *
 * 流程：先按 [ShelfSpineValidator.rawWellFormed] 过滤不合规入参，映射为 [ShelfBook]
 * （进度 / 未读 / 脊宽归一在 ShelfBook 属性读取时完成），再复检 [ShelfSpineValidator.isWellFormed]
 * 兜底。原列表不改；返回新快照。
 */
object ShelfSpineProducer {

    /** 把一批原始条目归一为书脊快照；空表 / 全不合规返回 [ShelfSpineShelf.Empty]。 */
    fun produce(raw: List<RawSpineEntry>): ShelfSpineShelf {
        if (raw.isEmpty()) return ShelfSpineShelf.Empty
        val books = raw
            .filter(ShelfSpineValidator::rawWellFormed)
            .map { r ->
                ShelfBook(
                    id = r.id.trim(),
                    title = r.title.trim(),
                    author = r.author.trim(),
                    coverSeed = r.coverSeed,
                    progress = r.progress,
                    unread = r.unread,
                    spineWidthDp = r.spineWidthDp,
                )
            }
            .filter(ShelfSpineValidator::isWellFormed)
        return ShelfSpineShelf(books)
    }

    /**
     * 宿主接线段唯一入口：原始条目 → 校验 / 归一快照 → [ShelfUiState.Content]。
     * 视图只读本态；空快照即空 Content，渲染层不补占位书脊、不吞槽位。
     */
    fun toUiState(
        raw: List<RawSpineEntry>,
        selectedId: String? = null,
    ): ShelfUiState.Content = ShelfUiState.fromSpine(produce(raw), selectedId)
}

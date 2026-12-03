package io.legado.app.core.lexicon.skeleton

/**
 * 目录树卷节点：卷次号 + 卷篇名 + 行号区间 + 字符数，供上层目录渲染。
 *
 * @property volumeNo 卷次号。
 * @property title 卷 / 篇 / 回名。
 * @property startLine 区间起始行（含）。
 * @property endLine 区间结束行（含）。
 * @property charCount 字符数，仅供展示与对账。
 */
data class VolumeNode(
    val volumeNo: String,
    val title: String,
    val startLine: Int,
    val endLine: Int,
    val charCount: Int,
)

/**
 * 目录树书节点：入账书带卷列表；未入账书 [entered] = false，[volumes] 为空表。
 *
 * 为什么未入账也出节点而不是整书省略：上层目录要区分「有书但骨架未入账」与「书不存在」，
 * 前者必须渲染「未入账」态；若直接返空数组，上层会把未入账误当空目录或漏书。
 */
data class BookTreeNode(
    val book: String,
    val entered: Boolean,
    val volumes: List<VolumeNode>,
) {
    /** 展示状态：已入账 / 未入账；未入账态由本标记驱动，不靠 volumes 是否为空反推。 */
    val status: String get() = if (entered) ENTERED else NOT_ENTERED

    companion object {
        /** 未入账标记：骨架表与缺口表都未收录，或仅缺口在册而无正向卷表。 */
        const val NOT_ENTERED = "未入账"
        const val ENTERED = "已入账"

        /** 未入账占位节点：volumes 空表，状态标记 [NOT_ENTERED]。 */
        fun notEntered(book: String): BookTreeNode =
            BookTreeNode(book, entered = false, volumes = emptyList())
    }
}

/**
 * 目录树装配：骨架表 ∪ 缺口表的书名并集；骨架在册的书出卷列表，其余出未入账节点。
 *
 * 为什么吃两张表而不是只吃骨架：缺口在册但骨架未入账的书（如残本 / 待补录）必须进目录树，
 * 标未入账而不是消失；并集口径保证上层目录不漏书。
 */
class SkeletonTree private constructor(
    private val skeleton: SkeletonIndex,
    private val gaps: GapIndex,
) {
    /** 全量目录树：书名按骨架在册顺序在前、仅缺口在册的书附后。 */
    fun tree(): List<BookTreeNode> {
        val out = ArrayList<BookTreeNode>()
        val seen = LinkedHashSet<String>()
        skeleton.books().forEach { book ->
            seen.add(book)
            out.add(nodeOf(book))
        }
        gaps.books().forEach { book ->
            if (seen.add(book)) out.add(BookTreeNode.notEntered(book))
        }
        return out
    }

    /** 单书节点；未入账返占位节点，不返 null。 */
    fun book(book: String): BookTreeNode =
        if (skeleton.books().contains(book)) nodeOf(book) else BookTreeNode.notEntered(book)

    private fun nodeOf(book: String): BookTreeNode {
        val nodes = skeleton.volumesOf(book).map { row ->
            VolumeNode(
                volumeNo = row.volumeNo,
                title = row.volumeTitle,
                startLine = row.startLine,
                endLine = row.endLine,
                charCount = row.charCount,
            )
        }
        return BookTreeNode(book, entered = true, volumes = nodes)
    }

    companion object {
        fun build(skeleton: SkeletonIndex, gaps: GapIndex): SkeletonTree =
            SkeletonTree(skeleton, gaps)
    }
}

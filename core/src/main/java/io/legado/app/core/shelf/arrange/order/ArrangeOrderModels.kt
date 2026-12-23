package io.legado.app.core.shelf.arrange.order

/**
 * 书架排序 · 结果模型（不可变纯数据）。
 *
 * 为什么结果带 rank 与缺失标记：排序不仅是新序列，还须让上层知道每条是否缺主键字段、
 * 沉底条目有多少；纯序列回传会把「沉底」伪装成「自然排在末尾」。
 */

/** 排序四档：最近阅读 / 书名 / 作者 / 手动序；与外层分组、分组归并口径互不引用。 */
enum class ArrangeOrderKey {
    /** 最近阅读：lastReadAt 降序，越新越靠前；缺失沉底。 */
    RECENT_READ,

    /** 书名：标题字典序升序；空白标题沉底。 */
    TITLE,

    /** 作者：作者字典序升序；空白作者沉底。 */
    AUTHOR,

    /** 手动序：manualOrder 升序；未排手动序者沉底。 */
    MANUAL,
}

/**
 * 排序后单条结果（不可变）。
 * @param book 回传输入快照，便于接线层核对。
 * @param rank 零基位次；按输出序列先后编号。
 * @param missingPrimary 主键字段是否缺失；`true` 表示本条走沉底分支。
 */
data class ArrangeOrderEntry(
    val book: ArrangeOrderBook,
    val rank: Int,
    val missingPrimary: Boolean,
)

/**
 * 排序总结果（不可变）。
 * @param ordered 排序后条目，沉底条目也在序列内，不丢弃。
 * @param missingCount 主键缺失条目数；与 [ArrangeOrderEntry.missingPrimary] 计数一致。
 */
data class ArrangeOrderReport(
    val ordered: List<ArrangeOrderEntry>,
    val missingCount: Int,
)

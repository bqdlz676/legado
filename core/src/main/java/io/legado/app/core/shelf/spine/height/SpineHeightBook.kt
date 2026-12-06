package io.legado.app.core.shelf.spine.height

/**
 * 书脊高度输入快照（不可变纯数据；core 侧不持有 Room 实体，接入层负责实体换算）。
 *
 * @param id 稳定标识；仅用于结果回传核对，不参与高度计算。
 * @param pageCount 页数；>0 时优先采用；≤0 回落 [charCount] 折算；负数属非法输入。
 * @param charCount 字数；页数缺失时按 [SpineHeightConstants.CHARS_PER_PAGE] 折算等效页数；负数属非法输入。
 * @param blank 是否空书（null / 空正文标记）；true 时直接给最小脊高，不再走体量推演。
 */
data class SpineHeightBook(
    val id: String,
    val pageCount: Int,
    val charCount: Long,
    val blank: Boolean,
)

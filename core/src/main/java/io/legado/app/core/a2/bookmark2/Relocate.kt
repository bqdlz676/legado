package io.legado.app.core.a2.bookmark2

import kotlin.math.abs

/**
 * 书签标记：原文变动前记录的定位信息。
 *
 * @param id 书签标识；重定位结果回写时按 id 对账
 * @param oldOffset 变动前记录的偏移；重定位失败时保留此值
 * @param context 书签前后截取的上下文片段；重定位的唯一锚点
 */
data class BookmarkMark(
    val id: String,
    val oldOffset: Int,
    val context: String,
)

/**
 * 重定位后的书签。
 *
 * @param id 书签标识
 * @param oldOffset 变动前偏移，留痕对账用
 * @param newOffset 重定位后偏移；ambiguous / lost 时保留旧偏移
 * @param ambiguous 上下文在新文本中命中多处；取离旧偏移最近的一处
 * @param lost 上下文零命中；保留旧值，等用户下次阅读时人工校正
 */
data class RelocatedMark(
    val id: String,
    val oldOffset: Int,
    val newOffset: Int,
    val ambiguous: Boolean,
    val lost: Boolean,
)

/**
 * 书签重定位：原文变动后按上下文片段在新文本里找回位置。
 *
 * 为什么锚定上下文片段而不是偏移：正文改版后整段文字会平移、增删，旧偏移
 * 直接套用必错位；前后若干字的片段是跨版本相对稳定的语义锚点，先找片段
 * 落点，再据此修正偏移。
 */
object Relocate {

    /**
     * 批量重定位。
     *
     * @param marks 待重定位书签序列
     * @param text 变动后的新全文
     */
    fun relocate(marks: List<BookmarkMark>, text: String): List<RelocatedMark> {
        return marks.map { mark ->
            val occurrences = findAll(text, mark.context)
            when {
                mark.context.isBlank() -> RelocatedMark(
                    id = mark.id,
                    oldOffset = mark.oldOffset,
                    newOffset = mark.oldOffset,
                    ambiguous = false,
                    lost = true,
                )

                occurrences.isEmpty() -> RelocatedMark(
                    id = mark.id,
                    oldOffset = mark.oldOffset,
                    newOffset = mark.oldOffset,
                    ambiguous = false,
                    lost = true,
                )

                occurrences.size == 1 -> RelocatedMark(
                    id = mark.id,
                    oldOffset = mark.oldOffset,
                    newOffset = occurrences[0],
                    ambiguous = false,
                    lost = false,
                )

                else -> {
                    // 多处命中取离旧偏移最近的一处；并列时取靠前落点，避免来回抖动。
                    val nearest = occurrences.minByOrNull { offset ->
                        abs(offset - mark.oldOffset)
                    }!!
                    RelocatedMark(
                        id = mark.id,
                        oldOffset = mark.oldOffset,
                        newOffset = nearest,
                        ambiguous = true,
                        lost = false,
                    )
                }
            }
        }
    }

    /** 列出片段在全文中的全部落点；允许重叠命中，重复出现的片段都要列出供歧义判断。 */
    private fun findAll(text: String, needle: String): List<Int> {
        if (needle.isEmpty()) return emptyList()
        val result = mutableListOf<Int>()
        var from = 0
        while (true) {
            val hit = text.indexOf(needle, from)
            if (hit < 0) break
            result.add(hit)
            from = hit + 1
        }
        return result
    }
}

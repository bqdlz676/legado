package io.legado.app.core.reading.session

import io.legado.app.core.reading.model.ChapterRef

/**
 * 章表只读索引：按全书字符偏移定位章节，供会话推进 / 进度换算复用。
 *
 * 章表约定按 [ChapterRef.startOffset] 升序排列；构造时复制一份冻结，外部改不动内部表。
 * 定位走二分查找，章数上千也不线性扫；查不到（书首之前 / 书末之后 / 空表）返 null，
 * 由调用方决定贴首章还是贴末章，索引层不就近折位。
 *
 * @param source 有序章表；空表为合法态，所有查询返空 / 0
 */
class ChapterIndex(source: List<ChapterRef>) {

    val chapters: List<ChapterRef> = source.toList()

    /** 全书总字数 = 各章长度之和；空表为 0。 */
    val totalChars: Int
        get() = chapters.sumOf { it.length }

    /** 按下标取章；越界返 null，不抛异常。 */
    fun chapterAt(index: Int): ChapterRef? = chapters.getOrNull(index)

    /**
     * 按全书字符偏移二分查章：命中半开区间 `[startOffset, endOffset)` 的章。
     *
     * 二分口径：偏移小于中点章起点 → 搜左半；不小于中点章终点 → 搜右半；否则命中。
     * 偏移在书首之前或书末之后返 null。
     */
    fun chapterOf(charOffset: Int): ChapterRef? {
        if (chapters.isEmpty()) return null
        var lo = 0
        var hi = chapters.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val ref = chapters[mid]
            when {
                charOffset < ref.startOffset -> hi = mid - 1
                charOffset >= ref.endOffset -> lo = mid + 1
                else -> return ref
            }
        }
        return null
    }

    /**
     * 全书进度百分比：`(章起点 + 章内偏移) / 总字数`，`0f..1f`。
     *
     * 章号越界返 0f；章内偏移先夹到 `[0, 章长]`；总字数为 0 记 0f，不除零。
     * 进度只作展示，恢复位置仍以章号 + 偏移为准。
     */
    fun globalPercent(chapterIndex: Int, charOffset: Int): Float {
        val ref = chapters.getOrNull(chapterIndex) ?: return 0f
        val total = totalChars
        if (total <= 0) return 0f
        val offset = charOffset.coerceIn(0, ref.length)
        return (ref.startOffset + offset).toFloat() / total
    }
}

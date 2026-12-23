package io.legado.app.core.sessionrestore.restore

import io.legado.app.core.sessionrestore.state.ReadingSession

// 恢复计划：把原始快照解析成可渲染的落点；章节缺失回退到最近存在章，偏移越界夹到章末
object RestorePlanner {

    private const val REASON_OK = "OK"
    private const val REASON_CHAPTER_MISSING = "CHAPTER_MISSING"
    private const val REASON_OFFSET_CLAMPED = "OFFSET_CLAMPED"

    // chapterSizes: 存在章节的下标到章字数映射；maxChapter 为章节上界，越界与否交由 RestoreGuard 复核
    fun plan(s: ReadingSession, chapterSizes: Map<Int, Int>, maxChapter: Int): RestoreTarget {
        val chapterMissing = !chapterSizes.containsKey(s.chapterIndex)
        // 章节回退：取不超过原值的最近存在章；无任何候选取第 0 章，保证落点始终有值
        val chapter = if (!chapterMissing) {
            s.chapterIndex
        } else {
            val lower = chapterSizes.keys.filter { it <= s.chapterIndex }.maxOrNull()
            lower ?: 0
        }
        // 偏移夹取：超过本章字数时回退到章末；章长缺失按 0 字处理
        val size = chapterSizes[chapter] ?: 0
        val clamped = s.offsetInChapter > size
        val offset = if (clamped) size else s.offsetInChapter
        // 原因优先级：章节缺失属结构性调整，优先于偏移夹取；两者都未发生才为 OK
        val reason = when {
            chapterMissing -> REASON_CHAPTER_MISSING
            clamped -> REASON_OFFSET_CLAMPED
            else -> REASON_OK
        }
        return RestoreTarget(chapter, offset, reason)
    }
}

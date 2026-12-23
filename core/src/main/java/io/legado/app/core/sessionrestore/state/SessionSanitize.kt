package io.legado.app.core.sessionrestore.state

// 清洗兜底：把越界的章节/偏移/页码归零，空设备标签补 unknown，确保进入恢复流程的快照结构合法
object SessionSanitize {

    // 负下标/负偏移/负页码一律夹回 0；设备标签空串兜底 unknown；其余字段原样保留
    fun sanitize(s: ReadingSession): ReadingSession {
        val chapter = if (s.chapterIndex < 0) 0 else s.chapterIndex
        val offset = if (s.offsetInChapter < 0) 0 else s.offsetInChapter
        val page = if (s.pageIndex < 0) 0 else s.pageIndex
        val dev = if (s.deviceTag.isEmpty()) "unknown" else s.deviceTag
        return ReadingSession(s.bookId, chapter, offset, page, s.updatedAtMs, dev)
    }
}

package io.legado.app.core.sessionrestore.conflict

// 冲突报告：把冲突记录转成固定句式的人类可读字符串，便于日志记录与弹窗展示
object ConflictReport {

    // 只引用胜出方的 bookId/章节/偏移与原因，句式固定：胜 bookId 第n章 偏移m (REASON)
    fun describe(c: SessionConflict): String {
        return "胜 ${c.winner.bookId} 第${c.winner.chapterIndex}章 偏移${c.winner.offsetInChapter} (${c.reason})"
    }
}

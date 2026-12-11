package io.legado.app.core.sessionrestore.restore

// 恢复守卫：落点章节必须在 [0, maxChapter]、偏移非负，否则判无效交回兜底流程，杜绝越界翻页
object RestoreGuard {

    // 校验章节上下界与偏移非负；maxChapter 为上层给定的章节总数上界
    fun valid(t: RestoreTarget, maxChapter: Int): Boolean {
        if (t.chapterIndex < 0) return false
        if (t.chapterIndex > maxChapter) return false
        if (t.offsetInChapter < 0) return false
        return true
    }
}

package io.legado.app.core.sessionrestore.restore

// 恢复落点：解析后的章节、偏移与判定原因，供上层翻页定位与结果埋点使用
// reason 取值：OK / CHAPTER_MISSING / OFFSET_CLAMPED / FRESH（FRESH 来自兜底流程）
data class RestoreTarget(
    val chapterIndex: Int,    // 解析后可恢复的章节下标，0 起
    val offsetInChapter: Int, // 解析后夹取过的章内偏移，非负
    val reason: String         // 判定原因三态加兜底态，便于上层区分恢复路径
)

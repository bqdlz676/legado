package io.legado.app.core.reading.model

/**
 * 书签快照：挂在「章号 + 章内偏移」上的一条笔记。
 *
 * 时间口径：[createdAt] 一律由上层入参（`nowMs: Long`）传入，本层不读系统钟、不引
 * 时钟库。纯 JVM 内核要可离线、可重放、可在测试里固定时间断言；一旦内部 `System`
 * 取钟，时长统计与导出排序就无法复现，故时间字段只进不出。
 *
 * @param id 书签唯一标识；去重 / 删除以此为准
 * @param chapterIndex 所在章号
 * @param charOffset 章内字符偏移
 * @param note 笔记原文，允许空串
 * @param createdAt 创建时间戳（毫秒），由入参传入，本层不解释其时钟来源
 */
data class ReadingBookmark(
    val id: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val note: String,
    val createdAt: Long,
)

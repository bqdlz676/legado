package io.legado.app.core.reading.mark

/**
 * 阅读标记：挂在「章号 + 章内偏移」上的一条标记（书签 / 划线定位点）；不可变纯数据。
 *
 * 时间口径：[atMs] 一律由上层入参（`nowMs: Long`）传入，本层不读系统钟、不引时钟库；
 * 纯 JVM 内核要可离线、可重放、可在测试里固定时间断言。
 *
 * @param id 标记唯一标识；去重 / 删除以此为准，不允许空白
 * @param chapterIndex 所在章号，合法区间 [0, chapterCount)
 * @param charOffset 章内字符偏移，非负
 * @param label 标记标签原文，允许空串
 * @param atMs 落库时刻（毫秒），由入参传入，本层不解释其时钟来源
 */
data class ReadingMark(
    val id: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val label: String,
    val atMs: Long,
)

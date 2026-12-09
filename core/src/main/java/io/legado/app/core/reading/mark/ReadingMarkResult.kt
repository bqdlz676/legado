package io.legado.app.core.reading.mark

/**
 * 阅读标记归一化结果（sealed）：正常态给出可落库的标记记录；边界态带非空 [reason]，
 * 身份缺失、章号越界、偏移为负、目录为空均显式分流，不产生脏标记。
 *
 * 为什么归 core：标记归一化是对照章节边界后的纯校验与裁剪，不碰视图、不读时钟；
 * 时间戳由 [atMs] 入参传入，本层不解释时钟来源。
 */
sealed class ReadingMarkResult {

    /** 归一化成功：[mark] 为通过校验的标记记录，[atMs] 回传入参时刻。 */
    data class Normalized(val mark: ReadingMark, val atMs: Long) : ReadingMarkResult()

    /** 标记身份缺失：id 为空或全空白，[reason] 说明无法定位该标记。 */
    data class MarkEmpty(val reason: String) : ReadingMarkResult()

    /** 章号越界：chapterIndex 不在 [0, chapterCount) 内，[reason] 对照章号与目录规模。 */
    data class ChapterOutOfRange(val reason: String) : ReadingMarkResult()

    /** 偏移非法：charOffset 为负，[reason] 带传入取值。 */
    data class OffsetInvalid(val reason: String) : ReadingMarkResult()

    /** 目录为空：chapterCount 不大于 0，无法定位章节，[reason] 说明目录规模。 */
    data class CatalogInvalid(val reason: String) : ReadingMarkResult()
}

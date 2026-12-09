package io.legado.app.core.reading.mark

/**
 * 纯函数阅读标记归一化器（纯 JVM）：对照章节边界校验并归一一条标记。
 *
 * 为什么归 core：给定标记与目录规模后的校验裁剪是确定性规则，同输入两次调用逐字一致；
 * 不读系统钟、不触 IO，时间戳由 [atMs] 入参传入，便于离线重放与固定时间断言。
 */
object ReadingMarkNormalizer {

    /**
     * 归一化入口：校验身份、目录规模、章号区间与偏移符号，通过后原样保留记录。
     * 适用条件：[chapterCount] 为正整数；标记 id 非空白；章号落在目录内；偏移非负。
     *
     * @param mark 待归一标记
     * @param chapterCount 当前目录章节总数，必须大于 0
     * @param atMs 当前时刻（毫秒），由上层入参传入，本层不取系统钟
     */
    fun normalize(mark: ReadingMark, chapterCount: Int, atMs: Long): ReadingMarkResult {
        if (mark.id.isBlank()) {
            return ReadingMarkResult.MarkEmpty("标记 id 为空或全空白，无法定位该标记")
        }
        if (chapterCount <= 0) {
            return ReadingMarkResult.CatalogInvalid("目录章节总数必须为正整数，当前 $chapterCount")
        }
        if (mark.chapterIndex < 0 || mark.chapterIndex >= chapterCount) {
            return ReadingMarkResult.ChapterOutOfRange(
                "章号 ${mark.chapterIndex} 越界，目录区间 [0, $chapterCount)",
            )
        }
        if (mark.charOffset < 0) {
            return ReadingMarkResult.OffsetInvalid("章内偏移不能为负，当前 ${mark.charOffset}")
        }
        return ReadingMarkResult.Normalized(mark, atMs)
    }
}

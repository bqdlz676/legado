package io.legado.app.ui2.detail.state

/**
 * 阅读状态：未读 / 在读 / 已读完。
 * 纯枚举，零 Compose 依赖，文案由 [readStatusLabel] 统一映射，避免 UI 层散落 if-else。
 */
enum class ReadStatus { Unread, Reading, Finished }

/**
 * 书籍详情的展示模型：名字、作者、封面地址、简介、标签、字数、章节数、最近读到的章节、阅读状态。
 *
 * @param coverUrl 封面远程地址；为空串或 null 时封面层走素绢占位块，不抛图加载错误。
 * @param tags 标签列表；允许为空列表，标签层画空行兜底而不留空白区。
 * @param chapterCount 总章数；≤0 时进度归 0，不做除零。
 * @param lastReadChapter 最近读到的章节序号；越界值在 [progressPercent] 内夹取。
 */
data class BookDetail(
    val name: String,
    val author: String,
    val coverUrl: String?,
    val intro: String,
    val tags: List<String>,
    val wordCount: Long,
    val chapterCount: Int,
    val lastReadChapter: Int,
    val status: ReadStatus,
) {

    /**
     * 阅读进度 0f..1f：
     *  - [chapterCount] ≤ 0 归 0；
     *  - [lastReadChapter] 先夹到 `[0, chapterCount]` 再除，负章号归 0、超末章归 1；
     *  - 结果再夹一次 `[0f, 1f]`，杜绝浮点越界。
     */
    fun progressPercent(): Float {
        if (chapterCount <= 0) return 0f
        val chapter = lastReadChapter.coerceIn(0, chapterCount)
        return (chapter.toFloat() / chapterCount).coerceIn(0f, 1f)
    }
}

/** 阅读状态的中文徽标文案；三态全分支，不出现空分支。 */
fun readStatusLabel(status: ReadStatus): String = when (status) {
    ReadStatus.Unread -> "未读"
    ReadStatus.Reading -> "在读"
    ReadStatus.Finished -> "已读完"
}

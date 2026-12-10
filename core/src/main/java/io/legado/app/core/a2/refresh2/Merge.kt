package io.legado.app.core.a2.refresh2

/**
 * 合并后一章的状态：远端新增、内容有更新、内容未变、远端缺章（本地保留）。
 *
 * 为什么远端缺章单列一型而不是直接当删除：数据源缺章可能是抓取漏页，本地已有
 * 内容不该跟着删；标 [REMOTE_MISSING] 保留本地稿，上层可据此决定是否回补。
 */
enum class ChapterStatus {
    NEW,
    UPDATED,
    UNCHANGED,
    REMOTE_MISSING,
}

/**
 * 一章本地稿：下标、标题、正文。
 *
 * 为什么按下标对齐而不是按标题：标题在不同来源间可能改字（回目异文），下标是
 * 目录顺序的稳定锚；标题相似但下标错位的两章不该被当成同一章覆盖。
 */
data class LocalChapter(
    val index: Int,
    val title: String,
    val content: String,
)

/**
 * 合并结果中的一章：现状正文、状态、更新前的本地旧版快照。
 *
 * @param oldSnapshot 仅 [ChapterStatus.UPDATED] 保留旧版正文；其余为 null
 */
data class MergedChapter(
    val index: Int,
    val title: String,
    val content: String,
    val status: ChapterStatus,
    val oldSnapshot: String?,
)

/**
 * 合并回执：合并后章节序列、更新章数、远端是否缺章（章节减少）。
 *
 * @param shrunk 远端章数少于本地，或有本地章在远端缺失时为 true；本地稿不删
 */
data class MergeResult(
    val chapters: List<MergedChapter>,
    val updatedCount: Long,
    val shrunk: Boolean,
)

/**
 * 刷新结果合并：新章追加、旧章内容变化标 updated 并留旧版快照、章节减少标 shrunk。
 *
 * 为什么旧版快照只存正文不存整章对象：标题变化另走目录比对，本层只兜底正文回滚；
 * 快照字段收窄，避免内存里挂着整份旧目录的副本。
 */
object Merge {

    /**
     * 把远端刷新结果合到本地稿上。
     *
     * 序列次序：远端章按远端次序在前，远端缺失的本地章追加在后；重复下标以远端
     * 先出现者为准（脏数据里重复下标不二次展开）。
     */
    fun merge(local: List<LocalChapter>, remote: List<LocalChapter>): MergeResult {
        val localByIndex = LinkedHashMap<Int, LocalChapter>()
        local.forEach { chapter ->
            localByIndex.putIfAbsent(chapter.index, chapter)
        }
        val remoteByIndex = LinkedHashMap<Int, LocalChapter>()
        remote.forEach { chapter ->
            remoteByIndex.putIfAbsent(chapter.index, chapter)
        }

        val chapters = mutableListOf<MergedChapter>()
        var updatedCount = 0L
        var shrunk = remote.size < local.size

        remoteByIndex.values.forEach { remoteChapter ->
            val localChapter = localByIndex[remoteChapter.index]
            when {
                localChapter == null -> chapters.add(
                    MergedChapter(
                        index = remoteChapter.index,
                        title = remoteChapter.title,
                        content = remoteChapter.content,
                        status = ChapterStatus.NEW,
                        oldSnapshot = null,
                    ),
                )
                localChapter.content == remoteChapter.content -> chapters.add(
                    MergedChapter(
                        index = remoteChapter.index,
                        title = remoteChapter.title,
                        content = remoteChapter.content,
                        status = ChapterStatus.UNCHANGED,
                        oldSnapshot = null,
                    ),
                )
                else -> {
                    updatedCount++
                    chapters.add(
                        MergedChapter(
                            index = remoteChapter.index,
                            title = remoteChapter.title,
                            content = remoteChapter.content,
                            status = ChapterStatus.UPDATED,
                            oldSnapshot = localChapter.content,
                        ),
                    )
                }
            }
        }

        // 本地有、远端缺的章：保留本地稿，标 REMOTE_MISSING，不计入删除。
        localByIndex.values.forEach { localChapter ->
            if (!remoteByIndex.containsKey(localChapter.index)) {
                shrunk = true
                chapters.add(
                    MergedChapter(
                        index = localChapter.index,
                        title = localChapter.title,
                        content = localChapter.content,
                        status = ChapterStatus.REMOTE_MISSING,
                        oldSnapshot = null,
                    ),
                )
            }
        }

        return MergeResult(
            chapters = chapters,
            updatedCount = updatedCount,
            shrunk = shrunk,
        )
    }
}

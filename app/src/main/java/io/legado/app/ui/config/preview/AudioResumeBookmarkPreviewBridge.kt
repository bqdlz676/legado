package io.legado.app.ui.config.preview

import io.legado.app.core.host.audiobookmark.AudioBookmark
import io.legado.app.core.host.audiobookmark.AudiobookmarkHost
import io.legado.app.core.host.audiobookmark.AudiobookmarkStats
import io.legado.app.core.host.audiobookmark.BookmarkEvent
import io.legado.app.core.host.audiobookmark.BookmarkMark
import io.legado.app.core.host.audiobookmark.BookmarkStage
import io.legado.app.core.host.audioresume.AudioresumeHost
import io.legado.app.core.host.audioresume.AudioresumeStats
import io.legado.app.core.host.audioresume.ResumeEvent
import io.legado.app.core.host.audioresume.ResumeMark
import io.legado.app.core.host.audioresume.ResumePoint
import io.legado.app.core.host.audioresume.ResumeStage

/**
 * 断点续播 / 音频书签规则对照桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 续听侧：把章节上下文与上次位置 / 已播时长翻译成 core `audioresume` 事件；
 *    位置越界钳到章内、本章读完跳下一章起点、末章钳到章尾的口径全部收口在 [AudioresumeHost]。
 *  - 书签侧：把书签列表 / 收录 / 删除翻译成 core `audiobookmark` 事件；
 *    双键去重、临近合并留更早位置的口径全部收口在 [AudiobookmarkHost]。
 *  - 对照口径：app 既有播放链路按阅读进度表 / 播放进度持久化恢复，没有「越界钳制 + 读完顺延」与
 *    「同章同位去重 + 临近合并」这一层；本面板只展示 core 落点与书签表，不改写既有播放链路。
 */
class AudioResumeBookmarkPreviewBridge(
    private val resumeHost: AudioresumeHost = AudioresumeHost(),
    private val bookmarkHost: AudiobookmarkHost = AudiobookmarkHost(),
) {

    /** 载入续听上下文：全册章节数与单章时长。 */
    fun loadContext(chapterCount: Int, chapterLengthMs: Long) {
        resumeHost.dispatch(ResumeEvent.LoadContext(chapterCount, chapterLengthMs))
    }

    /** 计算一次续听落点；给出章下标、上次位置与已播时长。 */
    fun resume(chapterIndex: Int, lastPositionMs: Long, playedMs: Long) {
        resumeHost.dispatch(ResumeEvent.Resume(chapterIndex, lastPositionMs, playedMs))
    }

    /** 书签全量就绪（全量替换），附临近合并阈值毫秒。 */
    fun loadBookmarks(list: List<AudioBookmark>, thresholdMs: Long) {
        bookmarkHost.dispatch(BookmarkEvent.DataReady(list, thresholdMs))
    }

    /** 收录一条书签；同章同位重复覆盖旧注，临近书签合并留更早者。 */
    fun addBookmark(mark: AudioBookmark) {
        bookmarkHost.dispatch(BookmarkEvent.Add(mark))
    }

    /** 删除书签；目标 id 不存在由 core 记 rejected，本桥不兜底。 */
    fun removeBookmark(id: String) {
        bookmarkHost.dispatch(BookmarkEvent.Remove(id))
    }

    /** 复位两侧：清空续听落点与书签表（累计统计不清零）。 */
    fun reset() {
        resumeHost.dispatch(ResumeEvent.Reset)
        bookmarkHost.dispatch(BookmarkEvent.Reset)
    }

    /** 当前续听 + 书签对照快照只读视图。 */
    fun snapshot(): AudioResumeBookmarkView {
        val resumeState = resumeHost.state
        val bookmarkState = bookmarkHost.state
        return AudioResumeBookmarkView(
            resumeLoaded = resumeState.loaded,
            resumePoint = resumeState.point,
            chapterCount = resumeState.chapterCount,
            chapterLengthMs = resumeState.chapterLengthMs,
            resumeStage = resumeHost.stage,
            resumeReason = resumeHost.reason,
            resumeMark = resumeHost.lastMark,
            resumeHint = resumeHost.lastHint,
            resumeStats = resumeHost.stats,
            bookmarks = bookmarkState.bookmarks,
            thresholdMs = bookmarkState.thresholdMs,
            bookmarkStage = bookmarkHost.stage,
            bookmarkReason = bookmarkHost.reason,
            bookmarkMark = bookmarkHost.lastMark,
            bookmarkHint = bookmarkHost.lastHint,
            bookmarkStats = bookmarkHost.stats,
        )
    }

    companion object {

        /** 面板样例书签：同章两条临近（间隔 400ms，落在合并阈值内）+ 另一章一条。 */
        val SampleBookmarks: List<AudioBookmark> = listOf(
            AudioBookmark(id = "b1", chapterId = "ch1", positionMs = 30_000L, createdAtMs = 1_700_000_000_000L),
            AudioBookmark(id = "b2", chapterId = "ch1", positionMs = 30_400L, createdAtMs = 1_700_000_001_000L),
            AudioBookmark(id = "b3", chapterId = "ch2", positionMs = 120_000L, createdAtMs = 1_700_000_002_000L),
        )

        /** 面板样例临近合并阈值：20 秒。 */
        const val SAMPLE_THRESHOLD_MS: Long = 20_000L
    }
}

/**
 * 一帧续听 + 书签对照视图（app 上屏模型，纯数据）。
 *
 * @property resumeLoaded 续听上下文是否已载入。
 * @property resumePoint 续听落点；未载上下文时为零值占位。
 * @property chapterCount 全册章节数。
 * @property chapterLengthMs 单章时长毫秒。
 * @property resumeStage 续听 core 显式四态。
 * @property resumeReason 续听 Failed 携带原因；常规态为 null。
 * @property resumeMark 续听最近一次事件处置标记。
 * @property resumeHint 续听最近一次可读提示码；无则 null。
 * @property resumeStats 续听累计统计只读快照。
 * @property bookmarks 按 (chapterId, positionMs, createdAtMs) 排序后的书签表。
 * @property thresholdMs 临近合并阈值毫秒。
 * @property bookmarkStage 书签 core 显式四态。
 * @property bookmarkReason 书签 Failed 携带原因；常规态为 null。
 * @property bookmarkMark 书签最近一次事件处置标记。
 * @property bookmarkHint 书签最近一次可读提示码；无则 null。
 * @property bookmarkStats 书签累计统计只读快照。
 */
data class AudioResumeBookmarkView(
    val resumeLoaded: Boolean,
    val resumePoint: ResumePoint,
    val chapterCount: Int,
    val chapterLengthMs: Long,
    val resumeStage: ResumeStage,
    val resumeReason: String?,
    val resumeMark: ResumeMark,
    val resumeHint: String?,
    val resumeStats: AudioresumeStats,
    val bookmarks: List<AudioBookmark>,
    val thresholdMs: Long,
    val bookmarkStage: BookmarkStage,
    val bookmarkReason: String?,
    val bookmarkMark: BookmarkMark,
    val bookmarkHint: String?,
    val bookmarkStats: AudiobookmarkStats,
)

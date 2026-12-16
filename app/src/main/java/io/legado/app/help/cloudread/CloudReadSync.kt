package io.legado.app.help.cloudread

import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.BookMemo
import io.legado.app.help.AppWebDav
import io.legado.app.help.bubble.NotebookStore
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.webdav.WebDav
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.getPrefString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 最近一轮云同步状态（设置页状态点口径）。
 *
 * [IDLE] 尚未跑过；[RUNNING] 在途；[SUCCESS] 一轮跑完未被未授权 / 断网 / 异常打断；
 * [FAILED] 未授权、断网、并发重叠丢弃或抛异常。UI 只订阅 [CloudReadSync.status]，不写内部状态。
 */
enum class CloudReadSyncStatus {
    IDLE,
    RUNNING,
    SUCCESS,
    FAILED,
}

/**
 * Y-03 阅读进度云同步编排层（规格 §1，原文-03:11-22）。
 *
 * 职责：采集本地四类清单 → 读远端统一载荷 → 走纯函数 [planSync] 裁决 → 按计划回写本地 /
 * 上传远端。联网与 Room 访问只在本对象发生；纯裁决与编解码在同包 JVM 层，可独立单测。
 *
 * 降级口径（R10）：未配置授权 / 无网络 / 远端 JSON 损坏 / 写库失败一律记 [AppLog] 并收口，
 * 不抛到 UI、不崩；远端损坏按「远端空」处理，本地清单照常可推。
 */
object CloudReadSync {

    /** 远端统一载荷文件名（固定于 WebDAV 根目录下的云同步子目录）。 */
    private const val REMOTE_FILE = "cloud-read.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 串行闸：同一时刻只跑一轮同步，触发事件排队丢弃（后一次触发覆盖在途轮次即可）。 */
    @Volatile
    private var running = false

    private val _status = MutableStateFlow(CloudReadSyncStatus.IDLE)

    /** 最近一轮同步状态快照流；UI 只订阅不改内部状态（对齐 PackRuntime.progress 口径）。 */
    val status: StateFlow<CloudReadSyncStatus> = _status.asStateFlow()

    /**
     * 触发入口（三处时机共用）：章节结束 / 切后台 / 手动。
     * 不阻塞调用方；任务在 IO 作用域内执行，异常全部收口。
     */
    fun trigger(reason: SyncReason) {
        scope.launch {
            _status.value = CloudReadSyncStatus.RUNNING
            val result = runCatching {
                withContext(Dispatchers.IO) { syncNow(reason) }
            }
            result.onFailure {
                AppLog.put("云同步异常\n${it.localizedMessage}", it)
            }
            // 跑完无异常且 syncNow 放行到收尾才记 SUCCESS；未授权 / 断网落 FAILED；并发重叠丢弃时
            // 在途闸仍抬起，保持 RUNNING 不误显失败；异常落 FAILED。状态点只在 SUCCESS 渲染。
            _status.value = when {
                result.isFailure -> CloudReadSyncStatus.FAILED
                result.getOrDefault(false) -> CloudReadSyncStatus.SUCCESS
                running -> CloudReadSyncStatus.RUNNING
                else -> CloudReadSyncStatus.FAILED
            }
        }
    }

    /**
     * 手动 / 自动共用的一轮同步；暴露给设置页手动按钮直接调用。
     *
     * @return true 一轮跑完（采集 → 裁决 → 回写 → 上传收尾）；false 被并发闸丢弃、未授权或断网跳过。
     */
    suspend fun syncNow(reason: SyncReason = SyncReason.MANUAL): Boolean {
        if (running) return false
        running = true
        try {
            val authorization = AppWebDav.authorization
            if (authorization == null) {
                AppLog.put("云同步跳过：WebDAV 未配置或授权失败")
                return false
            }
            if (!NetworkUtils.isAvailable()) {
                AppLog.put("云同步跳过：网络未连接")
                return false
            }

            val localPayload = collectLocal()
            val remotePayload = readRemote(authorization)
            val plans = planSync(localPayload.toSnapshot(), remotePayload)

            applyPulls(plans, remotePayload)

            val merged = merge(localPayload, remotePayload, plans)
            writeRemote(authorization, merged)
            AppLog.put("云同步完成（触发：${reason.name}，类别 ${plans.size}）")
            return true
        } finally {
            running = false
        }
    }

    // ── 本地采集 ────────────────────────────────────────────────────────────

    private fun collectLocal(): CloudReadPayload {
        val progress = appDb.bookDao.all.map { book ->
            ProgressEntry(
                bookName = book.name,
                bookAuthor = book.author,
                chapterIndex = book.durChapterIndex,
                chapterPos = book.durChapterPos,
                chapterTitle = book.durChapterTitle.orEmpty(),
                modifiedAt = book.durChapterTime,
            )
        }
        val notebook = NotebookStore.list(appCtx).map {
            NotebookEntry(
                token = it.token,
                bookName = it.bookName,
                chapterTitle = it.chapterTitle,
                modifiedAt = it.timestamp,
            )
        }
        val memos = appDb.bookMemoDao.all().map {
            MemoEntry(bookUrl = it.bookUrl, content = it.content, modifiedAt = it.updatedAt)
        }
        val bookmarks = appDb.bookmarkDao.all.map {
            BookmarkEntry(
                time = it.time,
                bookName = it.bookName,
                bookAuthor = it.bookAuthor,
                chapterIndex = it.chapterIndex,
                chapterPos = it.chapterPos,
                chapterName = it.chapterName,
                bookText = it.bookText,
                content = it.content,
            )
        }
        val highlights = appDb.bookHighlightDao.all.map {
            HighlightEntry(
                time = it.time,
                bookUrl = it.bookUrl,
                chapterUrl = it.chapterUrl,
                bookName = it.bookName,
                bookAuthor = it.bookAuthor,
                chapterIndex = it.chapterIndex,
                chapterPos = it.chapterPos,
                chapterPosEnd = it.chapterPosEnd,
                layoutTitleLength = it.layoutTitleLength,
                chapterName = it.chapterName,
                bookText = it.bookText,
                style = it.style,
                note = it.note,
                color = it.color,
            )
        }
        // 画板批注：基线无落库表，预留空槽位（见 InkAnnotationEntry 注释）。
        val inkAnnotations = emptyList<InkAnnotationEntry>()
        return CloudReadPayload(
            modifiedAt = latestOf(
                progress.map { it.modifiedAt },
                notebook.map { it.modifiedAt },
                memos.map { it.modifiedAt },
                bookmarks.map { it.time },
                highlights.map { it.time },
                inkAnnotations.map { it.modifiedAt },
            ),
            progress = progress,
            notebook = notebook,
            memos = memos,
            bookmarks = bookmarks,
            highlights = highlights,
            inkAnnotations = inkAnnotations,
        )
    }

    // ── 远端读写 ────────────────────────────────────────────────────────────

    private fun remoteUrl(): String {
        val configUrl = appCtx.getPrefString(PreferKey.webDavUrl)?.trim().orEmpty()
        var url = if (configUrl.isEmpty()) "https://dav.jianguoyun.com/dav/" else configUrl
        if (!url.endsWith("/")) url = "$url/"
        AppConfig.webDavDir?.trim()?.takeIf { it.isNotEmpty() }?.let { dir ->
            url = "$url$dir/"
        }
        return url + REMOTE_FILE
    }

    private suspend fun readRemote(authorization: io.legado.app.lib.webdav.Authorization): CloudReadPayload? {
        return runCatching {
            val webDav = WebDav(remoteUrl(), authorization)
            if (!webDav.exists()) return null
            val bytes = webDav.download()
            CloudReadPayload.decode(String(bytes))
        }.onFailure {
            AppLog.put("读取远端云同步载荷失败\n${it.localizedMessage}", it)
        }.getOrNull()
    }

    private suspend fun writeRemote(
        authorization: io.legado.app.lib.webdav.Authorization,
        payload: CloudReadPayload,
    ) {
        runCatching {
            val json = CloudReadPayload.encode(payload)
            WebDav(remoteUrl(), authorization).upload(json.toByteArray(), "application/json")
        }.onFailure {
            AppLog.put("上传云同步载荷失败\n${it.localizedMessage}", it)
        }
    }

    // ── 裁决回写 ────────────────────────────────────────────────────────────

    /** 按计划把远端新于本地的类别落回本地库；失败只记日志，不阻断推送。 */
    private fun applyPulls(plans: List<CategoryPlan>, remote: CloudReadPayload?) {
        if (remote == null) return
        plans.forEach { plan ->
            if (plan.choice != LwwChoice.PULL_REMOTE) return
            runCatching {
                when (plan.category) {
                    CloudReadCategory.PROGRESS -> pullProgress(remote)
                    CloudReadCategory.NOTEBOOK -> pullNotebook(remote)
                    CloudReadCategory.MEMOS -> pullMemos(remote)
                    CloudReadCategory.BOOKMARKS -> pullBookmarks(remote)
                    CloudReadCategory.HIGHLIGHTS -> pullHighlights(remote)
                    CloudReadCategory.INK_ANNOTATIONS -> Unit // 预留槽位，两侧皆空
                    else -> Unit
                }
            }.onFailure {
                AppLog.put("云同步回写本地失败（${plan.category}）\n${it.localizedMessage}", it)
            }
        }
    }

    private fun pullProgress(remote: CloudReadPayload) {
        val byKey = remote.progress.associateBy { it.bookName to it.bookAuthor }
        val updated = appDb.bookDao.all.mapNotNull { book ->
            val entry = byKey[book.name to book.author] ?: return@mapNotNull null
            book.durChapterIndex = entry.chapterIndex
            book.durChapterPos = entry.chapterPos
            book.durChapterTitle = entry.chapterTitle
            book.durChapterTime = entry.modifiedAt
            book
        }
        if (updated.isNotEmpty()) appDb.bookDao.update(*updated.toTypedArray())
    }

    private fun pullNotebook(remote: CloudReadPayload) {
        val entries = remote.notebook.map {
            NotebookStore.Entry(it.token, it.bookName, it.chapterTitle, it.modifiedAt)
        }
        // Entry 第三字段为章节标题、第四字段为时间戳，按构造形参顺序对齐。
        NotebookStore.replaceAll(appCtx, entries)
    }

    private fun pullMemos(remote: CloudReadPayload) {
        val memos = remote.memos.map { BookMemo(it.bookUrl, it.content, it.modifiedAt) }
        appDb.bookMemoDao.restore(memos)
    }

    private fun pullBookmarks(remote: CloudReadPayload) {
        val local = appDb.bookmarkDao.all
        if (local.isNotEmpty()) appDb.bookmarkDao.delete(*local.toTypedArray())
        if (remote.bookmarks.isNotEmpty()) {
            val rows = remote.bookmarks.map {
                Bookmark(
                    time = it.time,
                    bookName = it.bookName,
                    bookAuthor = it.bookAuthor,
                    chapterIndex = it.chapterIndex,
                    chapterPos = it.chapterPos,
                    chapterName = it.chapterName,
                    bookText = it.bookText,
                    content = it.content,
                )
            }
            appDb.bookmarkDao.insert(*rows.toTypedArray())
        }
    }

    private fun pullHighlights(remote: CloudReadPayload) {
        val local = appDb.bookHighlightDao.all
        if (local.isNotEmpty()) appDb.bookHighlightDao.delete(*local.toTypedArray())
        if (remote.highlights.isNotEmpty()) {
            val rows = remote.highlights.map {
                BookHighlight(
                    time = it.time,
                    bookUrl = it.bookUrl,
                    chapterUrl = it.chapterUrl,
                    bookName = it.bookName,
                    bookAuthor = it.bookAuthor,
                    chapterIndex = it.chapterIndex,
                    chapterPos = it.chapterPos,
                    chapterPosEnd = it.chapterPosEnd,
                    layoutTitleLength = it.layoutTitleLength,
                    chapterName = it.chapterName,
                    bookText = it.bookText,
                    style = it.style,
                    note = it.note,
                    color = it.color,
                )
            }
            appDb.bookHighlightDao.insert(*rows.toTypedArray())
        }
    }

    /** 按计划合并出待上传载荷：远端胜出的类别取远端清单，其余保留本地清单。 */
    private fun merge(
        local: CloudReadPayload,
        remote: CloudReadPayload?,
        plans: List<CategoryPlan>,
    ): CloudReadPayload {
        fun picked(category: String, localList: List<*>, remoteList: List<*>): List<*> {
            val choice = plans.first { it.category == category }.choice
            return if (choice == LwwChoice.PULL_REMOTE) remoteList else localList
        }
        val progress = picked(CloudReadCategory.PROGRESS, local.progress, remote?.progress ?: emptyList<ProgressEntry>())
        val notebook = picked(CloudReadCategory.NOTEBOOK, local.notebook, remote?.notebook ?: emptyList<NotebookEntry>())
        val memos = picked(CloudReadCategory.MEMOS, local.memos, remote?.memos ?: emptyList<MemoEntry>())
        val bookmarks = picked(CloudReadCategory.BOOKMARKS, local.bookmarks, remote?.bookmarks ?: emptyList<BookmarkEntry>())
        val highlights = picked(CloudReadCategory.HIGHLIGHTS, local.highlights, remote?.highlights ?: emptyList<HighlightEntry>())
        val inkAnnotations = picked(
            CloudReadCategory.INK_ANNOTATIONS,
            local.inkAnnotations,
            remote?.inkAnnotations ?: emptyList<InkAnnotationEntry>(),
        )
        @Suppress("UNCHECKED_CAST")
        return CloudReadPayload(
            modifiedAt = latestOf(
                (progress as List<ProgressEntry>).map { it.modifiedAt },
                (notebook as List<NotebookEntry>).map { it.modifiedAt },
                (memos as List<MemoEntry>).map { it.modifiedAt },
                (bookmarks as List<BookmarkEntry>).map { it.time },
                (highlights as List<HighlightEntry>).map { it.time },
                (inkAnnotations as List<InkAnnotationEntry>).map { it.modifiedAt },
            ),
            progress = progress,
            notebook = notebook,
            memos = memos,
            bookmarks = bookmarks,
            highlights = highlights,
            inkAnnotations = inkAnnotations,
        )
    }

    private fun latestOf(vararg stamps: List<Long>): Long =
        stamps.flatMap { it }.maxOrNull() ?: 0L
}

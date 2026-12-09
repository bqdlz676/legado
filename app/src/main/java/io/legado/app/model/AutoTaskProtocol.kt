package io.legado.app.model

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.NotificationId
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.update
import io.legado.app.model.jsSource.JsSourceEngine
import io.legado.app.model.localBook.LocalBook
import io.legado.app.model.webBook.SearchModel
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.autoTask.ink.DEFAULT_SHELF_LIMIT
import io.legado.app.ui.autoTask.ink.FindRoundSummary
import io.legado.app.ui.autoTask.ink.FoundBook
import io.legado.app.ui.autoTask.ink.InkFindPrefs
import io.legado.app.ui.autoTask.ink.InkFindSnapshot
import io.legado.app.ui.book.search.SearchScope
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.isTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.CoroutineContext

object AutoTaskProtocol {

    internal const val MAX_NOTIFICATION_TITLE_LENGTH = 200
    internal const val MAX_NOTIFICATION_CONTENT_LENGTH = 4_000

    /** 后台一轮找书的整体等待上限：单书源已有 30s 超时，这里兜底整轮，避免后台任务无限挂起。 */
    internal const val FIND_BOOK_TIMEOUT_MS = 120_000L

    suspend fun handle(
        result: Any?,
        context: Context,
        taskName: String? = null,
        logger: ((String) -> Unit)? = null
    ): String? {
        val actions = parseActions(result, currentCoroutineContext()) ?: return null
        val summaries = mutableListOf<String>()
        for (action in actions) {
            currentCoroutineContext().ensureActive()
            val summary = when (actionType(action)) {
                "refreshtoc" -> handleRefreshToc(action, context)
                "notify" -> handleNotify(action, context, taskName)
                // findBook：后台一轮自动找书，复用界面侧 SearchModel + SearchScope 搜书内核。
                "findBook" -> handleFindBook(action, context)
                else -> error("Unsupported automatic task action")
            }
            currentCoroutineContext().ensureActive()
            if (summary.isNotBlank()) {
                summaries.add(summary)
                logger?.invoke(summary)
            }
        }
        return summaries.joinToString(" | ").ifBlank { null }
    }

    internal fun parseActions(
        result: Any?,
        coroutineContext: CoroutineContext? = null,
    ): List<Map<String, Any?>>? {
        if (result == null) return null
        val json = try {
            JsSourceEngine.normalizeJsResult(result, coroutineContext)
        } catch (error: Throwable) {
            error.autoTaskCancellation()?.let { throw it }
            null
        }
        val text = json?.trim().orEmpty()
        return when {
            text.isJsonArray() -> GSON.fromJsonArray<Map<String, Any?>>(text).getOrNull()
                ?.mapNotNull(::stringKeyMap)
            text.isJsonObject() -> GSON.fromJsonObject<Map<String, Any?>>(text).getOrNull()
                ?.let(::mapToActions)
            else -> null
        }
    }

    internal fun actionType(action: Map<String, Any?>): String {
        val type = string(action, "type")?.lowercase(Locale.ROOT).orEmpty()
        require(type == "notify" || type == "refreshtoc" || type == "findBook") {
            "Unsupported automatic task action: $type"
        }
        return type
    }

    private fun mapToActions(root: Map<String, Any?>): List<Map<String, Any?>>? {
        val normalized = stringKeyMap(root) ?: return null
        val actions = value(normalized, "actions")
        return when (actions) {
            is List<*> -> actions.mapNotNull(::stringKeyMap)
            else -> normalized.takeIf { value(it, "type") != null }?.let(::listOf)
        }
    }

    private fun stringKeyMap(value: Any?): Map<String, Any?>? {
        if (value !is Map<*, *>) return null
        return buildMap {
            value.forEach { (key, item) -> if (key != null) put(key.toString(), item) }
        }
    }

    private suspend fun handleRefreshToc(
        action: Map<String, Any?>,
        context: Context
    ): String {
        val bookUrl = string(action, "bookUrl")?.trim().orEmpty()
        require(bookUrl.isNotBlank()) { "refreshToc requires bookUrl" }
        val book = appDb.bookDao.getBook(bookUrl)
            ?: findMovedBook(action)
            ?: error("refreshToc book was not found")
        val respectCanUpdate = boolean(action, "respectCanUpdate", false)
        if (!canRefreshBookToc(book.canUpdate, respectCanUpdate)) {
            return context.getString(
                R.string.auto_task_book_update_disabled,
                book.name.ifBlank { book.bookUrl }
            )
        }
        val chaptersBefore = appDb.bookChapterDao.getChapterList(book.bookUrl)
        val chapters = refreshBookToc(book)
        val newCount = countNewChapters(chaptersBefore, chapters)
        val newChapters = newContentChapters(chaptersBefore, chapters)

        val notify = map(action, "notify")
        val notifyEnabled = notify?.let { boolean(it, "enable", true) } ?: false
        val notifyMin = notify?.let { integer(it, "minCount") } ?: 1
        val notifyTitle = notify?.let { string(it, "title") }
        val notifyContent = notify?.let { string(it, "content") }
        val shouldNotify = notifyEnabled && newCount >= notifyMin && newCount > 0
        val notified = shouldNotify && notifyBookUpdate(
                context,
                book,
                newCount,
                latestChapterTitle(chapters),
                notifyTitle,
                notifyContent
            )

        val cache = map(action, "cache")
        val cacheEnabled = cache?.let { boolean(it, "enable", false) } ?: false
        val cached = if (cacheEnabled) cacheNewChapters(book, newChapters) else 0

        return buildString {
            append(book.name.ifBlank { book.bookUrl })
            append(": +").append(newCount)
            if (notified) append(", notified")
            if (cached > 0) append(", cached ").append(cached)
        }
    }

    /**
     * findBook：后台触发一轮自动找书。
     *
     * 搜书内核直接复用界面侧同一套 [SearchModel] + [SearchScope]（分组空串=全部启用源），
     * 不另写搜索实现；落架规则交 [AutoTaskBookShelf.shelf]，与壳页手动轮次同一套去重 / 封顶口径。
     */
    private suspend fun handleFindBook(
        action: Map<String, Any?>,
        context: Context
    ): String {
        // 配置口径：动作字段（内置任务固化快照）优先，缺省回落壳偏好；与界面侧一轮找书同源。
        val keyword = string(action, "keyword").orEmpty()
        val sourceGroup = string(action, "sourceGroup").orEmpty()
        val wifiOnly = boolean(action, "wifiOnly", false)
        val autoShelf = boolean(action, "autoShelf", true)
        val limit = integer(action, "shelfLimit")
            ?: context.getPrefInt(InkFindPrefs.PREF_SHELF_LIMIT, DEFAULT_SHELF_LIMIT)

        // 兜底拦截：空关键词 / 离线 / 仅 Wi-Fi 被拦都不记失败，本轮跳过并给可读摘要；摘要同样回写壳页，留结束原因。
        if (keyword.isBlank()) {
            persistSkippedRound("未设置关键词，本轮跳过")
            return "findBook: 未设置关键词，本轮跳过"
        }
        if (!NetworkUtils.isAvailable()) {
            persistSkippedRound("离线，本轮跳过")
            return "findBook: 离线，本轮跳过"
        }
        if (wifiOnly && !isWifiOrEthernet(context)) {
            persistSkippedRound("仅 Wi-Fi 约束，本轮跳过")
            return "findBook: 仅 Wi-Fi 约束，本轮跳过"
        }

        val scope = CoroutineScope(currentCoroutineContext())
        val finishDeferred = CompletableDeferred<List<SearchBook>>()
        var results: List<SearchBook> = emptyList()
        val callback = object : SearchModel.CallBack {
            override fun getSearchScope(): SearchScope =
                SearchScope(sourceGroup.split(",").filter { it.isNotBlank() })

            override fun onSearchStart() = Unit

            override fun onSearchProgress(searched: Int, total: Int) = Unit

            override fun onSearchSuccess(searchBooks: List<SearchBook>) {
                // SearchModel 内部已按书源去重合并，回调列表即最新全量，逐批覆盖即可。
                results = searchBooks
            }

            override fun onSearchFinish(isEmpty: Boolean, hasMore: Boolean) {
                if (!finishDeferred.isCompleted) finishDeferred.complete(results)
            }

            override fun onSearchCancel(exception: Throwable?) {
                if (!finishDeferred.isCompleted) finishDeferred.complete(results)
            }
        }
        val model = SearchModel(scope, callback)
        return try {
            val found = try {
                withTimeout(FIND_BOOK_TIMEOUT_MS) {
                    model.search(System.currentTimeMillis(), keyword)
                    finishDeferred.await()
                }
            } catch (error: TimeoutCancellationException) {
                // 整轮超时只结束本轮，不按协程取消向上抛，避免拖垮同批其他任务。
                persistSkippedRound("本轮找书超时")
                return "findBook: 本轮找书超时"
            } catch (error: Throwable) {
                // 其余协程取消照常向上抛；非取消异常只结束本轮。
                error.autoTaskCancellation()?.let { throw it }
                persistSkippedRound("本轮找书超时")
                return "findBook: 本轮找书超时"
            }
            if (found.isEmpty()) {
                persistSkippedRound("本轮未找到匹配书目")
                return "findBook: 本轮未找到匹配书目"
            }
            val shelfResult = if (autoShelf) AutoTaskBookShelf.shelf(found, limit) else null
            // 回写壳页快照：书目并入同一快照格式（去重 / 封顶裁旧），摘要落找到 / 入架 / 跳过 / 结束原因。
            InkFindSnapshot.mergeBooks(found.map(FoundBook::from))
            InkFindSnapshot.persistRound(
                FindRoundSummary(
                    foundCount = found.size,
                    added = shelfResult?.added ?: 0,
                    skipped = shelfResult?.skipped ?: 0,
                    reason = "本轮找到匹配书目",
                    finishedAt = System.currentTimeMillis(),
                )
            )
            buildString {
                append("找到 ").append(found.size).append(" 本")
                if (shelfResult != null) {
                    append("，入架 ").append(shelfResult.added)
                    if (shelfResult.skipped > 0) append("，跳过 ").append(shelfResult.skipped)
                }
            }
        } finally {
            model.close()
        }
    }

    /** 跳过 / 异常轮次也落一份摘要：壳页据此展示上一轮结束原因，书目快照保持上一轮不变。 */
    private fun persistSkippedRound(reason: String) {
        InkFindSnapshot.persistRound(
            FindRoundSummary(0, 0, 0, reason, System.currentTimeMillis())
        )
    }

    /** Wi-Fi / 以太网判定；系统能力取不到时保守按非 Wi-Fi 处理，交给仅 Wi-Fi 拦截兜底。 */
    private fun isWifiOrEthernet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private suspend fun cacheNewChapters(book: Book, chapters: List<BookChapter>): Int {
        if (book.isLocal || chapters.isEmpty()) return 0
        val bookSource = appDb.bookSourceDao.getBookSource(book.origin)
            ?: error("未找到对应书源，请换源")
        return cacheChaptersWithRetry(
            chapters,
            onFailure = { chapter, error ->
                AppLog.put(
                    "Automatic task cache failed: ${book.name} - ${chapter.title}",
                    error
                )
            }
        ) { chapter ->
            if (!BookHelp.hasContent(book, chapter)) {
                WebBook.getContentAwait(bookSource, book, chapter)
                check(BookHelp.hasContent(book, chapter)) {
                    "Failed to cache ${book.name.ifBlank { book.bookUrl }}: ${chapter.title}"
                }
            }
        }
    }

    internal suspend fun cacheChaptersWithRetry(
        chapters: List<BookChapter>,
        retryDelayMillis: Long = 1_000,
        onFailure: (BookChapter, Exception) -> Unit = { _, _ -> },
        cache: suspend (BookChapter) -> Unit,
    ): Int {
        var cached = 0
        var firstFailure: Exception? = null
        for (chapter in chapters) {
            var failure: Exception? = null
            for (attempt in 1..3) {
                currentCoroutineContext().ensureActive()
                try {
                    cache(chapter)
                    failure = null
                    cached++
                    break
                } catch (error: Exception) {
                    error.autoTaskCancellation()?.let { throw it }
                    failure = error
                    if (attempt < 3) delay(retryDelayMillis)
                }
            }
            failure?.let { error ->
                firstFailure = firstFailure ?: error
                onFailure(chapter, error)
            }
        }
        currentCoroutineContext().ensureActive()
        firstFailure?.let { throw it }
        return cached
    }

    private fun findMovedBook(action: Map<String, Any?>): Book? {
        if (string(action, "generatedBy") != AutoTask.BOOK_UPDATE_GENERATOR) return null
        val name = string(action, "bookName") ?: return null
        val author = string(action, "bookAuthor").orEmpty()
        return appDb.bookDao.getBook(name, author)
    }

    private suspend fun refreshBookToc(book: Book): List<BookChapter> {
        val coroutineContext = currentCoroutineContext()
        coroutineContext.ensureActive()
        val chapters = if (book.isLocal) {
            LocalBook.getChapterList(book)
        } else {
            val bookSource = appDb.bookSourceDao.getBookSource(book.origin)
                ?: error("未找到对应书源,请换源")
            coroutineContext.ensureActive()
            if (book.tocUrl.isBlank()) {
                WebBook.getBookInfoAwait(bookSource, book)
                coroutineContext.ensureActive()
            }
            WebBook.getChapterListAwait(bookSource, book).getOrThrow()
        }
        coroutineContext.ensureActive()
        appDb.runInTransaction {
            appDb.bookChapterDao.delByBook(book.bookUrl)
            appDb.bookChapterDao.insert(*chapters.toTypedArray())
            book.update()
        }
        coroutineContext.ensureActive()
        return chapters
    }

    private fun handleNotify(
        action: Map<String, Any?>,
        context: Context,
        taskName: String?
    ): String {
        val time = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
        val title = trimNotificationTitle(
            formatCommon(
                string(action, "title") ?: context.getString(R.string.auto_task_notify_title),
                taskName,
                time
            )
        )
        val content = trimNotificationContent(
            formatCommon(
                string(action, "content")
                    ?: context.getString(R.string.auto_task_notify_content, taskName.orEmpty()),
                taskName,
                time
            )
        )
        val priority = when (string(action, "level")?.lowercase(Locale.ROOT)) {
            "high", "error", "fail", "failed" -> NotificationCompat.PRIORITY_HIGH
            "low" -> NotificationCompat.PRIORITY_LOW
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        val notifyId = taskNotificationId(
            integer(action, "id"),
            "${taskName.orEmpty()}|$title|$content"
        )
        val notification = NotificationCompat.Builder(context, AppConst.channelIdWeb)
            .setSmallIcon(R.drawable.ic_web_service_noti)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(priority)
            .setAutoCancel(true)
            .build()
        return if (postNotification(context, notifyId, notification)) {
            "Notification: $title"
        } else {
            "Notification skipped: $title"
        }
    }

    private fun notifyBookUpdate(
        context: Context,
        book: Book,
        newCount: Int,
        latestTitle: String?,
        titleTemplate: String?,
        contentTemplate: String?
    ): Boolean {
        val time = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
        val title = trimNotificationTitle(
            formatBook(
                titleTemplate ?: context.getString(R.string.auto_task_book_update_title, book.name),
                book,
                newCount,
                latestTitle,
                time
            )
        )
        val defaultContent = if (latestTitle.isNullOrBlank()) {
            context.getString(R.string.auto_task_book_update_content_count, newCount)
        } else {
            context.getString(R.string.auto_task_book_update_content, newCount, latestTitle)
        }
        val content = trimNotificationContent(
            formatBook(
                contentTemplate ?: defaultContent,
                book,
                newCount,
                latestTitle,
                time
            )
        )
        val notification = NotificationCompat.Builder(context, AppConst.channelIdWeb)
            .setSmallIcon(R.drawable.ic_web_service_noti)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setAutoCancel(true)
            .build()
        val notifyId = bookUpdateNotificationId(book.bookUrl)
        return postNotification(context, notifyId, notification)
    }

    private fun postNotification(
        context: Context,
        id: Int,
        notification: android.app.Notification
    ): Boolean {
        return try {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return false
            manager.notify(id, notification)
            true
        } catch (error: RuntimeException) {
            AppLog.put("Automatic task notification failed", error)
            false
        }
    }

    internal fun trimNotificationTitle(text: String): String {
        return text.take(MAX_NOTIFICATION_TITLE_LENGTH)
    }

    internal fun trimNotificationContent(text: String): String {
        return text.take(MAX_NOTIFICATION_CONTENT_LENGTH)
    }

    internal fun taskNotificationId(explicitId: Int?, key: String): Int {
        val value = explicitId ?: key.hashCode()
        return NotificationId.AutoTaskNotifyBase + (value and Int.MAX_VALUE) % 10_000
    }

    internal fun bookUpdateNotificationId(bookUrl: String): Int {
        return NotificationId.AutoTaskBookUpdateBase +
            (bookUrl.hashCode() and Int.MAX_VALUE) % 10_000
    }

    internal fun countNewChapters(
        before: List<BookChapter>,
        after: List<BookChapter>
    ): Int {
        return (after.count { !it.isVolume } - before.count { !it.isVolume })
            .coerceAtLeast(0)
    }

    internal fun newContentChapters(
        before: List<BookChapter>,
        after: List<BookChapter>
    ): List<BookChapter> {
        val newCount = countNewChapters(before, after)
        if (newCount == 0) return emptyList()
        val knownUrls = before
            .asSequence()
            .filterNot { it.isVolume }
            .mapTo(hashSetOf()) { it.url }
        return after
            .filter { !it.isVolume && it.url !in knownUrls }
            .takeLast(newCount)
    }

    internal fun canRefreshBookToc(canUpdate: Boolean, respectCanUpdate: Boolean): Boolean {
        return canUpdate || !respectCanUpdate
    }

    private fun latestChapterTitle(chapters: List<BookChapter>): String? {
        return chapters.lastOrNull { !it.isVolume }?.title ?: chapters.lastOrNull()?.title
    }

    private fun string(map: Map<String, Any?>, key: String): String? {
        return value(map, key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun integer(map: Map<String, Any?>, key: String): Int? {
        return when (val item = value(map, key)) {
            is Number -> item.toInt()
            is String -> item.toIntOrNull()
            else -> null
        }
    }

    private fun boolean(map: Map<String, Any?>, key: String, default: Boolean): Boolean {
        return when (val item = value(map, key)) {
            is Boolean -> item
            is Number -> item.toInt() != 0
            is String -> item.isTrue(default)
            else -> default
        }
    }

    private fun map(map: Map<String, Any?>, key: String): Map<String, Any?>? {
        return stringKeyMap(value(map, key))
    }

    private fun value(map: Map<String, Any?>, key: String): Any? {
        map[key]?.let { return it }
        return map.entries.firstOrNull { it.key.equals(key, true) }?.value
    }

    private fun formatCommon(template: String, taskName: String?, time: String): String {
        return template.replace("{task}", taskName.orEmpty()).replace("{time}", time)
    }

    private fun formatBook(
        template: String,
        book: Book,
        newCount: Int,
        latestTitle: String?,
        time: String
    ): String {
        return template
            .replace("{book}", book.name)
            .replace("{author}", book.author)
            .replace("{newCount}", newCount.toString())
            .replace("{chapter}", latestTitle.orEmpty())
            .replace("{time}", time)
    }
}

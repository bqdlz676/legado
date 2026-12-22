package io.legado.app.ui.book.read

import androidx.lifecycle.lifecycleScope
import android.os.SystemClock
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isLocal
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.getSourceType
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.model.analyzeRule.AnalyzeRule
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setChapter
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setCoroutineContext
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.login.SourceLoginJsExtensions
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isTrue
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO

/**
 * 书源脚本回调子系统控制器：登录 / 本章付费 / 图片点击 / 段评分发回调收口在此。
 * 纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；段评控制器句柄与节流时间戳
 * 仍留在宿主 Activity，经既有 internal 访问器直读直写，不新增第二份状态真值。
 */
internal class SourceCallbackController(private val activity: ReadBookActivity) {

    internal fun showLogin() {
        ReadBook.bookSource?.let {
            activity.startActivity<SourceLoginActivity> {
                putExtra("bookType", BookType.text)
            }
        }
    }

    internal fun payAction() {
        val book = ReadBook.book ?: return
        if (book.isLocal) return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        if (chapter == null) {
            activity.toastOnUi(R.string.chapter_missing)
            return
        }
        activity.alert(R.string.chapter_pay) {
            setMessage(chapter.title)
            yesButton {
                Coroutine.async(activity.lifecycleScope) {
                    val source =
                        ReadBook.bookSource ?: throw NoStackTraceException("no book source")
                    val payAction = source.getContentRule().payAction
                    if (payAction.isNullOrBlank()) {
                        throw NoStackTraceException("no pay action")
                    }
                    val java = SourceLoginJsExtensions(activity, source, BookType.text)
                    runScriptWithContext {
                        source.evalJS(payAction) {
                            put("java", java)
                            put("book", book)
                            put("chapter", chapter)
                            put("title", chapter.title)
                            put("baseUrl", chapter.url)
                            put("result", null)
                            put("src", null)
                        }.toString()
                    }
                }.onSuccess(IO) {
                    if (it.isAbsUrl()) {
                        activity.startActivity<WebViewActivity> {
                            val bookSource = ReadBook.bookSource
                            putExtra("title", activity.getString(R.string.chapter_pay))
                            putExtra("url", it)
                            putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                            putExtra("sourceName", bookSource?.bookSourceName)
                            putExtra("sourceType", bookSource?.getSourceType())
                        }
                    } else if (it.isTrue()) {
                        //购买成功后刷新目录
                        ReadBook.book?.let {
                            ReadBook.curTextChapter = null
                            BookHelp.delContent(book, chapter)
                            activity.loadChapterList(book)
                        }
                    }
                }.onError {
                    AppLog.put("执行购买操作出错\n${it.localizedMessage}", it, true)
                }
            }
            noButton()
        }
    }

    /**
     * 点击图片
     */
    internal fun oldClickImg(src: String): Boolean {
        val urlMatcher = paramPattern.matcher(src)
        if (urlMatcher.find()) {
            val urlOptionStr = src.substring(urlMatcher.end())
            val urlOptionMap = GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()
            val click = urlOptionMap?.get("click")
            if (click != null) {
                Coroutine.async(activity.lifecycleScope,IO) {
                    val source = ReadBook.bookSource ?: return@async
                    val java = SourceLoginJsExtensions(activity, source, BookType.text)
                    val book = ReadBook.book ?: return@async
                    val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                    runScriptWithContext {
                        source.evalJS(click) {
                            put("java", java)
                            put("book", book)
                            put("chapter", chapter)
                            put("result", src)
                        }
                    }
                }.onError {
                    AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
                }
                return true
            }
            val jsStr = urlOptionMap?.get("js") ?: return false
            Coroutine.async(activity.lifecycleScope, IO) {
                val source = ReadBook.bookSource ?: return@async
                val book = ReadBook.book ?: return@async
                val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                val urlNoOption = src.take(urlMatcher.start())
                AnalyzeRule(book, source).apply {
                    setCoroutineContext(coroutineContext)
                    setBaseUrl(chapter.url)
                    setChapter(chapter)
                    evalJS(jsStr, urlNoOption)
                }
            }.onError {
                AppLog.put("执行图片链接js键值出错\n${it.localizedMessage}", it, true)
            }
            return true
        }
        return false
    }

    internal fun clickImg(click: String, src: String) {
        Coroutine.async(activity.lifecycleScope,IO) {
            val source = ReadBook.bookSource ?: return@async
            val java = SourceLoginJsExtensions(activity, source, BookType.text)
            val book = ReadBook.book ?: return@async
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
            runScriptWithContext {
                source.evalJS(click) {
                    put("java", java)
                    put("book", book)
                    put("chapter", chapter)
                    put("result", src)
                }
            }
        }.onError {
            AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
        }
    }

    internal fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int) {
        if (paragraphNum != -1 && paragraphNum <= 0) return
        if (count <= 0) {
            activity.toastOnUi(R.string.review_empty)
            return
        }
        val source = ReadBook.bookSource ?: return
        fun openReviewDetail(controller: ReviewDetailController) {
            val now = SystemClock.uptimeMillis()
            if (activity.reviewDetailController != null ||
                now - activity.lastReviewDialogRequestAt < REVIEW_DIALOG_REQUEST_COOLDOWN_MS
            ) return
            activity.lastReviewDialogRequestAt = now
            activity.reviewDetailController?.close()
            activity.reviewDetailController = controller
            controller.start()
        }
        if (source.isJsSource()) {
            val book = ReadBook.book ?: return
            openReviewDetail(
                ReviewDetailController(
                    activity = activity,
                    paragraphNum = paragraphNum,
                    totalCount = count,
                    chapterIndex = chapterIndex,
                    paragraphData = ChapterProvider.getReviewKeyById(paragraphNum, chapterIndex),
                    bookUrl = book.bookUrl,
                    sourceKey = source.getKey(),
                    ruleHash = source.mainJs.hashCode(),
                )
            )
            return
        }
        val rule = source.ruleReview ?: run {
            activity.toastOnUi(R.string.review_rule_missing)
            return
        }
        if (!rule.enabled) {
            activity.toastOnUi(R.string.review_rule_missing)
            return
        }
        if (rule.reviewDetailUrl.isNullOrBlank()) {
            activity.toastOnUi(R.string.review_detail_url_missing)
            return
        }
        if (rule.detailListRule.isNullOrBlank() || rule.detailContentRule.isNullOrBlank()) {
            activity.toastOnUi(R.string.review_detail_rule_missing)
            return
        }
        val book = ReadBook.book ?: return
        openReviewDetail(
            ReviewDetailController(
                activity = activity,
                paragraphNum = paragraphNum,
                totalCount = count,
                chapterIndex = chapterIndex,
                paragraphData = ChapterProvider.getReviewKeyById(paragraphNum, chapterIndex),
                bookUrl = book.bookUrl,
                sourceKey = source.getKey(),
                ruleHash = rule.hashCode(),
            )
        )
    }

    companion object {
        private const val REVIEW_DIALOG_REQUEST_COOLDOWN_MS = 1500L
    }
}

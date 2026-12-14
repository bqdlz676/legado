package io.legado.app.ui.rss.read

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.URLUtil
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.script.rhino.runScriptWithContext
import io.legado.app.base.BaseViewModel
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppConst.imagePathKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RssStar
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.TTS
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.webView.WebJsExtensions.Companion.JS_URL
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.rss.Rss
import io.legado.app.utils.ACache
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.writeBytes
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.util.Date


internal fun resolveRssReadTitle(
    intentTitle: String?,
    sourceName: String?,
    origin: String,
): String = intentTitle ?: sourceName ?: origin

internal sealed interface RssReadLoadTarget {
    data class CachedContent(val content: String) : RssReadLoadTarget
    data class RuleContent(val article: RssArticle, val rule: String) : RssReadLoadTarget
    data class Url(val url: String, val baseUrl: String) : RssReadLoadTarget
}

internal fun resolveRssReadLoadTarget(
    article: RssArticle?,
    historyLink: String,
    historyOrigin: String,
    ruleContent: String?,
): RssReadLoadTarget {
    val description = article?.description
    return when {
        article == null -> RssReadLoadTarget.Url(historyLink, historyOrigin)
        !description.isNullOrBlank() -> RssReadLoadTarget.CachedContent(description)
        !ruleContent.isNullOrBlank() -> RssReadLoadTarget.RuleContent(article, ruleContent)
        else -> RssReadLoadTarget.Url(article.link, article.origin)
    }
}


class ReadRssViewModel(application: Application) : BaseViewModel(application) {
    var rssSource: RssSource? = null
    var rssArticle: RssArticle? = null
    var tts: TTS? = null
    val contentLiveData = MutableLiveData<String>()
    val urlLiveData = MutableLiveData<AnalyzeUrl>()
    val htmlLiveData = MutableLiveData<String>()
    // 正文拉取 / 解析失败整页态：壳件据此渲染可点重试；不再把堆栈文本塞进 WebView 正文。
    val errorLiveData = MutableLiveData<String>()
    var rssStar: RssStar? = null
    val upTtsMenuData = MutableLiveData<Boolean>()
    val upStarMenuData = MutableLiveData<Boolean>()
    val upTitleData = MutableLiveData<String>()
    // 同源自流条目：供阅读页底部「上一篇 / 下一篇」定位邻项；只读 DAO 流，不新增写库业务。
    val neighborArticlesLiveData = MutableLiveData<List<RssArticle>>(emptyList())
    var headerMap: Map<String, String> = emptyMap()
    var origin: String? = null
    var hasPreloadJs = false

    fun initData(intent: Intent, success: (() -> Unit)? = null) {
        execute {
            val origin = intent.getStringExtra("origin") ?: return@execute
            this@ReadRssViewModel.origin = origin
            val link = intent.getStringExtra("link")
            rssSource = appDb.rssSourceDao.getByKey(origin)?.also {
                hasPreloadJs = !it.preloadJs.isNullOrBlank()
            }
            val title = resolveRssReadTitle(
                intentTitle = intent.getStringExtra("title"),
                sourceName = rssSource?.sourceName,
                origin = origin,
            )
            upTitleData.postValue(title)
            headerMap = runScriptWithContext {
                rssSource?.getHeaderMap() ?: emptyMap()
            }
            if (link != null) {
                rssStar = appDb.rssStarDao.get(origin, link)
                val sort = intent.getStringExtra("sort")
                rssArticle = rssStar?.toRssArticle()
                    ?: if (sort == null) {
                        appDb.rssArticleDao.getByLink(origin, link)
                    } else {
                        appDb.rssArticleDao.get(origin, link, sort)
                    }
                when (val target = resolveRssReadLoadTarget(
                    article = rssArticle,
                    historyLink = link,
                    historyOrigin = origin,
                    ruleContent = rssSource?.ruleContent,
                )) {
                    is RssReadLoadTarget.CachedContent -> {
                        contentLiveData.postValue(target.content)
                    }

                    is RssReadLoadTarget.RuleContent -> {
                        loadContent(target.article, target.rule)
                    }

                    is RssReadLoadTarget.Url -> {
                        loadUrl(target.url, target.baseUrl)
                    }
                }
                observeNeighbors()
            } else {
                val ruleContent = rssSource?.ruleContent
                val startHtml = intent.getStringExtra("startHtml")
                val openUrl = intent.getStringExtra("openUrl")
                if (startHtml != null) {
                    loadStartHtml(startHtml)
                } else if (ruleContent.isNullOrBlank() || rssSource?.singleUrl == true) {
                    loadUrl(openUrl, origin)
                } else if (openUrl != null) {
                    val rssArticle = appDb.rssArticleDao.getByLink(origin, openUrl) ?: RssArticle(
                        origin, title, title, link = openUrl)
                    loadContent(rssArticle, ruleContent)
                }
            }
        }.onSuccess {
            success?.invoke()
        }.onFinally {
            upStarMenuData.postValue(true)
        }
    }

    private suspend fun loadUrl(url: String?, baseUrl: String) {
        val analyzeUrl = AnalyzeUrl(
            mUrl = url ?: baseUrl,
            baseUrl = baseUrl,
            source = rssSource,
            coroutineContext = currentCoroutineContext(),
            hasLoginHeader = false
        )
        urlLiveData.postValue(analyzeUrl)
    }

    private fun loadContent(rssArticle: RssArticle, ruleContent: String) {
        val source = rssSource ?: return
        Rss.getContent(viewModelScope, rssArticle, ruleContent, source)
            .onSuccess(IO) { body ->
                rssArticle.description = body
                appDb.rssArticleDao.insert(rssArticle)
                rssStar?.let {
                    it.description = body
                    appDb.rssStarDao.insert(it)
                }
                this@ReadRssViewModel.rssArticle = rssArticle
                contentLiveData.postValue(body)
            }.onError {
                errorLiveData.postValue("加载正文失败：${it.localizedMessage ?: it.message ?: "未知错误"}")
            }
    }

    fun refresh(finish: () -> Unit) {
        val rssArticle = rssArticle ?: return finish.invoke()
        if (!rssArticle.description.isNullOrBlank()) {
            return finish.invoke()
        }
        val rssSource = rssSource ?: let {
            appCtx.toastOnUi("订阅源不存在")
            return finish.invoke()
        }
        val ruleContent = rssSource.ruleContent
        if (!ruleContent.isNullOrBlank()) {
            loadContent(rssArticle, ruleContent)
        } else {
            finish.invoke()
        }
    }

    /**
     * 订阅同源同分组条目流：按 `order desc` 与列表屏同一 DAO 查询；
     * 阅读页只据此算邻项下标，不写库、不复制条目缓存。条目为空（历史记录 / 单 URL 源）时邻项按钮置灰。
     */
    private fun observeNeighbors() {
        val origin = origin ?: return
        val sort = rssArticle?.sort ?: return
        viewModelScope.launch {
            appDb.rssArticleDao.flowByOriginSort(origin, sort).collect { list ->
                neighborArticlesLiveData.postValue(list)
            }
        }
    }

    fun favorite() {
        execute {
            rssStar?.let {
                appDb.rssStarDao.delete(it.origin, it.link)
                rssStar = null
            } ?: rssArticle?.toStar()?.let {
                appDb.rssStarDao.insert(it)
                rssStar = it
            }
        }.onSuccess {
            upStarMenuData.postValue(true)
        }
    }

    fun addFavorite() {
        execute {
            rssStar ?: rssArticle?.toStar()?.let {
                appDb.rssStarDao.insert(it)
                rssStar = it
            }
        }.onSuccess {
            upStarMenuData.postValue(true)
        }
    }

    fun updateFavorite() {
        execute {
            rssArticle?.toStar()?.let {
                appDb.rssStarDao.update(it)
                rssStar = it
            }
        }.onSuccess {
            upStarMenuData.postValue(true)
        }
    }

    fun delFavorite() {
        execute {
            rssStar?.let {
                appDb.rssStarDao.delete(it.origin, it.link)
                rssStar = null
            }
        }.onSuccess {
            upStarMenuData.postValue(true)
        }
    }

    fun saveImage(webPic: String?, uri: Uri) {
        webPic ?: return
        execute {
            val fileName = "${AppConst.fileNameFormat.format(Date(System.currentTimeMillis()))}.jpg"
            val byteArray = webData2bitmap(webPic) ?: throw NoStackTraceException("NULL")
            uri.writeBytes(context, fileName, byteArray)
        }.onError {
            ACache.get().remove(imagePathKey)
            context.toastOnUi("保存图片失败:${it.localizedMessage}")
        }.onSuccess {
            context.toastOnUi("保存成功")
        }
    }

    private suspend fun webData2bitmap(data: String): ByteArray? {
        return if (URLUtil.isValidUrl(data)) {
            okHttpClient.newCallResponseBody {
                url(data)
            }.bytes()
        } else {
            Base64.decode(data.split(",").toTypedArray()[1], Base64.DEFAULT)
        }
    }

    /**
     * 壳基样式：绢帛纸底 / 墨色正文 / 宋体族 / 1.75 行高 / 正文图全宽自适应 + 16dp 圆角 + 绢帛
     * 占位底。色值只从 [InkTokens] 取运行时换算，不在此处新造 hex；源自带 style 后写，覆盖冲突项。
     */
    private val shellBodyStyle: String by lazy {
        val paper = tokenHex(InkTokens.BG_PAGE)
        val ink = tokenHex(InkTokens.TEXT_PRIMARY)
        val surface = tokenHex(InkTokens.BG_SURFACE)
        "body{background-color:$paper;color:$ink;font-family:serif;-webkit-text-size-adjust:100%;" +
            "line-height:1.75;word-wrap:break-word;height:auto;max-width:100%;width:auto;}" +
            "img{max-width:100% !important;width:auto;height:auto;border-radius:16px;display:block;" +
            "margin:10px auto;background-color:$surface;}" +
            "video{object-fit:fill;max-width:100% !important;width:auto;height:auto;}"
    }

    private fun tokenHex(color: Color): String =
        "#%06X".format(color.toArgb() and 0xFFFFFF)

    fun clHtml(content: String, style: String?): String {
        val htmlBuilder = StringBuilder(content.length + JS_URL.length + 200)
        if (hasPreloadJs) {
            val headIndex = content.indexOf("<head>")
            if (headIndex >= 0) {
                htmlBuilder.append(content, 0, headIndex + 6)
                htmlBuilder.append(JS_URL)
                htmlBuilder.append(content, headIndex + 6, content.length)
            } else {
                htmlBuilder.append("<head>").append(JS_URL).append("</head>")
                htmlBuilder.append(content)
            }
        } else {
            htmlBuilder.append(content)
        }
        val mergedStyle = if (style.isNullOrBlank()) shellBodyStyle else shellBodyStyle + style
        val styleEndIndex = htmlBuilder.indexOf("</style>")
        return if (styleEndIndex >= 0) {
            // 源自带 style 块：壳基规则插到该块闭合标签之前，源规则后写覆盖冲突项。
            htmlBuilder.insert(styleEndIndex, "<style>$mergedStyle</style>").toString()
        } else {
            val headEndIndex = htmlBuilder.indexOf("</head>")
            if (headEndIndex >= 0) {
                htmlBuilder.insert(headEndIndex, "<style>$mergedStyle</style>").toString()
            } else {
                htmlBuilder.insert(0, "<style>$mergedStyle</style>").toString()
            }
        }
    }

    private fun loadStartHtml(startHtml: String) {
        val source = rssSource ?: return
        execute {
            val javascript = rssSource?.startJs
            var processedHtml = if (!javascript.isNullOrBlank()) {
                val bodyEndIndex = startHtml.indexOf("</body>")
                if (bodyEndIndex >= 0) {
                    StringBuilder(startHtml.length + javascript.length + 20)
                        .append(startHtml, 0, bodyEndIndex)
                        .append("<script>$javascript</script>")
                        .append(startHtml, bodyEndIndex, startHtml.length)
                        .toString()
                } else {
                    StringBuilder(startHtml.length + javascript.length + 25)
                        .append("<body>")
                        .append(startHtml)
                        .append("<script>$javascript</script>")
                        .append("</body>")
                        .toString()
                }
            } else {
                startHtml
            }
            processedHtml = clHtml(processedHtml, source.startStyle ?: source.style)
            htmlLiveData.postValue(processedHtml)
        }
    }

    @Synchronized
    fun readAloud(text: String) {
        if (tts == null) {
            tts = TTS().apply {
                setSpeakStateListener(object : TTS.SpeakStateListener {
                    override fun onStart() {
                        upTtsMenuData.postValue(true)
                    }

                    override fun onDone() {
                        upTtsMenuData.postValue(false)
                    }
                })
            }
        }
        tts?.speak(text)
    }

    override fun onCleared() {
        super.onCleared()
        tts?.clearTts()
    }

}

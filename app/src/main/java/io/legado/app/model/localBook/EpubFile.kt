package io.legado.app.model.localBook

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isEpub
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ImageProvider
import io.legado.app.utils.FileUtils
import io.legado.app.utils.HtmlFormatter
import io.legado.app.utils.encodeURI
import io.legado.app.utils.isXml
import io.legado.app.utils.printOnDebug
import me.ag2s.epublib.domain.EpubBook
import me.ag2s.epublib.domain.Resource
import me.ag2s.epublib.domain.TOCReference
import me.ag2s.epublib.epub.EpubReader
import me.ag2s.epublib.util.zip.AndroidZipFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.select.Elements
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.Charset

class EpubFile(var book: Book) : AutoCloseable {

    companion object : BaseLocalBookParse {
        private val cache = CloseableCache<EpubFile>()

        /**
         * 按书复用的插图索引缓存：key 取 [Book.bookUrl]（书籍主键，与既有 [cache]
         * 复用口径 `openedBookUrl == book.bookUrl` 一致），同书重复请求不再重解压 / 重遍历。
         */
        private var cachedEpubIndex: CachedEpubIndex? = null

        private data class CachedEpubIndex(val bookUrl: String, val index: EpubImageIndex)

        @Synchronized
        private fun getEFile(book: Book): EpubFile {
            return cache.getOrCreate(
                matches = { it.openedBookUrl == book.bookUrl },
                create = { EpubFile(book) },
            ).also { it.book = book }
        }

        /**
         * 取整书插图索引（X83）。
         *
         * 按书复用：同一 [Book.bookUrl] 重复请求命中索引缓存，不重复遍历章节 XHTML；
         * 底层 EpubFile 实例仍由既有 [cache] 复用。失败收口到 [EpubImageIndexResult] 各分支，不抛异常。
         */
        @Synchronized
        fun getEpubImageIndex(book: Book): EpubImageIndexResult {
            if (!book.isEpub) return EpubImageIndexResult.NotEpub
            cachedEpubIndex?.let { cached ->
                if (cached.bookUrl == book.bookUrl) {
                    return EpubImageIndexResult.Ready(cached.index)
                }
            }
            val file = getEFile(book)
            val opened = runCatching { file.epubBook }.getOrNull()
            if (opened == null) {
                return classifyOpenFailure(file.lastReadFailure)
            }
            val index = runCatching { EpubImageExtractor.extract(opened) }.getOrElse {
                return EpubImageIndexResult.ReadFailed(it)
            }
            cachedEpubIndex = CachedEpubIndex(book.bookUrl, index)
            return EpubImageIndexResult.Ready(index)
        }

        /**
         * 按 resolvedHref 把包内图片接入既有图片缓存链路（X83）。
         *
         * 链路：本入口 → [ImageProvider.cacheImage] → 对 EPUB 回环既有 [getImage] 取字节流，
         * 落盘到 `book_cache/<书目录>/images`；包内未命中 / 流为空收口到 [EpubImageCacheResult.NotFound]。
         */
        suspend fun cacheEpubImage(book: Book, resolvedHref: String): EpubImageCacheResult {
            if (!book.isEpub || resolvedHref.isBlank()) {
                return EpubImageCacheResult.NotFound
            }
            val file = try {
                ImageProvider.cacheImage(book, resolvedHref, null)
            } catch (_: Throwable) {
                return EpubImageCacheResult.NotFound
            }
            return if (file.exists() && file.length() > 0L) {
                EpubImageCacheResult.Cached(file)
            } else {
                EpubImageCacheResult.NotFound
            }
        }

        /** 打开失败分类：文件缺失 / 描述符打不开归 [EpubImageIndexResult.BookMissing]，其余归 [EpubImageIndexResult.ReadFailed]。 */
        @Synchronized
        private fun classifyOpenFailure(failure: Throwable?): EpubImageIndexResult {
            val isMissing = when (failure) {
                is FileNotFoundException -> true
                is NoStackTraceException ->
                    failure.message?.contains("不存在") == true
                else -> failure?.cause is FileNotFoundException
            }
            return if (isMissing) {
                EpubImageIndexResult.BookMissing(failure)
            } else {
                EpubImageIndexResult.ReadFailed(failure)
            }
        }

        @Synchronized
        override fun getChapterList(book: Book): ArrayList<BookChapter> {
            return getEFile(book).getChapterList()
        }

        @Synchronized
        fun getToc(book: Book): List<EpubTocNode> =
            epubTocNodes(getEFile(book).epubBook?.tableOfContents?.tocReferences.orEmpty())

        @Synchronized
        override fun getContent(book: Book, chapter: BookChapter): String? {
            return getEFile(book).getContent(chapter)
        }

        @Synchronized
        fun repairCachedContent(book: Book, chapter: BookChapter, content: String): String =
            getEFile(book).repairCachedContent(chapter, content)

        @Synchronized
        override fun getImage(
            book: Book,
            href: String
        ): InputStream? {
            return getEFile(book).getImage(href)
        }

        @Synchronized
        override fun upBookInfo(book: Book) {
            return getEFile(book).upBookInfo()
        }

        @Synchronized
        fun clear() {
            cachedEpubIndex = null
            cache.clear()
        }

        @Synchronized
        fun clear(bookUrl: String) {
            cachedEpubIndex?.let { if (it.bookUrl == bookUrl) cachedEpubIndex = null }
            cache.clearIf { it.openedBookUrl == bookUrl }
        }
    }

    private val openedBookUrl = book.bookUrl

    private var mCharset: Charset = Charset.defaultCharset()

    /**
     *持有引用，避免被回收
     */
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var zipFile: AndroidZipFile? = null
    private var readingBoundaries: Map<String, BookChapter>? = null
    private val checkedContentCaches = HashSet<String>()

    /** 最近一次解压 / 解析失败原因；成功打开后清空，供索引入口区分文件缺失与包损坏。 */
    private var lastReadFailure: Throwable? = null

    private var epubBook: EpubBook? = null
        get() {
            if (field == null || fileDescriptor == null) {
                field = readEpub()
            }
            return field
        }
    private var epubBookContents: List<Resource>? = null
        get() {
            if (field == null || fileDescriptor == null) {
                field = epubBook?.contents
            }
            return field
        }

    init {
        upBookCover(true)
    }

    /**
     * 重写epub文件解析代码，直接读出压缩包文件生成Resources给epublib，这样的好处是可以逐一修改某些文件的格式错误
     */
    private fun readEpub(): EpubBook? {
        lastReadFailure = null
        return kotlin.runCatching {
            close()
            val descriptor = BookHelp.getBookPFD(book)
                ?: throw NoStackTraceException("本地书籍文件不存在或无法打开")
            descriptor.let {
                val openedZip = try {
                    AndroidZipFile(it, book.originName)
                } catch (error: Throwable) {
                    it.close()
                    throw error
                }
                fileDescriptor = it
                zipFile = openedZip
                EpubReader().readEpubLazy(openedZip, "utf-8")
            }
        }.onFailure {
            lastReadFailure = it
            close()
            AppLog.put("读取Epub文件失败\n${it.localizedMessage}", it)
            it.printOnDebug()
        }.getOrThrow()
    }

    private fun readingBoundary(chapter: BookChapter): BookChapter {
        if (readingBoundaries == null) getChapterList()
        return readingBoundaries?.get(chapter.url) ?: chapter
    }

    private fun repairCachedContent(chapter: BookChapter, content: String): String {
        val boundary = readingBoundary(chapter)
        if (!checkedContentCaches.add(chapter.url)) return content
        val changedBoundary = boundary.startFragmentId != chapter.startFragmentId ||
            boundary.endFragmentId != chapter.endFragmentId ||
            boundary.getVariable("nextUrl") != chapter.getVariable("nextUrl")
        val crossResourceFragment = !chapter.endFragmentId.isNullOrBlank() &&
            chapter.url.substringBeforeLast("#") != chapter.getVariable("nextUrl").substringBeforeLast("#")
        if (!changedBoundary && !crossResourceFragment) return content
        // Only replace an unchanged output of the old reader. A user's edited text wins.
        if (content != getContent(chapter, legacyBoundary = true)) return content
        return getContent(chapter) ?: content
    }

    private fun getContent(chapter: BookChapter, legacyBoundary: Boolean = false): String? {
        /*获取当前章节文本*/
        val contents = epubBookContents ?: return null
        val boundary = if (legacyBoundary) chapter else readingBoundary(chapter)
        val nextChapterFirstResourceHref = boundary.getVariable("nextUrl").substringBeforeLast("#")
        val currentChapterFirstResourceHref = chapter.url.substringBeforeLast("#")
        val isLastChapter = nextChapterFirstResourceHref.isBlank()
        val startFragmentId = boundary.startFragmentId
        val endFragmentId = boundary.endFragmentId
        val elements = Elements()
        var findChapterFirstSource = false
        val includeNextChapterResource = !endFragmentId.isNullOrBlank()
        /*一些书籍依靠href索引的resource会包含多个章节，需要依靠fragmentId来截取到当前章节的内容*/
        /*注:这里较大增加了内容加载的时间，所以首次获取内容后可存储到本地cache，减少重复加载*/
        for (res in contents) {
            if (!findChapterFirstSource) {
                if (currentChapterFirstResourceHref != res.href) continue
                findChapterFirstSource = true
                // 第一个xhtml文件
                elements.add(
                    getBody(res, startFragmentId,
                        endFragmentId.takeIf { legacyBoundary || currentChapterFirstResourceHref == nextChapterFirstResourceHref })
                )
                // 不是最后章节 且 已经遍历到下一章节的内容时停止
                if (!isLastChapter && res.href == nextChapterFirstResourceHref) break
                continue
            }
            if (nextChapterFirstResourceHref != res.href) {
                // 其余部分
                elements.add(getBody(res, null, null))
            } else {
                // 下一章节的第一个xhtml
                if (includeNextChapterResource) {
                    //有Fragment 则添加到上一章节
                    elements.add(getBody(res, null, endFragmentId))
                }
                break
            }
        }
        //title标签中的内容不需要显示在正文中，去除
        elements.select("title").remove()
        elements.select("[style*=display:none]").remove()
        elements.select("img[src=\"cover.jpeg\"]").forEachIndexed { i, it ->
            if (i > 0) it.remove()
        }
        elements.select("img").forEach {
            if (it.attributesSize() <= 1) {
                return@forEach
            }
            val src = it.attr("src")
            it.clearAttributes()
            it.attr("src", src)
        }
        val tag = Book.rubyTag
        if (book.getDelTag(tag)) {
            elements.select("rp, rt").remove()
        }
        val html = elements.outerHtml()
        return HtmlFormatter.formatKeepImg(html)
    }

    private fun getBody(res: Resource, startFragmentId: String?, endFragmentId: String?): Element {
        /**
         * <image width="1038" height="670" xlink:href="..."/>
         * ...titlepage.xhtml
         * 大多数epub文件的封面页都会带有cover，可以一定程度上解决封面读取问题
         */
        if (res.href.contains("titlepage.xhtml") ||
            res.href.contains("cover")
        ) {
            return Jsoup.parseBodyFragment("<img src=\"cover.jpeg\" />")
        }

        // Jsoup可能会修复不规范的xhtml文件 解析处理后再获取
        var bodyElement = Jsoup.parse(String(res.data, mCharset)).body()
        bodyElement.children().run {
            select("script").remove()
            select("style").remove()
        }
        // 获取body对应的文本
        var bodyString = bodyElement.outerHtml()
        val originBodyString = bodyString
        /**
         * 某些xhtml文件 章节标题和内容不在一个节点或者不是兄弟节点
         * <div>
         *    <a class="mulu1>目录1</a>
         * </div>
         * <p>....</p>
         * <div>
         *    <a class="mulu2>目录2</a>
         * </div>
         * <p>....</p>
         * 先找到FragmentId对应的Element 然后直接截取之间的html
         */
        if (!startFragmentId.isNullOrBlank()) {
            bodyElement.getElementById(startFragmentId)?.outerHtml()?.let {
                val tagStart = it.substringBefore("\n")
                bodyString = tagStart + bodyString.substringAfter(tagStart)
            }
        }
        if (!endFragmentId.isNullOrBlank() && endFragmentId != startFragmentId) {
            bodyElement.getElementById(endFragmentId)?.outerHtml()?.let {
                val tagStart = it.substringBefore("\n")
                bodyString = bodyString.substringBefore(tagStart)
            }
        }
        //截取过再重新解析
        if (bodyString != originBodyString) {
            bodyElement = Jsoup.parse(bodyString).body()
        }
        /*选择去除正文中的H标签，部分书籍标题与阅读标题重复待优化*/
        val tag = Book.hTag
        if (book.getDelTag(tag)) {
            bodyElement.run {
                select("h1, h2, h3, h4, h5, h6").remove()
            }
        }
        bodyElement.select("image").forEach {
            it.tagName("img", Parser.NamespaceHtml)
            it.attr("src", it.attr("xlink:href"))
        }
        bodyElement.select("img").forEach {
            val src = it.attr("src").trim().encodeURI()
            val href = res.href.encodeURI()
            val resolvedHref = URLDecoder.decode(URI(href).resolve(src).toString(), "UTF-8")
            it.attr("src", resolvedHref)
        }
        return bodyElement
    }

    private fun getImage(href: String): InputStream? {
        val decoded = runCatching { URLDecoder.decode(href, "UTF-8") }.getOrDefault(href)
        // 封面合成柄：正文把封面页改写为 cover.jpeg（见 getBody），取声明封面资源。
        if (decoded == "cover.jpeg") return epubBook?.coverImage?.inputStream
        val resources = epubBook?.resources ?: return null
        // 清单精确命中 → 复用 X73 容错阶梯（前缀 / 大小写 / 后缀路径兜底），
        // 包内真实封面文件（cover.jpg / cover.png 等）按其包内 href 走同一条取流路径。
        val hit = resources.getByHref(decoded) ?: EpubImagePathResolver.lookup(decoded, resources)
        return hit?.inputStream
    }

    private fun upBookCover(fastCheck: Boolean = false) {
        try {
            epubBook?.let {
                if (book.coverUrl.isNullOrEmpty()) {
                    book.coverUrl = LocalBook.getCoverPath(book)
                }
                if (fastCheck && File(book.coverUrl!!).exists()) {
                    return
                }
                /*部分书籍DRM处理后，封面获取异常，待优化*/
                it.coverImage?.inputStream?.use { input ->
                    val cover = BitmapFactory.decodeStream(input)
                    val out = FileOutputStream(FileUtils.createFileIfNotExist(book.coverUrl!!))
                    cover.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    out.flush()
                    out.close()
                } ?: AppLog.putDebug("Epub: 封面获取为空. path: ${book.bookUrl}")
            }
        } catch (e: Exception) {
            AppLog.put("加载书籍封面失败\n${e.localizedMessage}", e)
            e.printOnDebug()
        }
    }

    private fun upBookInfo() {
        if (epubBook == null) {
            cache.clearIf { it === this }
            book.intro = "书籍导入异常"
        } else {
            upBookCover()
            val metadata = epubBook!!.metadata
            book.name = metadata.firstTitle
            if (book.name.isEmpty()) {
                book.name = book.originName.replace(".epub", "")
            }

            if (metadata.authors.isNotEmpty()) {
                val author =
                    metadata.authors[0].toString().replace("^, |, $".toRegex(), "")
                book.author = author
            }
            if (metadata.descriptions.isNotEmpty()) {
                val desc = metadata.descriptions[0]
                book.intro = if (desc.isXml()) {
                    Jsoup.parse(metadata.descriptions[0]).text()
                } else {
                    desc
                }
            }
        }
    }

    private fun getChapterList(): ArrayList<BookChapter> {
        val chapterList = ArrayList<BookChapter>()
        epubBook?.let { eBook ->
            val refs = eBook.tableOfContents.tocReferences
            if (refs == null || refs.isEmpty()) {
                AppLog.putDebug("Epub: NCX file parse error, check the file: ${book.bookUrl}")
                val spineReferences = eBook.spine.spineReferences
                var i = 0
                val size = spineReferences.size
                while (i < size) {
                    val resource = spineReferences[i].resource
                    var title = resource.title
                    if (TextUtils.isEmpty(title)) {
                        try {
                            val doc =
                                Jsoup.parse(String(resource.data, mCharset))
                            val elements = doc.getElementsByTag("title")
                            if (elements.isNotEmpty()) {
                                title = elements[0].text()
                            }
                        } catch (e: IOException) {
                            // 标题正文解析失败：保留空标题继续走 spine 兜底，不中断目录装配；
                            // 对齐本文件其它 catch 口径，AppLog 留痕并在调试期打印栈，不再只走 printStackTrace。
                            AppLog.put("Epub: spine 资源标题解析失败\n${e.localizedMessage}", e)
                            e.printOnDebug()
                        }
                    }
                    val chapter = BookChapter()
                    chapter.index = i
                    chapter.bookUrl = book.bookUrl
                    chapter.url = resource.href
                    if (i == 0 && title.isEmpty()) {
                        chapter.title = "封面"
                    } else {
                        chapter.title = title
                    }
                    chapterList.lastOrNull()?.putVariable("nextUrl", chapter.url)
                    chapterList.add(chapter)
                    i++
                }
            } else {
                parseFirstPage(chapterList, refs)
                parseMenu(chapterList, refs)
            }
        }
        // Multiple navigation labels may point to the same content. Keep the established
        // reading identities, and link boundaries between actual, distinct resources only.
        val readingChapters = ArrayList(chapterList.distinctBy { it.url })
        readingChapters.forEachIndexed { index, chapter ->
            chapter.index = index
            val next = readingChapters.getOrNull(index + 1)
            chapter.endFragmentId = next?.startFragmentId
            chapter.putVariable("nextUrl", next?.url)
        }
        getWordCount(readingChapters, book)
        readingBoundaries = readingChapters.associate { it.url to it.copy() }
        return readingChapters
    }

    /*获取书籍起始页内容。部分书籍第一章之前存在封面，引言，扉页等内容*/
    /*tile获取不同书籍风格杂乱，格式化处理待优化*/
    private fun parseFirstPage(
        chapterList: ArrayList<BookChapter>,
        refs: List<TOCReference>?
    ) {
        val contents = epubBook?.contents
        if (epubBook == null || contents == null || refs == null) return
        val firstHref = epubTocNodes(refs).firstOrNull { it.href != null }?.href ?: return
        var i = 0
        while (i < contents.size) {
            val content = contents[i]
            if (!content.mediaType.toString().contains("htm")) {
                i++
                continue
            }
            /**
             * 检索到第一章href停止
             * completeHref可能有fragment(#id) 必须去除
             * fix https://github.com/gedoor/legado/issues/1932
             */
            if (firstHref.substringBeforeLast("#") == content.href) break
            val chapter = BookChapter()
            var title = content.title
            if (TextUtils.isEmpty(title)) {
                val elements = Jsoup.parse(
                    String(epubBook!!.resources.getByHref(content.href).data, mCharset)
                ).getElementsByTag("title")
                title =
                    if (elements.isNotEmpty() && elements[0].text().isNotBlank())
                        elements[0].text()
                    else
                        "--卷首--"
            }
            chapter.bookUrl = book.bookUrl
            chapter.title = title
            chapter.url = content.href
            chapter.startFragmentId =
                if (content.href.substringAfter("#") == content.href) null
                else content.href.substringAfter("#")

            chapterList.lastOrNull()?.endFragmentId = chapter.startFragmentId
            chapterList.lastOrNull()?.putVariable("nextUrl", chapter.url)
            chapterList.add(chapter)
            i++
        }
    }

    private fun parseMenu(
        chapterList: ArrayList<BookChapter>,
        refs: List<TOCReference>?,
    ) {
        refs?.forEach { ref ->
            if (ref.resource != null) {
                val chapter = BookChapter()
                chapter.bookUrl = book.bookUrl
                chapter.title = ref.title
                chapter.url = ref.completeHref
                chapter.startFragmentId = ref.fragmentId
                chapter.isVolume = !ref.children.isNullOrEmpty()
                chapterList.add(chapter)
            }
            if (ref.children != null && ref.children.isNotEmpty()) {
                parseMenu(chapterList, ref.children)
            }
        }
    }


    override fun close() {
        readingBoundaries = null
        checkedContentCaches.clear()
        epubBookContents = null
        epubBook = null
        val openedZip = zipFile
        val descriptor = fileDescriptor
        zipFile = null
        fileDescriptor = null
        kotlin.runCatching {
            if (openedZip != null) {
                openedZip.close()
            } else {
                descriptor?.close()
            }
        }.onFailure {
            kotlin.runCatching { descriptor?.close() }
            it.printOnDebug()
        }
    }

    private fun getWordCount(list: ArrayList<BookChapter>, book: Book) {
        if (!AppConfig.tocCountWords) {
            return
        }
        val chapterList = appDb.bookChapterDao.getChapterList(book.bookUrl)
        if (chapterList.isNotEmpty()) {
            val map = chapterList.associateBy({ it.getFileName() }, { it.wordCount })
            for (bookChapter in list) {
                val wordCount = map[bookChapter.getFileName()]
                if (wordCount != null) {
                    bookChapter.wordCount = wordCount
                }
            }
        }
    }

}

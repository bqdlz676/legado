package io.legado.app.model.bookshelf

import android.net.Uri
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isLocal
import io.legado.app.help.data.DataAssets
import io.legado.app.help.data.PackMissingHints
import io.legado.app.model.localBook.LocalBook
import io.legado.app.utils.GSON
import splitties.init.appCtx
import java.io.File

/**
 * 内置公版古籍装机导入器：把 `_catalog.tsv` 准入条目落成既有 `books` 表的 [Book] 记录，
 * 正文走既有数据包 / 内置资产链（[DataAssets]：包优先、内置回落），不另建书表、不另造正文存储。
 *
 * 唯一键（幂等判重）：`bookUrl = bundled://books/<file>`；`file` 在目录内唯一（目录清单校验）。
 * 兜底判重再按 `originName = file` 查既有记录，跨进程 / 旧导入记录也能命中，不重复落书。
 *
 * 两态口径：
 * - **可读（ready）**：正文在场（包内或内置精选）→ 铺到私有目录后走既有 [LocalBook.importFile]
 *   接入本地阅读链，章节由本地链生成并落 `book_chapters`；
 * - **待装（pending）**：正文取不到 → 只落元数据记录，**不写任何空章节**；记录里带归属包 id，
 *   书架 / 详情给「补齐」入口，经 [PackMissingHints] 跳数据馆补对应数据包。
 *
 * 失败口径：单条读不到 / 导入失败只记 [AppLog] 并回落待装态，不中断整批；清单缺件时批次落空。
 */
object BundledBooksImporter {

    /** bookUrl 前缀：标识内置装机记录，与本地文件路径 / 网络书源 URL 区分。 */
    private const val URL_PREFIX = "bundled://books/"

    /** 全库数据包 / 内置 books 目录名。 */
    private const val DIR_PACK = "books"

    /** APK 内置精选目录名（P0 随包携带）。 */
    private const val DIR_BUNDLED = "books_bundled"

    // ── variable JSON 键位（与阅读链 / 其它来源不共用变量名） ──
    private const val VAR_BUNDLED = "bundled"
    private const val VAR_READY = "ready"
    private const val VAR_PACK = "packId"
    private const val VAR_FILE = "catalogFile"
    private const val VAR_LANGUAGE = "language"

    /** 单条失败样例：文件名 + 收口原因；面板失败桶附前几条样例，不把失败吞成待装。 */
    data class FailureSample(
        val file: String,
        val reason: String,
    )

    /** 批次失败样例最多上屏条数：其余失败仍计进 [InstallSummary.failed]，只不逐条展开。 */
    private const val MAX_FAILURE_SAMPLES = 8

    /** 装机结果摘要：已装（可读落库）/ 待装（正文未就位）/ 失败（批内异常收口）三桶真数 + 失败样例。 */
    data class InstallSummary(
        val eligible: Int,
        val ready: Int,
        val pending: Int,
        val failed: Int,
        val failures: List<FailureSample>,
        val skippedIneligible: Int,
    )

    /** 由目录文件名生成唯一 bookUrl。 */
    fun bookUrlOf(file: String): String = URL_PREFIX + file

    /** 记录是否为「待装」态：内置标记且正文尚未就位。 */
    fun isPending(book: Book): Boolean =
        book.variableMap[VAR_BUNDLED] == "1" && book.variableMap[VAR_READY] != "1"

    /** 待装记录归属的数据包 id；定位不到时返 null（数据馆页展示全量即可）。 */
    fun pendingPackId(book: Book): String? =
        book.variableMap[VAR_PACK]?.takeIf { it.isNotBlank() }

    /** 正文是否在场：全库包 / 内置 books 目录，或内置精选目录。 */
    fun bodyAvailable(file: String): Boolean =
        DataAssets.exists("$DIR_PACK/$file") || DataAssets.exists("$DIR_BUNDLED/$file")

    /**
     * 批量装机：准入条目逐条判重落库；可读条目铺正文并生成章节，缺件条目落待装态。
     * 在线程上由调用方收口到 IO；本函数内部不切线程。
     */
    fun installAll(entries: List<BundledBookEntry>): InstallSummary {
        val usedPairs = HashSet<Pair<String, String>>()
        var ready = 0
        var pending = 0
        var failed = 0
        val failures = ArrayList<FailureSample>()
        entries.forEach { entry ->
            val outcome = runCatching { upsert(entry, usedPairs) }
            val result = outcome.getOrNull()
            val error = outcome.exceptionOrNull()
            when {
                error != null -> {
                    failed++
                    failures += FailureSample(entry.file, error.message ?: error.javaClass.simpleName)
                }
                result is UpsertOutcome.Failed -> {
                    failed++
                    failures += FailureSample(entry.file, result.reason)
                }
                result is UpsertOutcome.Pending -> pending++
                result is UpsertOutcome.Ready -> {
                    // 章节落地失败不丢记录：样例进失败清单，记录仍计已装，待详情 / 阅读链懒生成。
                    runCatching { materializeChapters(result.book) }
                        .onFailure {
                            failures += FailureSample(
                                entry.file,
                                "章节落地失败：${it.message ?: it.javaClass.simpleName}",
                            )
                        }
                    ready++
                }
                else -> {
                    failed++
                    failures += FailureSample(entry.file, "落库结果为空")
                }
            }
        }
        return InstallSummary(
            eligible = entries.size,
            ready = ready,
            pending = pending,
            failed = failed,
            failures = failures.take(MAX_FAILURE_SAMPLES),
            skippedIneligible = 0, // 准入过滤在上层完成；此处计数留作批次核对
        )
    }

    /** 判重落库结果：已接阅读链 / 待装元数据 / 批内失败（原因收口，不丢记录）。 */
    private sealed class UpsertOutcome {
        data class Ready(val book: Book) : UpsertOutcome()
        data class Pending(val book: Book) : UpsertOutcome()
        data class Failed(val reason: String) : UpsertOutcome()
    }

    /**
     * 单条判重落库。已有记录（按 bookUrl 或文件名命中）直接返回，不覆盖阅读进度 / 自定义封面。
     * 正文在场则接本地阅读链；不在场则落待装元数据记录；在场却导入失败收口为失败桶。
     */
    private fun upsert(entry: BundledBookEntry, usedPairs: MutableSet<Pair<String, String>>): UpsertOutcome {
        val bookUrl = bookUrlOf(entry.file)
        appDb.bookDao.getBook(bookUrl)?.let { return UpsertOutcome.Ready(it) }
        appDb.bookDao.getBookByFileName(entry.file)?.let { return UpsertOutcome.Ready(it) }

        val ready = bodyAvailable(entry.file)
        val name = resolveName(entry.title, entry.author, usedPairs)
        val meta = buildMeta(entry, name, ready)

        if (!ready) {
            // 待装：只落元数据，不写章节行；正文补齐后由 refreshReadiness 转可读态。
            appDb.bookDao.insertIgnore(meta)
            return UpsertOutcome.Pending(meta)
        }

        val imported = importReady(entry, meta) ?: run {
            AppLog.put("内置古籍正文读不到，回落待装：${entry.file}")
            appDb.bookDao.insertIgnore(meta)
            return UpsertOutcome.Failed("正文在场但导入链读不到正文，回落待装元数据")
        }
        return UpsertOutcome.Ready(imported)
    }

    /**
     * 可读条目正文落地：铺私有目录后走既有本地导入链，meta 作为预览册带入目录元数据。
     * 正文缺失 / 导入异常返 null，由调用方回落待装。
     */
    private fun importReady(entry: BundledBookEntry, meta: Book): Book? {
        val body = ensureBodyCopied(entry.file) ?: return null
        return runCatching { LocalBook.importFile(Uri.fromFile(body), meta) }.getOrNull()
    }

    /**
     * 可读条目章节落地：本地链分章后写入 `book_chapters`；已有章节不重复删写。
     * 分章异常 / 空目录不落空章节，留待详情页打开时由本地链再生成。
     */
    fun materializeChapters(book: Book) {
        if (!book.isLocal) return
        if (appDb.bookChapterDao.getChapterCount(book.bookUrl) > 0) return
        val chapters = runCatching { LocalBook.getChapterList(book) }.getOrNull() ?: return
        if (chapters.isEmpty()) return
        appDb.bookChapterDao.delByBook(book.bookUrl)
        appDb.bookChapterDao.insert(*chapters.toTypedArray())
    }

    /**
     * 就绪度刷新：数据包补装后，待装条目正文转可读；反之正文丢失转待装（章节缓存保留，不删用户阅读痕迹）。
     * 由启动后台链 / 手动重装后调用，逐条收口异常，不中断整批。
     */
    fun refreshReadiness() {
        val bundled = appDb.bookDao.all.filter { it.variableMap[VAR_BUNDLED] == "1" }
        bundled.forEach { book ->
            runCatching {
                val ready = bodyAvailable(book.originName)
                val wasReady = book.variableMap[VAR_READY] == "1"
                if (ready == wasReady) return@runCatching
                val entry = catalogEntryOf(book)
                if (ready) {
                    // 补装到位：重走本地导入链，章节落到本地阅读记录上。
                    val imported = importReady(entry, buildMeta(entry, book.name, true)) ?: book
                    appDb.bookDao.update(imported)
                    materializeChapters(imported)
                } else {
                    book.variable = variableJson(entry, false)
                    appDb.bookDao.update(book)
                }
            }.onFailure { AppLog.put("内置古籍就绪度刷新失败：${book.name}", it) }
        }
    }

    /** 待装条目「补齐」出口：跳数据馆并带上归属包 id；发布失败不抛到阅读链。 */
    fun requestFill(book: Book) {
        PackMissingHints.requestOpenDataStore(
            pendingPackId(book),
            "《${book.name}》正文待装，请补齐对应古籍数据包",
        )
    }

    /** 正文铺到私有 books 目录；已存在且非空原样保留，不重复覆盖。返回可读文件，缺件返 null。 */
    private fun ensureBodyCopied(file: String): File? {
        val dir = File(appCtx.filesDir, DIR_PACK)
        if (!dir.exists()) dir.mkdirs()
        val out = File(dir, file)
        if (out.exists() && out.length() > 0L) return out
        val ins = DataAssets.open("$DIR_PACK/$file")
            ?: DataAssets.open("$DIR_BUNDLED/$file")
            ?: return null
        ins.use { stream ->
            out.outputStream().use { o -> stream.copyTo(o) }
        }
        return out
    }

    /** 落库元数据：书名 / 作者 / 分类 / 简介 / 变量；不参与联网更新。 */
    private fun buildMeta(entry: BundledBookEntry, name: String, ready: Boolean): Book = Book(
        bookUrl = bookUrlOf(entry.file),
        origin = BookType.localTag,
        originName = entry.file,
        name = name,
        author = entry.author,
        kind = entry.edition.ifBlank { null },
        intro = composeIntro(entry),
        type = BookType.text or BookType.local,
        canUpdate = false,
        variable = variableJson(entry, ready),
    )

    /** 书名 + 作者唯一对撞时加序号后缀，避免 (name, author) 唯一索引顶替先落记录。 */
    private fun resolveName(title: String, author: String, used: MutableSet<Pair<String, String>>): String {
        var name = title
        var suffix = 2
        while (!used.add(name to author)) {
            name = "$title ($suffix)"
            suffix++
        }
        return name
    }

    /** 简介拼装：底本 / 许可 / 来源 / 语言 / 字数，空字段不留下空行。 */
    private fun composeIntro(entry: BundledBookEntry): String {
        val lines = mutableListOf<String>()
        if (entry.edition.isNotBlank()) lines += "底本：${entry.edition}"
        if (entry.license.isNotBlank()) lines += "许可：${entry.license}"
        if (entry.source.isNotBlank()) lines += "来源：${entry.source}"
        if (entry.language.isNotBlank()) lines += "语言：${entry.language}"
        if (entry.chars > 0) lines += "字数：${entry.chars}"
        return lines.joinToString("\n")
    }

    /** 记录变量 JSON：内置标记 + 就绪态 + 归属包 + 目录文件名 + 语言。 */
    private fun variableJson(entry: BundledBookEntry, ready: Boolean): String {
        val map = linkedMapOf(
            VAR_BUNDLED to "1",
            VAR_READY to if (ready) "1" else "0",
            VAR_FILE to entry.file,
            VAR_PACK to packIdFor(entry.file).orEmpty(),
            VAR_LANGUAGE to entry.language,
        )
        return GSON.toJson(map)
    }

    /** 刷新时由既有记录反推目录条目信息（目录字段以记录内保存的为准）。 */
    private fun catalogEntryOf(book: Book): BundledBookEntry {
        val vars = book.variableMap
        return BundledBookEntry(
            file = vars[VAR_FILE].orEmpty().ifBlank { book.originName },
            bytes = 0L,
            chars = book.wordCount?.trim()?.toIntOrNull() ?: 0,
            lines = 0,
            sha256 = "",
            title = book.name,
            author = book.author,
            edition = book.kind.orEmpty(),
            license = "",
            source = "",
            status = "已核",
            language = vars[VAR_LANGUAGE].orEmpty(),
        )
    }

    /** 按目录文件名在清单成员路径里定位归属数据包 id；未登记返 null。 */
    private fun packIdFor(file: String): String? {
        val specs = runCatching { DataAssets.manifest.specs }.getOrDefault(emptyList())
        val member = "$DIR_PACK/$file"
        return specs.firstOrNull { spec -> spec.memberPaths.any { it == member } }?.packId
    }
}

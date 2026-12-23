package io.legado.app.ui.security

import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.help.CacheManager
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isVideo
import io.legado.app.model.ContentGate
import io.legado.app.model.contentgate.DefaultGateRuleProvider
import io.legado.app.utils.GSON
import io.legado.app.utils.FileUtils
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.externalFiles
import splitties.init.appCtx
import java.io.File

/**
 * 安全台 · 数据收口（R16）。
 *
 * 数据口径（不新造 Room 表 / 实体）：
 * - 待复核记录：章节侧车 `variable["gateReview"]`（BookHelp.markReviewPending 既有写入口径）；
 * - 拦截 / 隔离记录：[AppLog] 中 `ContentGate[` 前缀留痕，由 [ThreatLogParser] 回源解析；
 * - 白名单写回：[ContentGate.addWhitelist]（CacheManager 永久口径，既有存储，不改形状）；
 *   白名单管理：列表 / 单条撤销 / 清空均经 ContentGate 既有持久化通道，撤销后下次判定现读生效；
 * - 复核队列：[ContentGate] 复核台账（三类内容统一可查询），放行写白名单、拦截写人工拦截名单
 *   并记入隔离台账、忽略仅标记处置状态；均经 ContentGate 既有 CacheManager 永久通道；
 * - 隔离台账：AppLog 为内存 100 条上限、重启即失，Drop 事件又没有可复用的持久表，
 *   故用 CacheManager 永久 JSON 做最小本地聚合，记录隔离 / 已恢复状态（不新增 Room 实体）。
 *
 * 边界：只读消费闸门与章节存储；不改 ContentGate 接口、不改规则本体、不改 BookHelp 调用点。
 */
object SecurityRepository {

    /** 隔离台账 key：CacheManager 永久口径（saveTime=0），与白名单存储同通道。 */
    private const val LEDGER_KEY = "content_gate_isolation_v1"

    private data class LedgerPayload(
        val kind: String,
        val verdict: String,
        val ruleId: String?,
        val ruleName: String?,
        val sourceUrl: String,
        val excerpt: String,
        val capturedAt: Long,
        val restored: Boolean,
    )

    // region 威胁档案聚合

    /**
     * 聚合侧车待复核 + 日志留痕，按时刻倒序。
     * 侧车记录优先：同一证据既挂侧车又有日志留痕时，保留侧车的待复核身份与书籍身份。
     */
    fun loadThreats(): List<ThreatRecord> {
        val sidecar = loadSidecarReviews()
        val logRecords = loadLogRecords()
        val byKey = HashMap<String, ThreatRecord>()
        logRecords.forEach { byKey[it.recordKey] = it }
        sidecar.forEach { sidecarRecord ->
            val enriched = byKey[sidecarRecord.recordKey]?.let { logRecord ->
                // 片段以日志留痕为准；侧车 payload 不带 excerpt。
                sidecarRecord.copy(excerpt = logRecord.excerpt.ifBlank { sidecarRecord.excerpt })
            } ?: sidecarRecord
            byKey[enriched.recordKey] = enriched
        }
        return byKey.values.sortedByDescending { it.capturedAt }
    }

    /** 侧车扫描：遍历书架书籍章节，读 `gateReview` 变量侧车。 */
    private fun loadSidecarReviews(): List<ThreatRecord> {
        val out = mutableListOf<ThreatRecord>()
        val books = runCatching { appDb.bookDao.all }.getOrDefault(emptyList())
        for (book in books) {
            val chapters = runCatching { appDb.bookChapterDao.getChapterList(book.bookUrl) }
                .getOrDefault(emptyList())
            for (chapter in chapters) {
                val payload = chapter.variableMap["gateReview"] ?: continue
                val json = GSON.fromJsonObject<Map<String, String?>>(payload).getOrNull() ?: continue
                val ruleId = json["ruleId"]
                val ruleName = json["ruleName"]
                val url = json["url"]?.takeIf { it.isNotBlank() } ?: chapter.url
                val at = json["at"]?.toLongOrNull() ?: 0L
                val kind = when {
                    book.isAudio || book.isVideo -> ContentGate.Kind.MEDIA_URL
                    else -> ContentGate.Kind.CHAPTER_TEXT
                }
                val threatKind = ThreatKind.fromGateKind(kind)
                val recordKey = ThreatLogParser.buildKey(threatKind.name, ruleId, url)
                out += ThreatRecord(
                    recordKey = recordKey,
                    kind = threatKind,
                    verdict = ThreatVerdict.REVIEW,
                    ruleId = ruleId,
                    ruleName = ruleName,
                    sourceUrl = url,
                    excerpt = json["reason"]?.takeIf { it.isNotBlank() }
                        ?: "侧车待复核标记；原文片段见章节缓存",
                    capturedAt = at,
                    bookUrl = book.bookUrl,
                    bookName = book.name,
                    chapterUrl = chapter.url,
                    chapterTitle = chapter.title,
                    pending = true,
                )
            }
        }
        return out
    }

    /** 日志留痕：只取闸门前缀行；解析失败的行丢弃，不生成无证据条目。 */
    private fun loadLogRecords(): List<ThreatRecord> {
        val out = mutableListOf<ThreatRecord>()
        AppLog.logs.forEach { (at, message, _) ->
            ThreatLogParser.parse(message, at)?.let { out += it }
        }
        return out
    }

    // endregion

    // region 隔离台账

    /**
     * 隔离区列表：日志中未挂侧车的闸门记录（Drop；图片 Review 不落侧车，同口径合并展示）。
     * 台账与当前日志对账：新出现的记录入账为隔离；已恢复条目保留恢复态，不随日志滚动丢失。
     */
    fun loadIsolation(): List<IsolationEntry> {
        val ledger = readLedger().toMutableMap()
        val sidecarKeys = loadSidecarReviews().map { it.recordKey }.toHashSet()
        AppLog.logs.forEach { (at, message, _) ->
            val record = ThreatLogParser.parse(message, at) ?: return@forEach
            if (record.recordKey in sidecarKeys) return@forEach
            val previous = ledger[record.recordKey]
            ledger[record.recordKey] = LedgerPayload(
                kind = record.kind.name,
                verdict = record.verdict.name,
                ruleId = record.ruleId,
                ruleName = record.ruleName,
                sourceUrl = record.sourceUrl,
                excerpt = record.excerpt,
                capturedAt = record.capturedAt,
                restored = previous?.restored == true,
            )
        }
        writeLedger(ledger)
        return ledger.map { (key, payload) ->
            IsolationEntry(
                recordKey = key,
                kind = ThreatKind.fromName(payload.kind),
                verdict = runCatching { ThreatVerdict.valueOf(payload.verdict) }
                    .getOrDefault(ThreatVerdict.DROP),
                ruleId = payload.ruleId,
                ruleName = payload.ruleName,
                sourceUrl = payload.sourceUrl,
                excerpt = payload.excerpt,
                capturedAt = payload.capturedAt,
                restored = payload.restored,
            )
        }.sortedByDescending { it.capturedAt }
    }

    private fun readLedger(): Map<String, LedgerPayload> {
        val raw = CacheManager.get(LEDGER_KEY) ?: return emptyMap()
        val map = GSON.fromJsonObject<Map<String, LedgerPayload>>(raw).getOrNull() ?: return emptyMap()
        return map
    }

    private fun writeLedger(ledger: Map<String, LedgerPayload>) {
        CacheManager.put(LEDGER_KEY, GSON.toJson(ledger), 0)
    }

    private fun markRestored(recordKey: String) {
        val ledger = readLedger().toMutableMap()
        val payload = ledger[recordKey] ?: return
        ledger[recordKey] = payload.copy(restored = true)
        writeLedger(ledger)
    }

    // endregion

    // region 处置写回

    /** 加白名单：按类别写既有白名单存储；正文 / 媒体以章节 URL 为 key，图片 / 媒体以 URL 为 key。 */
    fun addToWhitelist(record: ThreatRecord) {
        ContentGate.addWhitelist(record.kind.toGateKind(), record.sourceUrl)
        clearSidecar(record.bookUrl, record.chapterUrl)
    }

    // region 白名单管理（R56）

    /** 白名单列表：直读 [ContentGate] 持久化存储（CacheManager 永久口径），按类别 + key 展示。 */
    fun loadWhitelist(): List<ContentGate.WhitelistEntry> = ContentGate.listWhitelist()

    /** 撤销单条白名单；写回后下次闸门判定即不再命中放行。 */
    fun revokeWhitelist(kind: ThreatKind, key: String) {
        ContentGate.removeWhitelist(kind.toGateKind(), key)
    }

    /** 清空全部白名单；二次确认由 UI 层收口。 */
    fun clearWhitelist() {
        ContentGate.clearWhitelist()
    }

    // endregion

    // region 复核队列（R62）

    /** 待复核队列：直读 [ContentGate] 复核台账，只列仍待处置条目，按时刻倒序。 */
    fun loadReviewQueue(): List<ReviewQueueEntry> = ContentGate.listReviews()
        .filter { it.disposition == ContentGate.REVIEW_PENDING }
        .map { entry ->
            ReviewQueueEntry(
                recordKey = entry.recordKey,
                kind = ThreatKind.fromGateKind(entry.kind),
                disposition = ReviewDisposition.fromName(entry.disposition),
                ruleId = entry.ruleId,
                ruleName = entry.ruleName,
                sourceUrl = entry.sourceUrl,
                excerpt = entry.excerpt,
                reason = entry.reason,
                capturedAt = entry.capturedAt,
                bookUrl = entry.bookUrl,
                bookName = entry.bookName,
                chapterUrl = entry.chapterUrl,
                chapterTitle = entry.chapterTitle,
            )
        }

    /** 放行：写既有白名单通道；摘除章节侧车待复核标记；台账标记已放行。 */
    fun allowReview(entry: ReviewQueueEntry) {
        ContentGate.addWhitelist(entry.kind.toGateKind(), gateKey(entry))
        ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_ALLOWED, "人工放行")
        clearSidecar(entry.bookUrl, entry.chapterUrl)
    }

    /** 拦截：写人工拦截名单（后续过闸现读即 Drop）；记入隔离台账供隔离区查询；台账标记已拦截。 */
    fun dropReview(entry: ReviewQueueEntry) {
        ContentGate.addDeny(entry.kind.toGateKind(), gateKey(entry))
        appendManualDrop(entry)
        ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_DROPPED, "人工拦截")
        clearSidecar(entry.bookUrl, entry.chapterUrl)
    }

    /** 忽略：不改白名单 / 拦截名单，仅把台账标记为已忽略；摘除侧车待复核标记，不再挂起。 */
    fun ignoreReview(entry: ReviewQueueEntry) {
        ContentGate.resolveReview(entry.recordKey, ContentGate.REVIEW_IGNORED, "忽略")
        clearSidecar(entry.bookUrl, entry.chapterUrl)
    }

    /** 隔离台账补记一条人工拦截记录；与 AppLog 对账口径同一张台账。 */
    private fun appendManualDrop(entry: ReviewQueueEntry) {
        val ledger = readLedger().toMutableMap()
        ledger[entry.recordKey] = LedgerPayload(
            kind = entry.kind.name,
            verdict = ThreatVerdict.DROP.name,
            ruleId = entry.ruleId,
            ruleName = entry.ruleName,
            sourceUrl = entry.sourceUrl,
            excerpt = entry.excerpt.ifBlank { entry.reason },
            capturedAt = entry.capturedAt,
            restored = false,
        )
        writeLedger(ledger)
    }

    /** 名单 key：正文以章节 URL 为 key，图片 / 媒体以来源 URL 为 key。 */
    private fun gateKey(entry: ReviewQueueEntry): String = when (entry.kind) {
        ThreatKind.CHAPTER_TEXT ->
            entry.chapterUrl?.takeIf { it.isNotBlank() } ?: entry.sourceUrl
        ThreatKind.IMAGE_URL, ThreatKind.MEDIA_URL -> entry.sourceUrl
    }

    // endregion

    /**
     * 确认清理：删掉该章节缓存文件（含 reversed 标记），并摘除侧车复核标记。
     * 图片 / 媒体条目无章节缓存可删，只摘除侧车（若有）。
     */
    fun confirmClean(record: ThreatRecord) {
        if (record.bookUrl != null && record.chapterUrl != null) {
            findBookChapter(record.bookUrl, record.chapterUrl)?.let { (book, chapter) ->
                deleteChapterCache(book, chapter)
            }
        }
        clearSidecar(record.bookUrl, record.chapterUrl)
    }

    /** 隔离恢复：写白名单；正文条目同时清缓存与侧车，下次进入重新拉取并已放白。 */
    fun restore(entry: IsolationEntry) {
        ContentGate.addWhitelist(entry.kind.toGateKind(), entry.sourceUrl)
        if (entry.kind == ThreatKind.CHAPTER_TEXT) {
            findBookChapter(null, entry.sourceUrl)?.let { (book, chapter) ->
                deleteChapterCache(book, chapter)
                clearSidecar(book.bookUrl, chapter.url)
            }
        }
        markRestored(entry.recordKey)
    }

    private fun findBookChapter(bookUrl: String?, chapterUrl: String): Pair<Book, BookChapter>? {
        val books = runCatching { appDb.bookDao.all }.getOrDefault(emptyList())
        for (book in books) {
            if (bookUrl != null && book.bookUrl != bookUrl) continue
            val chapter = runCatching { appDb.bookChapterDao.getChapterList(book.bookUrl) }
                .getOrDefault(emptyList())
                .firstOrNull { it.url == chapterUrl }
            if (chapter != null) return book to chapter
        }
        return null
    }

    /** 摘除章节侧车 `gateReview`；章节不存在时静默收口。 */
    private fun clearSidecar(bookUrl: String?, chapterUrl: String?) {
        if (bookUrl == null || chapterUrl == null) return
        val chapter = runCatching { appDb.bookChapterDao.getChapterList(bookUrl) }
            .getOrDefault(emptyList())
            .firstOrNull { it.url == chapterUrl } ?: return
        val vars = HashMap(chapter.variableMap)
        if (vars.remove("gateReview") == null) return
        chapter.variable = GSON.toJson(vars)
        appDb.bookChapterDao.update(chapter)
    }

    /** 删除章节正文缓存文件与 reversed 标记；目录 / 文件缺失不抛错。 */
    private fun deleteChapterCache(book: Book, chapter: BookChapter) {
        val dir = FileUtils.getPath(appCtx.externalFiles, "book_cache", book.getFolderName())
        val base = File(dir, chapter.getFileName())
        runCatching {
            base.delete()
            File(base.path + ".reversed").delete()
        }
    }

    // endregion

    // region 书源静态体检

    /**
     * 对全部书源跑一次静态体检：判定能力全部复用 [DefaultGateRuleProvider]（经既有 provider 位），
     * 本方法不新写规则、不发起网络请求。文本字段过 siftText，URL 字段过 siftImageUrl。
     */
    fun scanSources(): List<SourceScanResult> {
        val sources = runCatching { appDb.bookSourceDao.search("") }.getOrDefault(emptyList())
        val provider = ContentGate.provider ?: DefaultGateRuleProvider()
        val now = System.currentTimeMillis()
        return sources.map { source ->
            val ctx = ContentGate.Context(
                bookUrl = source.bookSourceUrl,
                bookName = source.bookSourceName,
                bookOrigin = source.bookSourceUrl,
                chapterUrl = "",
                chapterTitle = "",
                kind = ContentGate.Kind.CHAPTER_TEXT,
            )
            val hits = mutableListOf<SourceHit>()
            textFields(source).forEach { (field, blob) ->
                if (blob.isBlank()) return@forEach
                when (val verdict = provider.siftText(ctx, blob)) {
                    is ContentGate.Verdict.Drop -> hits += verdictHit(field, ThreatVerdict.DROP, verdict)
                    is ContentGate.Verdict.Review -> hits += verdictHit(field, ThreatVerdict.REVIEW, verdict)
                    else -> {}
                }
            }
            urlFields(source).forEach { (field, url) ->
                if (url.isBlank()) return@forEach
                when (val verdict = provider.siftImageUrl(ctx, url)) {
                    is ContentGate.Verdict.Drop -> hits += verdictHit(field, ThreatVerdict.DROP, verdict)
                    is ContentGate.Verdict.Review -> hits += verdictHit(field, ThreatVerdict.REVIEW, verdict)
                    else -> {}
                }
            }
            val grade = when {
                hits.any { it.verdict == ThreatVerdict.DROP } -> SourceGrade.HIGH
                hits.any { it.verdict == ThreatVerdict.REVIEW } -> SourceGrade.WATCH
                else -> SourceGrade.CLEAN
            }
            SourceScanResult(
                sourceUrl = source.bookSourceUrl,
                sourceName = source.bookSourceName,
                sourceGroup = source.bookSourceGroup,
                enabled = source.enabled,
                grade = grade,
                hits = hits,
                scannedAt = now,
            )
        }.sortedWith(compareBy({ it.grade.ordinal }, { it.sourceName }))
    }

    private fun verdictHit(
        field: String,
        verdict: ThreatVerdict,
        gateVerdict: ContentGate.Verdict,
    ): SourceHit {
        val evidence = when (gateVerdict) {
            is ContentGate.Verdict.Drop -> gateVerdict.evidence
            is ContentGate.Verdict.Review -> gateVerdict.evidence
            else -> null
        }
        return SourceHit(
            field = field,
            verdict = verdict,
            ruleId = evidence?.ruleId,
            ruleName = evidence?.ruleName,
            excerpt = evidence?.excerpt ?: "",
        )
    }

    /** 参与文本体检的书源字段：规则脚本 / 头部 / 注释等静态串。 */
    private fun textFields(source: BookSource): List<Pair<String, String>> = listOf<Pair<String, String>>(
        "header" to (source.header ?: ""),
        "jsLib" to (source.jsLib ?: ""),
        "mainJs" to (source.mainJs ?: ""),
        "loginCheckJs" to (source.loginCheckJs ?: ""),
        "coverDecodeJs" to (source.coverDecodeJs ?: ""),
        "loginUi" to (source.loginUi ?: ""),
        "bookSourceComment" to (source.bookSourceComment ?: ""),
        "variableComment" to (source.variableComment ?: ""),
        "ruleExplore" to (source.ruleExplore?.let { GSON.toJson(it) } ?: ""),
        "ruleSearch" to (source.ruleSearch?.let { GSON.toJson(it) } ?: ""),
        "ruleBookInfo" to (source.ruleBookInfo?.let { GSON.toJson(it) } ?: ""),
        "ruleToc" to (source.ruleToc?.let { GSON.toJson(it) } ?: ""),
        "ruleContent" to (source.ruleContent?.let { GSON.toJson(it) } ?: ""),
        "ruleReview" to (source.ruleReview?.let { GSON.toJson(it) } ?: ""),
    )

    /** 参与 URL 体检的书源字段：搜索 / 发现 / 登录 / 详情 URL 正则。 */
    private fun urlFields(source: BookSource): List<Pair<String, String>> = listOf<Pair<String, String>>(
        "searchUrl" to (source.searchUrl ?: ""),
        "exploreUrl" to (source.exploreUrl ?: ""),
        "loginUrl" to (source.loginUrl ?: ""),
        "bookUrlPattern" to (source.bookUrlPattern ?: ""),
    )

    // endregion
}

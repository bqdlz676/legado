package io.legado.app.core.data.progsync

/**
 * 阅读进度云同步 · 载荷序列化注册表（纯 JVM 内核，自写 JSON，无外部依赖）。
 *
 * 〔职责〕把 [ProgSyncDocument] 编成可上传 WebDAV 的 JSON 文本，再把文本解回文档；四类条目
 * 各有稳定字段集与 [ProgSyncKind.schemaVersion]。注册口径集中在本件，新增类别只改这里的
 * 编 / 解两个分支，不在别处散落字段名。
 *
 * 〔往返无损〕已知字段双向一一对应；整数以 Long 落盘，回读原样还原。
 *
 * 〔向前兼容策略，写明〕
 *  1. 解码时根级 / 条目级凡本版本不认识的键，原样收进 `extras`，回写时再原样带出，不丢弃；
 *  2. 收到 `schemaVersion` 高于本端的文档：已知字段照常解码，未知字段进 extras，不拒绝、不崩；
 *     破坏性字段语义由后续版本在解码分支内补，本端读到旧口径字段时取安全默认；
 *  3. 收到无法识别的 `kind`：[decode] 返回 `null`，上层跳过该文档，不猜测类别；
 *  4. 缺少必填主键（如 bookId）的条目：解码时回落空串并保留在 extras，不由本层补造身份。
 *
 * 〔边界〕本件只做文本 ↔ 文档转换，不联网、不读库、不做冲突裁决；WebDAV 收发归后置接线层
 * 复用既有 `AppWebDav` / `lib/webdav`，不在本层重写 WebDAV 客户端。
 */
object ProgSyncCodec {

    /** 编成 JSON 文本。 */
    fun encode(document: ProgSyncDocument): String {
        val root = LinkedHashMap<String, Any?>()
        root.putAll(document.extras)
        root["kind"] = document.kind.wireId
        root["schemaVersion"] = document.schemaVersion
        root["deviceId"] = document.deviceId
        root["capturedAt"] = document.capturedAt
        root["entries"] = document.entries.map { entryToMap(it) }
        return ProgSyncJson.stringify(root)
    }

    /** 解回文档；文法非法 / 类别未知返回 `null`，由上层跳过。 */
    fun decode(text: String): ProgSyncDocument? {
        val root = ProgSyncJson.parse(text) as? Map<*, *> ?: return null
        val kind = ProgSyncKind.fromWireId(root["kind"] as? String) ?: return null
        val knownRoot = setOf("kind", "schemaVersion", "deviceId", "capturedAt", "entries")
        val extrasRoot = root.filterKeys { it?.toString() !in knownRoot }
            .mapKeys { it.key.toString() }
        val entries = (root["entries"] as? List<*>)
            ?.mapNotNull { (it as? Map<*, *>)?.let { m -> entryFromMap(kind, m) } }
            .orEmpty()
        return ProgSyncDocument(
            kind = kind,
            deviceId = root["deviceId"] as? String ?: "",
            capturedAt = (root["capturedAt"] as? Number)?.toLong() ?: 0L,
            entries = entries,
            schemaVersion = (root["schemaVersion"] as? Number)?.toInt() ?: kind.schemaVersion,
            extras = extrasRoot,
        )
    }

    // ---------------- 条目编码 ----------------

    private fun entryToMap(entry: ProgSyncEntry): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        m.putAll(entry.extras)
        when (entry) {
            is ReadProgressEntry -> {
                m["bookId"] = entry.bookId
                m["chapterId"] = entry.chapterId
                m["chapterIndex"] = entry.chapterIndex
                m["charOffset"] = entry.charOffset
                entry.bookName?.let { m["bookName"] = it }
                entry.author?.let { m["author"] = it }
            }
            is VocabLogEntry -> {
                m["word"] = entry.word
                m["bookId"] = entry.bookId
                entry.chapterId?.let { m["chapterId"] = it }
                entry.definition?.let { m["definition"] = it }
                entry.note?.let { m["note"] = it }
                m["createdAt"] = entry.createdAt
            }
            is InkPageEntry -> {
                m["pageId"] = entry.pageId
                m["bookId"] = entry.bookId
                entry.chapterId?.let { m["chapterId"] = it }
                m["strokesJson"] = entry.strokesJson
            }
            is BookmarkHighlightEntry -> {
                m["marker"] = entry.marker.wireId
                m["bookId"] = entry.bookId
                m["chapterId"] = entry.chapterId
                m["chapterPos"] = entry.chapterPos
                entry.chapterPosEnd?.let { m["chapterPosEnd"] = it }
                m["text"] = entry.text
                entry.note?.let { m["note"] = it }
                entry.styleJson?.let { m["styleJson"] = it }
            }
        }
        m["entryId"] = entry.entryId
        m["lastModified"] = entry.lastModified
        return m
    }

    // ---------------- 条目解码 ----------------

    private fun entryFromMap(kind: ProgSyncKind, map: Map<*, *>): ProgSyncEntry? {
        val known = knownKeys(kind)
        val extras = map.filterKeys { it.toString() !in known }
            .mapKeys { it.key.toString() }
        val lastModified = (map["lastModified"] as? Number)?.toLong() ?: 0L
        return when (kind) {
            ProgSyncKind.READ_PROGRESS -> ReadProgressEntry(
                bookId = map.str("bookId") ?: "",
                chapterId = map.str("chapterId") ?: "",
                chapterIndex = map.int("chapterIndex") ?: 0,
                charOffset = map.int("charOffset") ?: 0,
                bookName = map.str("bookName"),
                author = map.str("author"),
                lastModified = lastModified,
                extras = extras,
            )
            ProgSyncKind.VOCAB_LOG -> VocabLogEntry(
                word = map.str("word") ?: "",
                bookId = map.str("bookId") ?: "",
                chapterId = map.str("chapterId"),
                definition = map.str("definition"),
                note = map.str("note"),
                createdAt = (map["createdAt"] as? Number)?.toLong() ?: 0L,
                lastModified = lastModified,
                extras = extras,
            )
            ProgSyncKind.INK_PAGE -> InkPageEntry(
                pageId = map.str("pageId") ?: "",
                bookId = map.str("bookId") ?: "",
                chapterId = map.str("chapterId"),
                strokesJson = map.str("strokesJson") ?: "",
                lastModified = lastModified,
                extras = extras,
            )
            ProgSyncKind.BOOKMARK_HIGHLIGHT -> BookmarkHighlightEntry(
                marker = ProgMarker.fromWireId(map.str("marker")) ?: ProgMarker.BOOKMARK,
                bookId = map.str("bookId") ?: "",
                chapterId = map.str("chapterId") ?: "",
                chapterPos = map.int("chapterPos") ?: 0,
                chapterPosEnd = (map["chapterPosEnd"] as? Number)?.toInt(),
                text = map.str("text") ?: "",
                note = map.str("note"),
                styleJson = map.str("styleJson"),
                lastModified = lastModified,
                extras = extras,
            )
        }
    }

    /** 各类别条目已知字段键；其余键进 extras。 */
    private fun knownKeys(kind: ProgSyncKind): Set<String> = when (kind) {
        ProgSyncKind.READ_PROGRESS -> setOf(
            "entryId", "lastModified", "bookId", "chapterId", "chapterIndex",
            "charOffset", "bookName", "author",
        )
        ProgSyncKind.VOCAB_LOG -> setOf(
            "entryId", "lastModified", "word", "bookId", "chapterId",
            "definition", "note", "createdAt",
        )
        ProgSyncKind.INK_PAGE -> setOf(
            "entryId", "lastModified", "pageId", "bookId", "chapterId", "strokesJson",
        )
        ProgSyncKind.BOOKMARK_HIGHLIGHT -> setOf(
            "entryId", "lastModified", "marker", "bookId", "chapterId", "chapterPos",
            "chapterPosEnd", "text", "note", "styleJson",
        )
    }

    private fun Map<*, *>.str(key: String): String? = this[key] as? String
    private fun Map<*, *>.int(key: String): Int? = (this[key] as? Number)?.toInt()
}

package io.legado.app.core.draft

/**
 * READ-DRAFT-01 批注 / 书评草稿自动保存内核。
 *
 * 规格落点（§6.3 READ-DRAFT-01）：批注/书评草稿自动保存并提示；恢复/丢弃可选；公开书评提供
 * 匿名开关。断言：杀进程重进草稿还在且提示「已保存草稿」；kill switch：保存失败保留内存副本并提示重试。
 *
 * 为什么需要独立持久化层：
 * 基线批注草稿是 Compose `mutableStateOf` 内存态，退出进程即清；本件把草稿从界面态剥离到可持久化
 * 契约，上层接 SP（JSON 存草稿 map）或本地表即可。内核不碰 IO / Android 类，纯 JVM 可测。
 *
 * 二阶影响：
 *  - 草稿与正式批注分离：未提交的内容只进草稿，不污染批注库；丢弃即清草稿；
 *  - 匿名开关只作用于书评公开态，不影响批注本地留存；
 *  - 保存失败：内存副本保留，界面可重试；不丢用户已输入文字。
 */
enum class DraftKind {

    /** 批注（划线旁注）。 */
    NOTE,

    /** 书评（公开评价）。 */
    REVIEW,
}

/**
 * 一条草稿记录。
 *
 * @param bookKey 书目稳定键。
 * @param kind 草稿类型：批注 / 书评。
 * @param content 草稿正文；空白串表示空草稿。
 * @param anonymous 书评是否匿名；批注类草稿该字段不参与展示。
 * @param updatedAt 最近编辑时间 epoch 毫秒。
 * @param persisted 是否已落持久化层；false 表示仅内存副本（上次保存失败）。
 */
data class BookDraft(
    val bookKey: String,
    val kind: DraftKind,
    val content: String,
    val anonymous: Boolean,
    val updatedAt: Long,
    val persisted: Boolean,
) {

    /** 草稿是否为空（无正文）；空草稿不参与恢复提示。 */
    val isBlank: Boolean get() = content.isBlank()
}

/** 保存结果。 */
sealed interface DraftSaveResult {

    /** 已持久化：重进可恢复，提示「已保存草稿」。 */
    data class Saved(val draft: BookDraft) : DraftSaveResult

    /** 持久化失败：内存副本保留，等待重试；不丢已输入文字。 */
    data class RetainedInMemory(val draft: BookDraft, val cause: Throwable) : DraftSaveResult
}

/**
 * 草稿持久化契约。上层实现接 SP / 数据表；默认 [MemoryDraftStore] 用于单测与兜底。
 */
interface DraftStore {

    /** 取指定书 + 类型的草稿；无草稿返回 null。 */
    fun load(bookKey: String, kind: DraftKind): BookDraft?

    /** 落库草稿；持久化失败抛异常，由上层转 [DraftSaveResult.RetainedInMemory]。 */
    @Throws(Exception::class)
    fun save(draft: BookDraft): BookDraft

    /** 丢弃草稿（删除记录）。 */
    fun discard(bookKey: String, kind: DraftKind)

    /** 某本书的全部草稿（批注 + 书评）。 */
    fun allForBook(bookKey: String): List<BookDraft>

    /** 清空全部草稿（调试/兜底用）。 */
    fun clearAll()
}

/**
 * 草稿编排策略：保存、恢复、丢弃、匿名开关收口在这里。
 */
object BookDraftPolicy {

    /**
     * 保存草稿。
     * @param store 持久化契约。
     * @param bookKey 书目键。
     * @param kind 类型。
     * @param content 正文。
     * @param anonymous 匿名开关（书评用）。
     * @param now epoch 毫秒（注入时钟）。
     */
    fun save(
        store: DraftStore,
        bookKey: String,
        kind: DraftKind,
        content: String,
        anonymous: Boolean,
        now: Long,
    ): DraftSaveResult {
        val draft = BookDraft(
            bookKey = bookKey,
            kind = kind,
            content = content,
            anonymous = anonymous,
            updatedAt = now,
            persisted = true,
        )
        return try {
            DraftSaveResult.Saved(store.save(draft))
        } catch (e: Exception) {
            // 落库失败：保留内存副本（persisted=false），上层提示重试。
            DraftSaveResult.RetainedInMemory(draft.copy(persisted = false), e)
        }
    }

    /** 恢复候选：非空草稿才提示恢复；空草稿直接丢弃。 */
    fun restoreCandidate(draft: BookDraft?): BookDraft? =
        draft?.takeIf { !it.isBlank }

    /** 切换匿名开关：返回新草稿记录（不可变副本）。 */
    fun toggleAnonymous(draft: BookDraft, anonymous: Boolean): BookDraft =
        draft.copy(anonymous = anonymous)
}

/** 进程内默认实现：同步 map，键为 `bookKey#kind`。 */
class MemoryDraftStore : DraftStore {

    private val lock = Any()
    private val records = LinkedHashMap<String, BookDraft>()

    private fun key(bookKey: String, kind: DraftKind): String = "$bookKey#${kind.name}"

    override fun load(bookKey: String, kind: DraftKind): BookDraft? = synchronized(lock) {
        records[key(bookKey, kind)]
    }

    override fun save(draft: BookDraft): BookDraft = synchronized(lock) {
        records[key(draft.bookKey, draft.kind)] = draft
        draft
    }

    override fun discard(bookKey: String, kind: DraftKind) {
        synchronized(lock) { records.remove(key(bookKey, kind)) }
    }

    override fun allForBook(bookKey: String): List<BookDraft> = synchronized(lock) {
        records.values.filter { it.bookKey == bookKey }
    }

    override fun clearAll() = synchronized(lock) { records.clear() }
}

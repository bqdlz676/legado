package io.legado.app.core.importx

/**
 * NAV-IMPORT-01 外部导入统一入口兜底内核。
 *
 * 规格落点（§6.6 NAV-IMPORT-01）：系统分享文本/图片到落文；扫书封/OCR 识别入库；导入失败/格式不支持
 * 给可行动提示；深链/分享落地页失效要有说明页。断言：text/plain 与 image 类型 两类分享均能落库；
 * 失效链接出说明页不白屏。kill switch：识别失败给手动录入入口。
 *
 * 基线差距：文本分享 / 文件 / 深链在 Manifest 已接；图片 Bitmap 入库与书封 OCR 无落点。本件先把
 * 导入分类、图片兜底入手动录入、不支持格式提示与失效深链说明收口为纯内核；OCR 不在本件伪造，
 * 识别失败一律引导手动录入。
 *
 * 二阶影响：
 *  - 图片分享：不做假 OCR，先入待录入队列，提示用户补书名作者；
 *  - 格式不支持：给原因 + 下一步（换格式 / 手动录入），不静默丢弃；
 *  - 失效深链：出说明页文案，不白屏、不跳空壳。
 */
enum class ImportKind {

    /** 纯文本分享。 */
    TEXT,

    /** 图片分享（书封 / 插图）。 */
    IMAGE,

    /** 书籍文件。 */
    BOOK_FILE,

    /** 深链 / 口令链接。 */
    DEEP_LINK,
}

/**
 * 导入结果。
 *
 * @param kind 导入类型。
 * @param accepted 是否受理（受理后由上层落库 / 入待录入队列）。
 * @param manualEntrySuggested 是否建议手动录入（图片无 OCR / 识别失败时 true）。
 * @param unsupportedReason 不支持原因；null 表示格式可受理。
 * @param noticeCopy 说明页 / 提示文案。
 */
data class ImportOutcome(
    val kind: ImportKind,
    val accepted: Boolean,
    val manualEntrySuggested: Boolean,
    val unsupportedReason: String?,
    val noticeCopy: String,
)

/** 失效深链说明模型。 */
data class InvalidLinkNotice(
    val url: String,
    val reason: String,
    val actionCopy: String,
)

/**
 * 导入分类与兜底纯内核。
 */
object ImportFallbackPolicy {

    /** 可受理书籍文件扩展名（小写，不含点）。 */
    val SUPPORTED_BOOK_EXTENSIONS: Set<String> = setOf(
        "txt", "epub", "umd", "chm", "zip", "json", "webp", "png", "jpg",
    )

    private const val TEXT_NOTICE = "文本已接收，可加入书架或转成笔记"
    private const val IMAGE_NOTICE = "图片已暂存；未识别到书名，可手动录入书目入库"
    private const val UNSUPPORTED_NOTICE = "该格式暂不支持，可更换格式或手动录入"
    private const val INVALID_LINK_NOTICE = "链接已失效或无法识别，可手动录入书名搜索"

    /**
     * 按 MIME / 扩展名 / 链接分类受理。
     * @param kind 导入类型。
     * @param fileName 文件名（含扩展名）；图片/文件类用。
     * @param link 深链 URL；深链类用。
     */
    fun classify(kind: ImportKind, fileName: String?, link: String?): ImportOutcome = when (kind) {
        ImportKind.TEXT -> ImportOutcome(
            kind = kind,
            accepted = true,
            manualEntrySuggested = false,
            unsupportedReason = null,
            noticeCopy = TEXT_NOTICE,
        )

        ImportKind.IMAGE -> ImportOutcome(
            kind = kind,
            accepted = true,
            // 图片不做假 OCR：先进待录入队列，提示手动补书目。
            manualEntrySuggested = true,
            unsupportedReason = null,
            noticeCopy = IMAGE_NOTICE,
        )

        ImportKind.BOOK_FILE -> {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            val supported = ext in SUPPORTED_BOOK_EXTENSIONS
            ImportOutcome(
                kind = kind,
                accepted = supported,
                manualEntrySuggested = !supported,
                unsupportedReason = if (supported) null else "不支持的文件格式：.$ext",
                noticeCopy = if (supported) "书籍文件已接收" else UNSUPPORTED_NOTICE,
            )
        }

        ImportKind.DEEP_LINK -> {
            val valid = !link.isNullOrBlank() &&
                (link.startsWith("legado://") || link.startsWith("yuedu://"))
            ImportOutcome(
                kind = kind,
                accepted = valid,
                manualEntrySuggested = !valid,
                unsupportedReason = if (valid) null else "链接无效或已失效",
                noticeCopy = if (valid) "链接已接收" else INVALID_LINK_NOTICE,
            )
        }
    }

    /**
     * 失效深链说明页模型；链接无效时出说明文案，不白屏。
     */
    fun invalidLinkNotice(url: String?): InvalidLinkNotice = InvalidLinkNotice(
        url = url.orEmpty(),
        reason = "链接已失效、被删除或无法解析",
        actionCopy = "可手动录入书名，在搜索中查找对应书籍",
    )

    /** 图片待录入队列条目：OCR 缺位时的兜底落点。 */
    data class PendingImageEntry(
        val displayName: String,
        val note: String,
    )
}

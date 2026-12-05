package io.legado.app.core.zip

/**
 * 压缩包导入选择内核（纯规则，零平台依赖、不解压）。
 *
 * 为什么归 core：把一个压缩包交给导入流程之前，先要在纯 JVM 侧回答两件事——
 * 「包里哪些条目是可导入的书」「哪些条目路径 / 体积可疑必须拦下」。这两件事只依赖
 * 条目元数据（名 / 大小 / 是否目录 / 校验和），不碰文件 IO、不读压缩字节、不读时钟，
 * 可在纯 JVM 下单测；本件不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` / `java.util.zip` / `java.io.File`（纯度闸
 * `check-core-purity.py` 机械判红，任务书 grep 闸另查 zip / File）。
 *
 * 边界全部落封闭 [SelectResult] 分支：空包 / 超量 / 名缺失 / 含不安全 / 无可导入
 * 各自有态，禁 `null`、禁静默降级、禁空白态。纯函数：同输入两次调用结论一致，
 * 不依赖任何全局状态；输出顺序严格按包内原始次序，不做重排。
 *
 * 〔口径冻结〕
 * - 可导入类型白名单见 [SUPPORTED_EXTENSIONS]；其余条目计入「不支持」并按原始次序
 *   列名（最多 [UNSUPPORTED_LIST_CAP] 个，超出只计数不展开）。
 * - 安全校验四类：绝对路径 / 盘符开头、含 `..` 段、目录深度 > [MAX_SAFE_DEPTH]、
 *   压缩比 > [BOMB_RATIO_LIMIT]:1 且解压后 > [BOMB_MIN_UNCOMPRESSED_BYTES] 的
 *   疑似炸弹；任一命中即归「不安全」，不进可导入子集。
 * - 同名（忽略大小写、按路径basename）冲突：保留解压后最大者，其余标「同名被顶」；
 *   同体积并列时保留原始次序最先出现者。
 */
object ArchiveImportSelector {

    /** 可导入书籍扩展名白名单（小写、不含点）；集中此处定义，新增格式只改这一处。 */
    val SUPPORTED_EXTENSIONS: Set<String> = setOf("txt", "epub", "pdf", "mobi", "azw3", "docx")

    /** 允许的最大目录层级数；超过即判不安全，防止路径嵌套过深撑爆解压后的目录树。 */
    const val MAX_SAFE_DEPTH: Int = 8

    /** 压缩比上限（压缩后:解压后 = 1:[BOMB_RATIO_LIMIT]）；比值超过本值且体积超炸弹下限即疑似炸弹。 */
    const val BOMB_RATIO_LIMIT: Long = 100L

    /** 疑似炸弹条目解压后体积下限：64MB；低于此值即使高压缩比也按普通条目处置。 */
    const val BOMB_MIN_UNCOMPRESSED_BYTES: Long = 64L * 1024L * 1024L

    /** 单包条目数上限；超过即整包拒绝，防止条目爆炸拖垮后续导入流程。 */
    const val MAX_ENTRY_COUNT: Int = 50_000

    /** 「不支持」条目名在结果里展开列出的个数上限；超出部分仍计入 summary 计数。 */
    const val UNSUPPORTED_LIST_CAP: Int = 10

    /**
     * 压缩包条目快照：选择器只读元数据，绝不读取 / 解压字节流。
     *
     * @param name 包内原始路径（保留包内次序所需的原始名，不做归一化改写）。
     * @param uncompressedSize 解压后字节数；同名取最大、炸弹判定均用它。
     * @param compressedSize 压缩后字节数；与解压后体积之比用于炸弹判定。
     * @param isDirectory 是否目录条目；目录不是书，归「不支持」。
     * @param checksum 条目校验和（如 CRC32 / 摘要串）；本件只透传留痕，不做算法校验。
     */
    data class ArchiveEntry(
        val name: String,
        val uncompressedSize: Long,
        val compressedSize: Long,
        val isDirectory: Boolean,
        val checksum: String?,
    )

    /** 不安全条目的命中原因；一条目可同时命中多条，全部留痕便于交接层复核。 */
    enum class UnsafeReason(
        /** 中文标签，直接进结果留痕 / 目录核对展示。 */
        val label: String,
    ) {
        /** 路径以 `/` 或 `\` 开头，是绝对路径，落盘会逃逸出目标目录。 */
        AbsolutePath("绝对路径开头"),

        /** 路径以盘符（如 `C:`）开头，Windows 风格绝对路径。 */
        DriveLetter("盘符开头"),

        /** 路径分段中含 `..` 段，可向上穿越目录。 */
        DotDotSegment("含 .. 穿越段"),

        /** 目录层级超过 [MAX_SAFE_DEPTH]。 */
        TooDeep("目录超深"),

        /** 高压缩比且解压后体积超炸弹下限，疑似解压炸弹。 */
        SuspectedBomb("疑似解压炸弹"),
    }

    /**
     * 一条被拦下的不安全条目：保留原名与命中原因，供接线层向用户展示 / 写日志。
     *
     * @param name 包内原始路径。
     * @param reasons 命中的全部安全规则，按规则枚举次序排列。
     * @param uncompressedSize 解压后字节数（炸弹复核用）。
     */
    data class UnsafeEntry(
        val name: String,
        val reasons: List<UnsafeReason>,
        val uncompressedSize: Long,
    )

    /**
     * 一条最终入选的可导入书籍；顺序与包内原始次序一致。
     *
     * @param name 包内原始路径。
     * @param displayName 书名（路径 basename，含扩展名）；界面展示用。
     * @param uncompressedSize 解压后字节数。
     * @param checksum 透传条目校验和，可能为 `null`（清单本身未提供）。
     * @param originalIndex 在原始清单中的下标，供回源核对次序。
     */
    data class SelectedBook(
        val name: String,
        val displayName: String,
        val uncompressedSize: Long,
        val checksum: String?,
        val originalIndex: Int,
    )

    /**
     * 同名冲突中被顶掉的条目；记录顶掉它的赢家原名，便于回源核对取舍。
     *
     * @param name 被顶条目原始路径。
     * @param keptName 保留下来的同名赢家原始路径。
     * @param uncompressedSize 被顶条目解压后字节数。
     */
    data class SupersededEntry(
        val name: String,
        val keptName: String,
        val uncompressedSize: Long,
    )

    /** 各桶计数汇总；计数必须现场由分类结果累加，不沿用任何历史合计。 */
    data class BucketSummary(
        /** 原始条目总数。 */
        val total: Int,
        /** 最终入选书籍数。 */
        val importable: Int,
        /** 类型不支持（含目录条目）数。 */
        val unsupported: Int,
        /** 命中安全规则被拦下数。 */
        val unsafe: Int,
        /** 同名冲突被顶掉数。 */
        val superseded: Int,
        /** 书名为空数。 */
        val missingName: Int,
    )

    /**
     * 选择结论封闭代数；每一分支都自带明细，调用方 `when` 穷尽即可，不许落到 `null` 兜底。
     */
    sealed interface SelectResult {

        /**
         * 正常入选：至少一条可导入书籍，且无名缺失 / 不安全条目。
         *
         * @param books 入选书籍，原始次序。
         * @param superseded 同名被顶条目。
         * @param unsafe 不安全条目（本态下为空）。
         * @param unsupportedNames 不支持条目名（截断至 [UNSUPPORTED_LIST_CAP]）。
         * @param summary 各桶计数。
         */
        data class Importable(
            val books: List<SelectedBook>,
            val superseded: List<SupersededEntry>,
            val unsafe: List<UnsafeEntry>,
            val unsupportedNames: List<String>,
            val summary: BucketSummary,
        ) : SelectResult

        /** 空包：清单一条条目都没有；不产生任何子集。 */
        data object EmptyPackage : SelectResult

        /**
         * 超量拒绝：条目数 > [MAX_ENTRY_COUNT]，整包拒绝展开，交接线层走人工 / 拆分分支。
         *
         * @param entryCount 实际条目数。
         * @param reason 拒绝原因说明。
         */
        data class OverflowRejected(
            val entryCount: Int,
            val reason: String,
        ) : SelectResult

        /**
         * 含不安全条目：仍返回安全子集（books / 不支持 / 被顶照原样分类），不安全条目单列。
         *
         * @param books 安全子集内入选书籍。
         * @param superseded 安全子集内同名被顶条目。
         * @param unsafe 全部不安全条目及命中原因。
         * @param unsupportedNames 不支持条目名（截断）。
         * @param summary 各桶计数。
         */
        data class ContainsUnsafe(
            val books: List<SelectedBook>,
            val superseded: List<SupersededEntry>,
            val unsafe: List<UnsafeEntry>,
            val unsupportedNames: List<String>,
            val summary: BucketSummary,
        ) : SelectResult

        /**
         * 无可导入：候选条目全是不支持类型（或只剩被顶 / 空目录），没有可导入书籍。
         *
         * @param unsupportedNames 不支持条目名（截断）。
         * @param unsafe 不安全条目（本态可与不支持并存，单列留痕）。
         * @param reason 无可导入原因说明。
         * @param summary 各桶计数。
         */
        data class NoImportable(
            val unsupportedNames: List<String>,
            val unsafe: List<UnsafeEntry>,
            val reason: String,
            val summary: BucketSummary,
        ) : SelectResult

        /**
         * 名缺失：存在书名为空（blank）的条目；其余有效条目仍按规则分类返回，缺失条目单列。
         *
         * @param missingNames 书名缺失条目的原始路径占位（原始名为空时记 `"<空名条目#下标>"`）。
         * @param books 其余条目中入选的书籍。
         * @param superseded 其余条目中同名被顶条目。
         * @param unsafe 其余条目中不安全条目。
         * @param unsupportedNames 其余条目中不支持条目名（截断）。
         * @param summary 各桶计数。
         */
        data class MissingName(
            val missingNames: List<String>,
            val books: List<SelectedBook>,
            val superseded: List<SupersededEntry>,
            val unsafe: List<UnsafeEntry>,
            val unsupportedNames: List<String>,
            val summary: BucketSummary,
        ) : SelectResult
    }

    /** Windows 盘符开头正则：单字母后跟冒号（如 `C:`、`d:`）。 */
    private val DRIVE_LETTER_REGEX = Regex("^[A-Za-z]:")

    /**
     * 主入口：对条目清单做类型白名单 + 四类安全校验 + 同名取舍，输出 sealed 结论。
     *
     * 状态优先级（命中即归该态，明细仍尽量返回）：空包 → 超量拒绝 → 名缺失 →
     * 含不安全 → 无可导入 → 正常入选。优先级写死在此处，避免边界组合出现静默空白态。
     */
    fun select(entries: List<ArchiveEntry>): SelectResult {
        if (entries.isEmpty()) return SelectResult.EmptyPackage
        if (entries.size > MAX_ENTRY_COUNT) {
            return SelectResult.OverflowRejected(
                entryCount = entries.size,
                reason = "条目数 ${entries.size} 超过上限 $MAX_ENTRY_COUNT，整包拒绝",
            )
        }

        val missingNames = mutableListOf<String>()
        val unsafe = mutableListOf<UnsafeEntry>()
        val unsupportedNames = mutableListOf<String>()
        val candidates = mutableListOf<IndexedCandidate>()

        entries.forEachIndexed { index, entry ->
            val rawName = entry.name.trim()
            if (rawName.isEmpty()) {
                missingNames.add("<空名条目#$index>")
                return@forEachIndexed
            }

            val reasons = unsafeReasons(entry)
            if (reasons.isNotEmpty()) {
                unsafe.add(UnsafeEntry(entry.name, reasons, entry.uncompressedSize))
                return@forEachIndexed
            }

            if (entry.isDirectory || !isSupported(entry.name)) {
                if (unsupportedNames.size < UNSUPPORTED_LIST_CAP) {
                    unsupportedNames.add(entry.name)
                }
                return@forEachIndexed
            }

            candidates.add(IndexedCandidate(index, entry))
        }

        val (kept, superseded) = resolveSameName(candidates)
        val books = kept.map { it.toBook() }

        val summary = BucketSummary(
            total = entries.size,
            importable = books.size,
            unsupported = unsupportedCount(entries, missingNames.size, unsafe.size, candidates.size),
            unsafe = unsafe.size,
            superseded = superseded.size,
            missingName = missingNames.size,
        )

        return when {
            missingNames.isNotEmpty() -> SelectResult.MissingName(
                missingNames = missingNames,
                books = books,
                superseded = superseded,
                unsafe = unsafe,
                unsupportedNames = unsupportedNames,
                summary = summary,
            )

            unsafe.isNotEmpty() -> SelectResult.ContainsUnsafe(
                books = books,
                superseded = superseded,
                unsafe = unsafe,
                unsupportedNames = unsupportedNames,
                summary = summary,
            )

            books.isEmpty() -> SelectResult.NoImportable(
                unsupportedNames = unsupportedNames,
                unsafe = unsafe,
                reason = "无白名单类型（${SUPPORTED_EXTENSIONS.joinToString("/")}）的可导入条目",
                summary = summary,
            )

            else -> SelectResult.Importable(
                books = books,
                superseded = superseded,
                unsafe = unsafe,
                unsupportedNames = unsupportedNames,
                summary = summary,
            )
        }
    }

    /** 候选条目：带原始下标，供同名取舍并列时保序与回源。 */
    private data class IndexedCandidate(
        val index: Int,
        val entry: ArchiveEntry,
    ) {
        /** 转入选中书籍，保留原始次序信息。 */
        fun toBook(): SelectedBook = SelectedBook(
            name = entry.name,
            displayName = baseName(entry.name),
            uncompressedSize = entry.uncompressedSize,
            checksum = entry.checksum,
            originalIndex = index,
        )
    }

    /**
     * 同名（basename 忽略大小写）分组取舍：每组保留解压后最大者；同体积保原始次序先到者。
     * 返回 (赢家列表按原始次序, 被顶列表按原始次序)。
     */
    private fun resolveSameName(
        candidates: List<IndexedCandidate>,
    ): Pair<List<IndexedCandidate>, List<SupersededEntry>> {
        val byName = LinkedHashMap<String, MutableList<IndexedCandidate>>()
        candidates.forEach { c ->
            val key = baseName(c.entry.name).lowercase()
            byName.getOrPut(key) { mutableListOf() }.add(c)
        }

        val kept = mutableListOf<IndexedCandidate>()
        val losers = mutableListOf<Pair<IndexedCandidate, IndexedCandidate>>()
        byName.values.forEach { group ->
            val winner = group.maxWithOrNull(
                // maxWith 取比较器意义上的最大值：大小用升序比较器，体积大者胜出；
                // 同体积按原始下标升序，先到者兜底保留。
                compareBy<IndexedCandidate> { it.entry.uncompressedSize }
                    .thenBy { it.index },
            )!!
            kept.add(winner)
            group.filterNot { it === winner }.forEach { loser ->
                losers.add(loser to winner)
            }
        }
        kept.sortBy { it.index }
        val superseded = losers
            .sortedBy { it.first.index }
            .map { (loser, winner) ->
                SupersededEntry(
                    name = loser.entry.name,
                    keptName = winner.entry.name,
                    uncompressedSize = loser.entry.uncompressedSize,
                )
            }
        return kept to superseded
    }

    /** 计算不支持计数：总数扣除名缺失 / 不安全 / 候选（候选再减去被顶后才是入选）。 */
    private fun unsupportedCount(
        entries: List<ArchiveEntry>,
        missingName: Int,
        unsafe: Int,
        candidate: Int,
    ): Int = entries.size - missingName - unsafe - candidate

    /** 四类安全校验；返回命中原因列表，空列表即通过。 */
    private fun unsafeReasons(entry: ArchiveEntry): List<UnsafeReason> {
        val reasons = mutableListOf<UnsafeReason>()
        val path = entry.name

        if (path.startsWith("/") || path.startsWith("\\")) {
            reasons.add(UnsafeReason.AbsolutePath)
        }
        if (DRIVE_LETTER_REGEX.containsMatchIn(path)) {
            reasons.add(UnsafeReason.DriveLetter)
        }

        val segments = splitSegments(path)
        if (segments.any { it == ".." }) {
            reasons.add(UnsafeReason.DotDotSegment)
        }
        // 目录深度按目录段计，不含末段文件名本体；目录层级 > 上限判超深。
        val dirDepth = if (segments.size > 1) segments.size - 1 else 0
        if (dirDepth > MAX_SAFE_DEPTH) {
            reasons.add(UnsafeReason.TooDeep)
        }
        if (isBomb(entry)) {
            reasons.add(UnsafeReason.SuspectedBomb)
        }
        return reasons
    }

    /** 炸弹判定：压缩比 > 100:1 且解压后 > 64MB；压缩后体积非正无法算比，不判炸弹。 */
    private fun isBomb(entry: ArchiveEntry): Boolean {
        if (entry.compressedSize <= 0 || entry.uncompressedSize <= 0) return false
        if (entry.uncompressedSize <= BOMB_MIN_UNCOMPRESSED_BYTES) return false
        // 压缩后体积大到乘积会溢出 Long 时，保守按高压缩比处理（可疑方向宁可拦下）。
        if (entry.compressedSize > Long.MAX_VALUE / BOMB_RATIO_LIMIT) return true
        return entry.uncompressedSize > BOMB_RATIO_LIMIT * entry.compressedSize
    }

    /** 类型白名单命中判断：取 basename 最后一个点之后的扩展名，小写比对。 */
    private fun isSupported(name: String): Boolean {
        val base = baseName(name)
        if (!base.contains('.') || base.startsWith('.')) return false
        val ext = base.substringAfterLast('.').lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }

    /** 取路径 basename：兼容 `/` 与 `\` 两种分隔符。 */
    private fun baseName(name: String): String =
        name.replace('\\', '/').substringAfterLast('/')

    /** 按 `/`、`\` 切段并丢弃空段；深度与 `..` 判定共用。 */
    private fun splitSegments(path: String): List<String> =
        path.replace('\\', '/').split('/').filter { it.isNotEmpty() }
}

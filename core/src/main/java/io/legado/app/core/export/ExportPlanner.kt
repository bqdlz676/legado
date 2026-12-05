package io.legado.app.core.export

/**
 * 导出分段与文件名清洗规划器（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：一本多章书导出时「怎么切段、每段叫什么文件名」是纯拓扑与字符串规整
 * 规则，不碰落盘、不碰 MediaStore、不读时钟，可在纯 JVM 下单测；本件不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸 `check-core-purity.py`
 * 机械判红）。正文摘取、编码写盘、扩展名选择归接线层，本件只对已经摘出来的章节列表
 * 出「段列表 + 跨平台安全文件名」，不写盘、不抛运行时异常。
 *
 * 〔口径冻结〕
 * - 章节下标 0 起始，与目录顺序一致；段序号 1 起始（进文件名，不与章下标混用）。
 * - 文件名保留段序号；同名章名在段内（章名主干）追加 `(2)(3)` 序号后缀，不撤段序号。
 * - 段字符数按各章 [ChapterSource.charCount] 求和预估；负字数按 0 计并在 notes 留痕。
 * - 文件名只给「主干名」，不含扩展名；扩展名由落盘层按导出格式决定。
 * - 任何残缺 / 非法输入一律落封闭 [ExportPlanResult] 失败分支；禁 `null`、禁静默降级、
 *   禁空白态；所有避让 / 截断 / 占位动作都在 notes 里留痕，可回源核对。
 */
object ExportPlanner {

    /**
     * 单个文件名主干长度上限（字符）。
     *
     * 依据：跨平台兼容取 Windows 传统路径安全余量；文件名本身过长在 FAT32 / Android
     * 存储上会被截断或拒写。上限集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_NAME_LENGTH: Int = 120

    /**
     * 单本书允许导出的段数上限；超过即拒绝规划，防止目录异常膨胀产出上千份碎文件。
     */
    const val MAX_SEGMENT_COUNT: Int = 9999

    /** 文件名各段之间的连接符；非法字符一律先规整为本符，避免分隔位混入禁用符号。 */
    const val NAME_SEPARATOR: String = "_"

    /** 重名段从第 2 个起追加的序号后缀格式；首个同名文件不加后缀。 */
    const val DUPLICATE_SUFFIX_FORMAT: String = "(%d)"

    /** 空章名占位格式；`%d` 为 1 起始章号，保证任何段都不会出现空段名。 */
    const val FALLBACK_TITLE_FORMAT: String = "第%d章"

    /**
     * Windows / 各文件系统非法字符集：`\ / : * ? " < > |`。
     *
     * 为什么集中一份：这些字符在 FAT32、NTFS、Android 存储语义下均禁用或具特殊含义；
     * 分散在分支里各自替换会漏字符，故正则与替换符都只在此处定义一次。
     */
    private val ILLEGAL_CHAR_REGEX = Regex("""[\\/:*?"<>|]""")

    /**
     * Windows 保留设备名（大小写不敏感，主干名精确命中即避让）。
     *
     * 为什么列全：CON/PRN/AUX/NUL 与 COM1-9、LPT1-9 即使带扩展名也会被系统当设备，
     * 直接命名会导致写盘失败；命中即加前缀避让并在 notes 留痕。
     */
    private val RESERVED_NAMES: Set<String> = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    /** 保留名命中时加的前缀；前缀本身合法，避让后主干名不再是设备名。 */
    private const val RESERVED_PREFIX: String = "_"

    /** 字符串模式令牌 → 枚举；未知令牌落 [ExportPlanResult.InvalidMode]。 */
    private val MODE_TOKENS: Map<String, ExportMode> = mapOf(
        "single-file" to ExportMode.SingleFile,
        "per-chapter" to ExportMode.PerChapter,
        "per-n-chapters" to ExportMode.PerChapters,
        "by-char-count" to ExportMode.ByCharCount,
    )

    /**
     * 导出切段模式：单文件 / 每章一文件 / 每 N 章一文件 / 按字数百千分卷。
     */
    enum class ExportMode {
        /** 整本书收成一个文件，段列表只有一段。 */
        SingleFile,

        /** 每章一个文件，一段对应一章。 */
        PerChapter,

        /** 每 N 章合并一个文件；N 由调用方经 [step] 传入，N ≤0 判非法。 */
        PerChapters,

        /** 按预估字符数贪心分卷；阈值由调用方经 [charThreshold] 传入，阈值 ≤0 判非法。 */
        ByCharCount,
    }

    /**
     * 待导出章节（不可变纯数据；规划函数只读它，不就地改字段）。
     *
     * @param title 章节标题原文；`trim` 后为空串由命名层用「第N章」占位。
     * @param charCount 预估正文字符数；负数按 0 计并在 notes 留痕（不抛异常）。
     */
    data class ChapterSource(
        val title: String,
        val charCount: Int,
    )

    /**
     * 规划出的单个导出段。
     *
     * @param segmentNo 段序号，1 起始，进文件名；与目录下标 [startChapterIndex] 不同源。
     * @param startChapterIndex 段内首章目录下标（0 起始）。
     * @param endChapterIndex 段内末章目录下标（0 起始，含）；单章段首尾相同。
     * @param label 段名章名部分（已占位、已清洗）；多章段为「首章名等N章」。
     * @param estimatedChars 段预估字符数（段内各章字数求和）。
     * @param fileName 跨平台安全文件名主干（不含扩展名）；已做非法字符替换、保留名
     *   避让、超长截断与重名加序。
     */
    data class PlanSegment(
        val segmentNo: Int,
        val startChapterIndex: Int,
        val endChapterIndex: Int,
        val label: String,
        val estimatedChars: Int,
        val fileName: String,
    )

    /**
     * 规划结果封闭结论：成功出段列表，或六类失败态互斥，禁 `null` 兜底。
     */
    sealed interface ExportPlanResult {

        /**
         * 规划成功：段列表已按目录顺序排好，文件名全部安全可用。
         *
         * @param mode 本次使用的切段模式。
         * @param bookTitle 原始书名（未清洗，仅回源展示；落盘名见 [PlanSegment.fileName]）。
         * @param segments 段列表，段序号连续、下标升序不重叠。
         * @param notes 避让 / 截断 / 占位 / 重名加序等留痕条目（中文短句，可直接展示核对）。
         */
        data class Planned(
            val mode: ExportMode,
            val bookTitle: String,
            val segments: List<PlanSegment>,
            val notes: List<String>,
        ) : ExportPlanResult

        /** 无章节：目录条目为空，无可切段内容；上层走空状态提示，不得解释为已规划。 */
        data class EmptyChapters(val reason: String) : ExportPlanResult

        /** 分卷步长非法：每 N 章模式传入的 N ≤0，无法成组。 */
        data class InvalidStep(val reason: String) : ExportPlanResult

        /** 阈值非法：按字数模式传入的分卷阈值 ≤0，无法判定卷界。 */
        data class InvalidThreshold(val reason: String) : ExportPlanResult

        /** 模式非法：调用方给的模式令牌不在四种已知模式内。 */
        data class InvalidMode(val reason: String) : ExportPlanResult

        /** 超量拒绝：切出段数超过 [MAX_SEGMENT_COUNT]，拒绝继续命名，防止碎文件爆炸。 */
        data class OverflowRejected(val reason: String) : ExportPlanResult

        /** 缺书名：书名为空（trim 后空串），无法生成书名前缀文件名。 */
        data class MissingBookTitle(val reason: String) : ExportPlanResult
    }

    /**
     * 以枚举模式出规划（主入口）。
     *
     * 校验顺序：书名闸 → 空章节闸 → 步长 / 阈值闸 → 切段 → 段数超量闸 → 命名规整。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次结果一致。
     *
     * @param mode 切段模式。
     * @param bookTitle 书名原文；`trim` 后为空落 [ExportPlanResult.MissingBookTitle]。
     * @param chapters 章节列表；空列表落 [ExportPlanResult.EmptyChapters]。
     * @param step 每 N 章模式的步长；仅 [ExportMode.PerChapters] 使用，≤0 落 [ExportPlanResult.InvalidStep]。
     * @param charThreshold 按字数模式的单卷字符阈值；仅 [ExportMode.ByCharCount] 使用，≤0 落 [ExportPlanResult.InvalidThreshold]。
     */
    fun plan(
        mode: ExportMode,
        bookTitle: String,
        chapters: List<ChapterSource>,
        step: Int = 1,
        charThreshold: Int = 0,
    ): ExportPlanResult {
        if (bookTitle.isBlank()) {
            return ExportPlanResult.MissingBookTitle("缺书名：书名为空，无法生成书名前缀文件名")
        }
        if (chapters.isEmpty()) {
            return ExportPlanResult.EmptyChapters("无章节：章节列表为空，无可切段内容")
        }
        if (mode == ExportMode.PerChapters && step <= 0) {
            return ExportPlanResult.InvalidStep(
                "分卷步长非法：每 N 章模式传入 N=$step，必须为正整数",
            )
        }
        if (mode == ExportMode.ByCharCount && charThreshold <= 0) {
            return ExportPlanResult.InvalidThreshold(
                "阈值非法：按字数分卷传入阈值=$charThreshold，必须为正整数",
            )
        }

        val groups = buildGroups(mode, chapters, step, charThreshold)
        if (groups.size > MAX_SEGMENT_COUNT) {
            return ExportPlanResult.OverflowRejected(
                "超量拒绝：切出 ${groups.size} 段，超过段数上限 $MAX_SEGMENT_COUNT",
            )
        }

        val notes = mutableListOf<String>()
        val segments = nameSegments(bookTitle, chapters, groups, notes)
        return ExportPlanResult.Planned(
            mode = mode,
            bookTitle = bookTitle,
            segments = segments,
            notes = notes.toList(),
        )
    }

    /**
     * 以字符串令牌出规划；令牌未知落 [ExportPlanResult.InvalidMode]。
     *
     * 为什么留字符串入口：接线层（配置持久化 / 旧档迁移）常以字符串存取模式；在本层
     * 完成令牌到枚举的封闭映射，未知令牌显式失败，不在上层做隐式默认兜底。
     */
    fun plan(
        modeToken: String,
        bookTitle: String,
        chapters: List<ChapterSource>,
        step: Int,
        charThreshold: Int,
    ): ExportPlanResult {
        val mode = MODE_TOKENS[modeToken.trim()]
            ?: return ExportPlanResult.InvalidMode(
                "模式非法：「$modeToken」不在 ${MODE_TOKENS.keys.joinToString(" / ")} 四种导出模式内",
            )
        return plan(mode, bookTitle, chapters, step, charThreshold)
    }

    /** 切段：按模式把章节下标范围聚成若干原始组，组内保目录顺序；不做命名。 */
    private fun buildGroups(
        mode: ExportMode,
        chapters: List<ChapterSource>,
        step: Int,
        charThreshold: Int,
    ): List<IntRange> = when (mode) {
        ExportMode.SingleFile -> listOf(chapters.indices.first..chapters.indices.last)

        ExportMode.PerChapter -> chapters.indices.map { it..it }

        ExportMode.PerChapters -> chapters.indices.chunked(step).map { it.first()..it.last() }

        ExportMode.ByCharCount -> chunkByThreshold(chapters, charThreshold)
    }

    /** 按字数贪心分卷：当前卷加入下一章会超阈值就另起一卷；单章超阈值仍独占一卷。 */
    private fun chunkByThreshold(chapters: List<ChapterSource>, threshold: Int): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var start = 0
        var currentLen = 0
        chapters.forEachIndexed { index, chapter ->
            val len = chapter.charCount.coerceAtLeast(0)
            if (index == start) {
                currentLen = len
                return@forEachIndexed
            }
            if (currentLen + len <= threshold) {
                currentLen += len
            } else {
                ranges += start..index - 1
                start = index
                currentLen = len
            }
        }
        ranges += start..chapters.indices.last
        return ranges
    }

    /** 逐组生成安全文件名主干；占位 / 清洗 / 避让 / 截断 / 重名加序全部在此闭环并留痕。 */
    private fun nameSegments(
        bookTitle: String,
        chapters: List<ChapterSource>,
        groups: List<IntRange>,
        notes: MutableList<String>,
    ): List<PlanSegment> {
        val usedNames = mutableSetOf<String>()
        val usedLabels = mutableMapOf<String, Int>()
        return groups.mapIndexed { order, range ->
            val segmentNo = order + 1
            val titles = range.map { chapters[it].title }
            val rawLabel = segmentLabel(titles, range.first, notes)
            val label = resolveLabelDuplicate(rawLabel, usedLabels, notes)
            val negativeIndexes = range.filter { chapters[it].charCount < 0 }
            if (negativeIndexes.isNotEmpty()) {
                notes += "负字数兜底：目录下标 ${negativeIndexes.joinToString(",")} 字数为负，按 0 计"
            }
            val estimatedChars = range.sumOf { chapters[it].charCount.coerceAtLeast(0) }
            val baseName = assembleStem(bookTitle, segmentNo, label, notes)
            val fileName = resolveDuplicate(baseName, usedNames, notes)
            PlanSegment(
                segmentNo = segmentNo,
                startChapterIndex = range.first,
                endChapterIndex = range.last,
                label = label,
                estimatedChars = estimatedChars,
                fileName = fileName,
            )
        }
    }

    /** 段名章名部分：单章用其标题；多章用「首章名等N章」；空标题用「第N章」占位。 */
    private fun segmentLabel(
        titles: List<String>,
        firstIndex: Int,
        notes: MutableList<String>,
    ): String {
        val rawFirst = titles.first()
        val placeholder = FALLBACK_TITLE_FORMAT.format(firstIndex + 1)
        val firstTitle = if (rawFirst.isBlank()) {
            notes += "空章名占位：目录下标 $firstIndex 标题为空，用「$placeholder」占位"
            placeholder
        } else {
            rawFirst.trim()
        }
        return if (titles.size == 1) {
            firstTitle
        } else {
            "$firstTitle 等${titles.size}章"
        }
    }

    /** 拼主干名：书名_段序_章名；先清洗再保留名避让，超长再按头 + 段序 + 尾截断。 */
    private fun assembleStem(
        bookTitle: String,
        segmentNo: Int,
        label: String,
        notes: MutableList<String>,
    ): String {
        val cleanBook = cleanNamePart(bookTitle, notes, "书名")
        val cleanLabel = cleanNamePart(label, notes, "章名")
        val orderPart = segmentNo.toString()
        var stem = listOf(cleanBook, orderPart, cleanLabel).joinToString(NAME_SEPARATOR)
        stem = avoidReserved(stem, notes)
        if (stem.length > MAX_NAME_LENGTH) {
            stem = truncate(cleanBook, orderPart, cleanLabel, notes)
            stem = avoidReserved(stem, notes)
        }
        return stem
    }

    /** 清洗单个名称段：非法字符与控制符替换为 `_`；发生替换则在 notes 留痕。 */
    private fun cleanNamePart(raw: String, notes: MutableList<String>, partName: String): String {
        val replaced = ILLEGAL_CHAR_REGEX.replace(raw.trim()) { "_" }
        val controlStripped = replaced.map { ch ->
            if (ch.code < 32 || ch.code == 127) "_" else ch
        }.joinToString("")
        if (controlStripped != raw.trim()) {
            notes += "${partName}含非法字符或控制符，已替换为「$NAME_SEPARATOR」"
        }
        return controlStripped.ifBlank { raw.trim().ifBlank { NAME_SEPARATOR } }
    }

    /**
     * 保留名避让：主干名（去扩展名前）大小写不敏感命中设备名即加前缀并留痕。
     *
     * 命中口径：整段主干名是设备名，或主干名第一段（首个分隔符之前）是设备名；后者
     * 覆盖「书名即 CON、段序与章名在后」的常见组合，避免系统按设备名解析首段。
     */
    private fun avoidReserved(stem: String, notes: MutableList<String>): String {
        val base = stem.substringBefore('.').uppercase()
        val firstPart = base.substringBefore(NAME_SEPARATOR)
        if (base in RESERVED_NAMES || firstPart in RESERVED_NAMES) {
            notes += "保留名避让：主干名「$stem」命中 Windows 保留设备名，已加前缀「$RESERVED_PREFIX」"
            return RESERVED_PREFIX + stem
        }
        return stem
    }

    /** 超长截断：保留书名头部 + 段序 + 章名尾部，中段舍弃；截断动作在 notes 留痕。 */
    private fun truncate(
        cleanBook: String,
        orderPart: String,
        cleanLabel: String,
        notes: MutableList<String>,
    ): String {
        val separators = NAME_SEPARATOR.length * 2
        val budget = MAX_NAME_LENGTH - separators - orderPart.length
        val headLen = (budget / 2).coerceAtLeast(1)
        val tailLen = (budget - headLen).coerceAtLeast(1)
        val head = cleanBook.take(headLen)
        val tail = cleanLabel.takeLast(tailLen)
        val truncated = listOf(head, orderPart, tail).joinToString(NAME_SEPARATOR)
        notes += "超长截断：名称超过 $MAX_NAME_LENGTH 字符，按书名头部 + 段序 + 章名尾部截断"
        return truncated
    }

    /**
     * 段内章名去重：同名章名第 2、3…份在章名主干追加 `(2)(3)` 后缀；段序号不在此步撤换。
     * 判重键为段名章名部分（不含书名 / 段序号），避免不同段序被误判重名。
     */
    private fun resolveLabelDuplicate(
        label: String,
        usedLabels: MutableMap<String, Int>,
        notes: MutableList<String>,
    ): String {
        val seen = usedLabels[label] ?: 0
        if (seen == 0) {
            usedLabels[label] = 1
            return label
        }
        val suffixNo = seen + 1
        usedLabels[label] = suffixNo
        notes += "重名加序：章名「$label」重复出现，第 $suffixNo 份在段内追加后缀「${DUPLICATE_SUFFIX_FORMAT.format(suffixNo)}」"
        return "$label${DUPLICATE_SUFFIX_FORMAT.format(suffixNo)}"
    }

    /** 重名加序：首个占用原名；同名第 2、3…个追加 `(2)(3)`；加序后超长再截基名。 */
    private fun resolveDuplicate(
        baseName: String,
        usedNames: MutableSet<String>,
        notes: MutableList<String>,
    ): String {
        if (baseName !in usedNames) {
            usedNames += baseName
            return baseName
        }
        var suffixNo = 2
        var candidate = "${baseName}${DUPLICATE_SUFFIX_FORMAT.format(suffixNo)}"
        while (candidate in usedNames) {
            suffixNo += 1
            candidate = "${baseName}${DUPLICATE_SUFFIX_FORMAT.format(suffixNo)}"
        }
        if (candidate.length > MAX_NAME_LENGTH) {
            val suffix = DUPLICATE_SUFFIX_FORMAT.format(suffixNo)
            val fitBase = baseName.take(MAX_NAME_LENGTH - suffix.length)
            candidate = fitBase + suffix
        }
        notes += "重名加序：「$baseName」重复出现，第 $suffixNo 份追加后缀「$DUPLICATE_SUFFIX_FORMAT」"
        usedNames += candidate
        return candidate
    }
}

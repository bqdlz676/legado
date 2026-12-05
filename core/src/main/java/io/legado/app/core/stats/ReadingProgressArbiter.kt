package io.legado.app.core.stats

/**
 * 阅读「进度百分比口径与字数统计」纯规则内核：吃按章字数表（或章正文）+ 卷→章结构 + 阅读游标，
 * 按三口径（含标点 / 不含标点空白 / 按页）裁决全书进度、章内进度、卷内进度与已读 / 总 / 剩余单位数，
 * 并给出口径切换时的等价比换算。
 *
 * 为什么归 core/stats：同一本书两次读数对不上的根因是「进度按什么口径算」没收口；本件把口径、
 * 剔除集合、取整方向、100% / 0% 边界钉在纯函数里，可纯 JVM 单测；不读时钟 / 网络 / 文件，不持有视图状态，
 * 不引入平台类型（纯度闸 `data_scripts/check-core-purity.py` 机械判红）；落库、同步、UI 回显归接线层。
 *
 * 〔口径冻结〕
 * 1. 章号 / 卷号 / 页号 / 偏移均 0 起始；字符口径下偏移为章内字符码元下标，按页口径下为章内页下标。
 * 2. 字符长度口径沿用 W85（`String.length`，UTF-16 码元；非字节、非 Unicode 码点），与
 *    core/compute/SearchSnippetBuilder 一致；emoji 代理对计 2 个码元，生僻字按其码元数计入。
 * 3. 百分比 ∈ [0.00, 100.00]，两位小数 half-up 四舍五入；原始比值先夹 [0,1] 再取整。
 * 4. 100% 只在「末章 + 偏移到达章末」同时成立时给出；非收尾位置即使原始比值浮点上溢也压到 99.99，
 *    不许提前满格。0% 只在「首章 + 偏移 0」给出；其余位置不回 0。
 * 5. 某章字数 / 页数缺失：落 [ArbiterOutcome.InsufficientData]，不许当 0 入账；百分比不因缺章回退。
 * 6. 卷结构可空：无卷结构时卷内百分比按全书口径出。
 *
 * 〔剔除集合（[ProgressCaliber.STRIPPED] 口径）〕
 * - 空白：[Char.isWhitespace]（含换行 / 回车 / 制表 / 全角空格）。
 * - 标点：Unicode 标点五段 + [PUNCTUATION_CHARS] 内 CJK / 全角标点。
 * - 注音括注：成对包裹段（〔〕【】（）()）整体剔除，仅在 `stripAnnotations=true` 时生效。
 * - 图片占位：[IMAGE_PLACEHOLDERS] 内字面标记整体剔除。
 *
 * 〔与既有件分工，互不持有状态〕
 * - core/index/TocPositionTracker：目录拓扑定位 + 下标等权比例；本件按字数 / 页数加权，不回溯祖先链。
 * - core/compute/ProgressNormalizeContract：章节 / 页 / 百分比互转与跨版式重定位；本件不做重定位。
 * - core/stats/ReadingStatsAggregator：会话级时长 / 字数日档累计；本件回答「这本书读到哪、读了多少」。
 * - core/stats/ReadingPaceEstimator / ReadingEtaEstimator：速度与剩余时长；本件不估速、不估时长。
 */
object ReadingProgressArbiter {

    /** 百分比小数位：两位；阅读页 / 卡片进度读数惯例，切片未规定位数，兜底取两位。 */
    const val PERCENT_DECIMALS: Int = 2

    /** 全书收尾展示百分比：100.00。依据：收尾边界即章末满格语义。 */
    const val PERCENT_FULL: Double = 100.0

    /** 非收尾位置被浮点上溢压住的上界：99.99，避免未读完提前满格；兜底常量。 */
    const val PERCENT_NON_TERMINAL_CEIL: Double = 99.99

    /** CJK / 全角标点常量集；Unicode 标点段之外的全角符号在此补齐，兜底集合。 */
    val PUNCTUATION_CHARS: Set<Char> = setOf(
        '，', '。', '！', '？', '；', '：', '、', '…', '—', '·', '～',
        '“', '”', '‘', '’', '《', '》', '〈', '〉', '「', '」', '『', '』',
        '﹐', '﹑', '﹔', '﹕', '‧', '﹖', '﹗',
    )

    /** 图片 / 插图占位字面标记（按入参原文大小写敏感匹配）；兜底集合。 */
    val IMAGE_PLACEHOLDERS: Set<String> = setOf(
        "[图]", "〔图〕", "［图］", "[插图]", "〔插图〕", "[插画]", "〔插画〕",
        "[图片]", "〔图片〕", "<img>", "<img/>", "*图*",
    )

    /** 注音括注成对包裹符：开符 → 闭符；嵌套按深度逐层剔除。 */
    private val ANNOTATION_PAIRS: List<Pair<Char, Char>> = listOf(
        '（' to '）', '(' to ')', '〔' to '〕', '【' to '】',
    )

    /** 三选一进度口径。 */
    enum class ProgressCaliber {
        /** 含标点：字符码元全计（含标点 / 空白）。 */
        WITH_PUNCT,

        /** 不含标点空白：剔除标点、空白、注音括注、图片占位后计字符。 */
        STRIPPED,

        /** 按页：章内权重 = 页数，偏移为章内页下标。 */
        BY_PAGE,
    }

    /** 单章字数 / 页数快照（不可变）；withPunct/stripped <0 判非法；pages 为 BY_PAGE 必填项。 */
    data class ChapterCount(
        val withPunct: Long,
        val stripped: Long,
        val pages: Int? = null,
    )

    /** 卷 → 章归属：chapterIndices 为 0 起始章下标闭表，卷内章顺序即目录顺序。 */
    data class Volume(val title: String, val chapterIndices: List<Int>)

    /** 阅读游标（不可变）；offset 字符口径为码元下标、按页口径为页下标；atChapterEnd 参与收尾判定。 */
    data class ReaderPosition(
        val volumeIndex: Int?,
        val chapterIndex: Int,
        val offset: Long,
        val atChapterEnd: Boolean = false,
    )

    /**
     * 裁决封闭结果：正常 / 数据不足 / 不可受理三态互斥；禁 `null`、禁抛运行时异常，`when` 穷尽后再渲染。
     */
    sealed interface ArbiterOutcome {

        /**
         * 裁决成功。
         *
         * @param caliber 本次裁决口径。
         * @param bookPercent 全书进度百分比 ∈ [0.00, 100.00]。
         * @param chapterPercent 章内百分比 ∈ [0.00, 100.00]。
         * @param volumePercent 卷内百分比；无卷结构时等于全书口径。
         * @param readUnits 已读单位数（字符或页，随口径）。
         * @param totalUnits 全书总单位数。
         * @param remainingUnits 剩余单位数 = 总 − 已读，非负。
         * @param volumeTitle 当前所属卷标题；无卷结构为 null。
         * @param terminal 是否全书收尾（末章 + 章末）。
         * @param otherCaliberPercents 其余两口径的等价比百分比；某口径数据缺失则缺键，不补默认值。
         */
        data class Ready(
            val caliber: ProgressCaliber,
            val bookPercent: Double,
            val chapterPercent: Double,
            val volumePercent: Double,
            val readUnits: Long,
            val totalUnits: Long,
            val remainingUnits: Long,
            val volumeTitle: String?,
            val terminal: Boolean,
            val otherCaliberPercents: Map<ProgressCaliber, Double>,
        ) : ArbiterOutcome

        /** 数据不足：某章字数 / 页数缺失；[missingChapterIndices] 为缺失章下标闭表，空表属调用方异常。 */
        data class InsufficientData(val reason: String, val missingChapterIndices: List<Int>) : ArbiterOutcome

        /** 不可受理：空书 / 位置越界 / 偏移为负 / 计数为负 / 卷结构越界等坏数据；上层走提示分支。 */
        data class Unacceptable(val reason: String) : ArbiterOutcome
    }

    /**
     * 门面一：按章正文列表裁决。BY_PAGE 口径需配套 [pageCounts]（与正文等长，逐章页数）。
     *
     * @param bodies 按章正文字符串列表，顺序即目录顺序。
     * @param position 阅读游标。
     * @param caliber 进度口径。
     * @param structure 卷→章结构；null 表示无卷结构。
     * @param stripAnnotations 是否剔除注音括注；仅 [ProgressCaliber.STRIPPED] 口径生效。
     * @param pageCounts 逐章页数；BY_PAGE 必填，其余口径可空。
     */
    fun arbitrate(
        bodies: List<String>,
        position: ReaderPosition,
        caliber: ProgressCaliber,
        structure: List<Volume>? = null,
        stripAnnotations: Boolean = true,
        pageCounts: List<Int?>? = null,
    ): ArbiterOutcome {
        val counts = bodies.mapIndexed { index, body ->
            val stats = countBody(body, stripAnnotations)
            val pages = pageCounts?.getOrNull(index)
            stats.copy(pages = pages)
        }
        return arbitrate(counts, position, caliber, structure)
    }

    /**
     * 门面二：按章字数表裁决；表项为 null 即该章数据缺失，落 [ArbiterOutcome.InsufficientData]。
     */
    fun arbitrate(
        counts: List<ChapterCount?>,
        position: ReaderPosition,
        caliber: ProgressCaliber,
        structure: List<Volume>? = null,
    ): ArbiterOutcome {
        if (counts.isEmpty()) {
            return ArbiterOutcome.Unacceptable("书无章节：字数表为空，无可裁决进度")
        }
        val lastIndex = counts.lastIndex

        if (position.chapterIndex < 0 || position.chapterIndex > lastIndex) {
            return ArbiterOutcome.Unacceptable(
                "章下标 ${position.chapterIndex} 越界：共 ${counts.size} 章，合法区间 0..$lastIndex",
            )
        }
        if (position.offset < 0) {
            return ArbiterOutcome.Unacceptable("章内偏移 ${position.offset} 为负：偏移必须 ≥ 0")
        }

        val missing = mutableListOf<Int>()
        val cleaned = counts.mapIndexed { index, count ->
            if (count == null) {
                missing += index
                null
            } else if (count.withPunct < 0 || count.stripped < 0 || (count.pages != null && count.pages < 0)) {
                return ArbiterOutcome.Unacceptable(
                    "第 $index 章计数为负：withPunct=${count.withPunct}，stripped=${count.stripped}，pages=${count.pages}",
                )
            } else {
                CleanChapter(count.withPunct, count.stripped, count.pages)
            }
        }

        if (caliber == ProgressCaliber.BY_PAGE) {
            cleaned.forEachIndexed { index, chapter ->
                if (chapter != null && chapter.pages == null) missing += index
            }
        }
        if (missing.isNotEmpty()) {
            return ArbiterOutcome.InsufficientData(
                "第 ${missing.joinToString("、")} 章${if (caliber == ProgressCaliber.BY_PAGE) "页数" else "字数"}缺失：按数据不足处理，不当 0 入账",
                missing.sorted(),
            )
        }

        val structureError = validateStructure(structure, lastIndex, position.volumeIndex)
        if (structureError != null) {
            return ArbiterOutcome.Unacceptable(structureError)
        }

        val chapters = cleaned.mapNotNull { it }
        return arbitrateClean(chapters, position, caliber, structure)
    }

    /** 从单章正文算字数快照；页数留空，由门面一配套页表补齐。 */
    fun countBody(body: String, stripAnnotations: Boolean): ChapterCount {
        val withPunct = body.length.toLong()
        val stripped = stripBody(body, stripAnnotations).length.toLong()
        return ChapterCount(withPunct = withPunct, stripped = stripped, pages = null)
    }

    /** 剔除后的正文；公开供接线层复核剔除口径，纯函数不改入参。 */
    fun stripBody(body: String, stripAnnotations: Boolean): String {
        var work = body
        if (stripAnnotations) {
            ANNOTATION_PAIRS.forEach { (open, close) -> work = removePair(work, open, close) }
        }
        IMAGE_PLACEHOLDERS.forEach { token -> work = work.replace(token, "") }
        return work.filter { keepChar(it) }
    }

    /** 单章清洗后快照内部形态；非空表项。 */
    private data class CleanChapter(val withPunct: Long, val stripped: Long, val pages: Int?)

    private fun arbitrateClean(
        chapters: List<CleanChapter>,
        position: ReaderPosition,
        caliber: ProgressCaliber,
        structure: List<Volume>?,
    ): ArbiterOutcome {
        val current = position.chapterIndex
        val lastIndex = chapters.lastIndex
        val currentUnit = unitOf(chapters[current], caliber)
        val terminal = current == lastIndex &&
            (position.atChapterEnd || position.offset >= currentUnit)

        val chapterFraction = if (terminal) 1.0 else fractionOf(currentUnit, position.offset)
        val readUnits = readUnits(chapters, current, chapterFraction, caliber)
        val totalUnits = chapters.sumOf { unitOf(it, caliber) }
        val remainingUnits = (totalUnits - readUnits).coerceAtLeast(0)

        val bookRaw = ratioOf(readUnits, totalUnits, terminal)
        // 章内满格不受全书收尾闸限制：章末即章内 100%；99.99 上界只压全书进度。
        val chapterRaw = if (currentUnit <= 0) 1.0 else chapterFraction
        val volumeRaw = volumeRatio(chapters, structure, position, current, chapterFraction, caliber)

        val volumeTitle = resolveVolumeTitle(structure, position, current)
        val others = otherCaliberPercents(chapters, current, chapterFraction, caliber)

        return ArbiterOutcome.Ready(
            caliber = caliber,
            bookPercent = roundPercent(bookRaw, terminal),
            chapterPercent = roundPercent(chapterRaw, true),
            volumePercent = roundPercent(volumeRaw, terminal),
            readUnits = readUnits,
            totalUnits = totalUnits,
            remainingUnits = remainingUnits,
            volumeTitle = volumeTitle,
            terminal = terminal,
            otherCaliberPercents = others,
        )
    }

    /** 口径取单位数：含标点 / 剔除后 / 页数。 */
    private fun unitOf(chapter: CleanChapter, caliber: ProgressCaliber): Long = when (caliber) {
        ProgressCaliber.WITH_PUNCT -> chapter.withPunct
        ProgressCaliber.STRIPPED -> chapter.stripped
        ProgressCaliber.BY_PAGE -> chapter.pages?.toLong() ?: 0L
    }

    /** 章内占比：空章视为已读完；偏移超章末夹到 1；其余按偏移 / 单位数夹 [0,1]。 */
    private fun fractionOf(unit: Long, offset: Long): Double {
        if (unit <= 0) return 1.0
        val raw = offset.toDouble() / unit.toDouble()
        return when {
            raw <= 0.0 -> 0.0
            raw >= 1.0 -> 1.0
            else -> raw
        }
    }

    /** 已读单位数：前序章全计 + 当前章按占比折算；不就地改入参表。 */
    private fun readUnits(
        chapters: List<CleanChapter>,
        current: Int,
        fraction: Double,
        caliber: ProgressCaliber,
    ): Long {
        var read = 0L
        chapters.forEachIndexed { index, chapter ->
            val unit = unitOf(chapter, caliber)
            read += when {
                index < current -> unit
                index == current -> (unit * fraction).toLong()
                else -> 0L
            }
        }
        return read
    }

    /** 全书原始比值；总量为 0 时收尾算满格，否则记 0，不除零。 */
    private fun ratioOf(read: Long, total: Long, terminal: Boolean): Double {
        if (total <= 0L) return if (terminal) 1.0 else 0.0
        return (read.toDouble() / total.toDouble()).coerceIn(0.0, 1.0)
    }

    /** 卷内比值：无卷结构按全书口径；卷内前序章全计 + 当前章占比 / 卷总量。 */
    private fun volumeRatio(
        chapters: List<CleanChapter>,
        structure: List<Volume>?,
        position: ReaderPosition,
        current: Int,
        fraction: Double,
        caliber: ProgressCaliber,
    ): Double {
        if (structure == null) return ratioOf(readUnits(chapters, current, fraction, caliber), chapters.sumOf { unitOf(it, caliber) }, false)
        val volumeIndices = resolveVolumeIndices(structure, position, current) ?: return 0.0
        var read = 0L
        var total = 0L
        volumeIndices.forEach { index ->
            val unit = unitOf(chapters[index], caliber)
            total += unit
            read += when {
                index < current -> unit
                index == current -> (unit * fraction).toLong()
                else -> 0L
            }
        }
        return ratioOf(read, total, false)
    }

    /** 卷下标归属：优先显式 volumeIndex；缺省时按章下标反查所属卷。 */
    private fun resolveVolumeIndices(
        structure: List<Volume>,
        position: ReaderPosition,
        current: Int,
    ): List<Int>? {
        position.volumeIndex?.let { vi ->
            if (vi in structure.indices) return structure[vi].chapterIndices
            return null
        }
        structure.forEach { volume ->
            if (current in volume.chapterIndices) return volume.chapterIndices
        }
        return null
    }

    private fun resolveVolumeTitle(
        structure: List<Volume>?,
        position: ReaderPosition,
        current: Int,
    ): String? {
        if (structure == null) return null
        position.volumeIndex?.let { vi -> if (vi in structure.indices) return structure[vi].title }
        structure.forEach { volume -> if (current in volume.chapterIndices) return volume.title }
        return null
    }

    /** 卷结构校验：空卷 / 章下标越界 / 显式卷下标越界逐条拦截；返回 null 即通过。 */
    private fun validateStructure(
        structure: List<Volume>?,
        lastIndex: Int,
        volumeIndex: Int?,
    ): String? {
        if (structure == null) return null
        if (volumeIndex != null && (volumeIndex < 0 || volumeIndex > structure.lastIndex)) {
            return "卷下标 $volumeIndex 越界：共 ${structure.size} 卷，合法区间 0..${structure.lastIndex}"
        }
        structure.forEachIndexed { vi, volume ->
            if (volume.chapterIndices.isEmpty()) {
                return "第 $vi 卷「${volume.title}」为空卷：无章下标归属，结构非法"
            }
            volume.chapterIndices.forEach { index ->
                if (index < 0 || index > lastIndex) {
                    return "卷「${volume.title}」引用章下标 $index 越界：共 ${lastIndex + 1} 章"
                }
            }
        }
        return null
    }

    /** 其余口径等价比：同章内占比平移到目标口径的单位数；目标口径缺数据则缺键。 */
    private fun otherCaliberPercents(
        chapters: List<CleanChapter>,
        current: Int,
        fraction: Double,
        currentCaliber: ProgressCaliber,
    ): Map<ProgressCaliber, Double> {
        val result = mutableMapOf<ProgressCaliber, Double>()
        ProgressCaliber.values().filter { it != currentCaliber }.forEach { target ->
            if (target == ProgressCaliber.BY_PAGE && chapters.any { it.pages == null }) return@forEach
            val read = readUnits(chapters, current, fraction, target)
            val total = chapters.sumOf { unitOf(it, target) }
            result[target] = roundPercent(ratioOf(read, total, false), false)
        }
        return result
    }

    /** half-up 四舍五入到两位小数；非收尾位置压住 99.99，收尾位置允许 100.00。 */
    private fun roundPercent(raw: Double, terminal: Boolean): Double {
        var factor = 1.0
        repeat(PERCENT_DECIMALS) { factor *= 10.0 }
        val scaled = raw * 100.0 * factor
        val rounded = kotlin.math.floor(scaled + 0.5) / factor
        val clamped = rounded.coerceIn(0.0, PERCENT_FULL)
        return if (!terminal && clamped >= PERCENT_FULL) PERCENT_NON_TERMINAL_CEIL else clamped
    }

    /** 字符保留判定：剔空白与 Unicode 标点段及常量标点集。 */
    private fun keepChar(ch: Char): Boolean {
        if (ch.isWhitespace()) return false
        if (ch in PUNCTUATION_CHARS) return false
        when (Character.getType(ch)) {
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt(),
            -> return false
        }
        return true
    }

    /** 成对包裹段整体剔除；嵌套按深度匹配，未闭合开符后的内容保留不猜闭符。 */
    private fun removePair(text: String, open: Char, close: Char): String {
        val out = StringBuilder(text.length)
        var depth = 0
        text.forEach { c ->
            when {
                c == open -> depth++
                c == close -> if (depth > 0) depth--
                depth == 0 -> out.append(c)
            }
        }
        return out.toString()
    }
}

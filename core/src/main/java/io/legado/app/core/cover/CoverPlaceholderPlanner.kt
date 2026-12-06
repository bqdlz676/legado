package io.legado.app.core.cover

/**
 * 无封面书「以书名作封面」的占位方案裁决内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：书架格在没有封面图时，规格口径是「无封面图。书名就是封面。」
 * （`docs/落文-规格切片/切片-10-书架页.md:22`）。本件只裁决「用书名里的哪一两个字、
 * 落什么色、字号占格宽多少、横排还是竖排、留多少白、为什么这么选」，输出全是描述性
 * 字段；不出位图、不碰绘制句柄、不读平台状态。沉到 core 可被纯 JVM 单测，接线层只按
 * 结论调绘制端口。同输入两次裁决一致（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔口径冻结〕
 * - 色板只取 P1 规格五色：墨色 / 石青 / 落文金 / 绢帛底 / 纸白；前景只取前三，底色只取
 *   后二，禁紫靛、禁 Material 默认色。
 * - 取字：去书名号与丛书前缀 → 按副标题分隔符切主标题 → 跳过纯标点 / 空白 / emoji /
 *   前导数字 → 中文取首 1–2 字；纯英文退化为首字母大写；单字书名保留 1 字；超长只取前 2 字。
 * - 配色：按书名码点序列自实现 FNV-1a 32 位稳定散列，前景 mod 3、底色取散列第 2 位；
 *   不用平台 `String.hashCode`（按 UTF-16 码元、分布弱、跨实现口径可能漂移）。
 * - 边界全部 sealed：格宽 / 格高非法、书名归一后无可用字各有封闭分支，禁 null、禁静默
 *   降级、禁空白态；无可用字时明确告知宿主落纸白底空卡、不绘字。
 *
 * 〔规格回源〕切片-10 只给「书名竖排 22sp 墨色加粗」的观感口径，未给占位字号百分比、
 * 留白比例与配色轮换规则；故字号档百分比、留白比例、散列取模分组均按常见书封占位口径
 * 自主兜底，待 B 段对齐设计令牌（见报告参数表）。
 */
object CoverPlaceholderPlanner {

    /**
     * P1 规格五色；[label] 为对外回源色名，禁改字（验收按色名逐字对照）。
     *
     * 前景组 [FOREGROUND] 为深墨 / 石青 / 落文金，可压在绢帛 / 纸白底上；
     * 底色组 [BACKGROUND] 为绢帛底 / 纸白，不进前景轮换，避免浅字压浅底失对比。
     */
    enum class PlaceholderColor(val label: String) {
        /** 墨色：正文主色，最深，默认第一前景。 */
        INK("墨色"),

        /** 石青：冷色前景，规格增补提示色。 */
        AZURITE("石青"),

        /** 落文金：暖色前景，对应规格暖金辉光语境。 */
        GOLD("落文金"),

        /** 绢帛底：卡片 / Sheet 绢帛微黄，底色组。 */
        SILK("绢帛底"),

        /** 纸白：阅读页纸白，底色组。 */
        PAPER("纸白");
    }

    /** 前景三色轮换组；散列 mod 3 落此表。 */
    private val FOREGROUND: List<PlaceholderColor> = listOf(
        PlaceholderColor.INK,
        PlaceholderColor.AZURITE,
        PlaceholderColor.GOLD,
    )

    /** 底色二选组；散列位落此表。 */
    private val BACKGROUND: List<PlaceholderColor> = listOf(
        PlaceholderColor.SILK,
        PlaceholderColor.PAPER,
    )

    /**
     * 字号档：按占位字数分两档，档值为「占封面格宽的百分比」。
     *
     * 单字大档 0.62：一个字撑住格宽主视觉；双字主档 0.40：两字并列仍留两侧呼吸。
     * 规格未给百分比，数值按书封占位观感兜底（W21：规格缺项标注兜底）。
     */
    enum class SizeTier(
        /** 档名（对外回源）。 */
        val label: String,
        /** 本档适配的占位字数。 */
        val glyphCount: Int,
        /** 字号占格宽比例（0..1）。 */
        val widthFraction: Double,
    ) {
        /** 单字大档：1 字，占格宽 62%。 */
        SINGLE_LARGE("单字大档", 1, 0.62),

        /** 双字主档：2 字，占格宽 40%。 */
        DOUBLE_MAIN("双字主档", 2, 0.40);
    }

    /** 占位字数硬顶：超长书名只取前 2 字，禁第三字上封。 */
    private const val MAX_GLYPHS: Int = 2

    /** 单字档留白比例（占格宽的边距份额）。 */
    private const val MARGIN_SINGLE: Double = 0.18

    /** 双字档留白比例。 */
    private const val MARGIN_DOUBLE: Double = 0.15

    /** 极端宽高比阈值：高 / 宽 ≥ 此值判瘦长格，理由里打标并强制竖排。 */
    private const val EXTREME_ASPECT: Double = 10.0

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史配色全部漂移，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即配色口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：乘 / 异或按低 32 位回绕，与无符号 32 位结果逐位一致。 */
    private const val MASK32: Long = 0xFFFFFFFFL

    /** 包裹书名号：成对出现，归一阶段从首尾剥除。 */
    private val WRAP_BRACKETS: Set<Char> = setOf(
        '《', '》', '「', '」', '『', '』', '〈', '〉',
        '“', '”', '‘', '’', '"', '\'',
    )

    /** 副标题 / 分隔符：命中即切段，主标题取第一段非丛书标签。 */
    private val SEPARATORS: Set<Char> = setOf(
        '：', ':', "——".first(), '—', '·', '・', '｜', '|',
    )

    /** Unicode 标点一般类别（[Character.getType] 返回的类别号）；五类标点统一按可忽略处理。 */
    private val PUNCTUATION_TYPES: Set<Int> = setOf(
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
    )

    /** 丛书 / 总集类前缀词：含这些词的段视为丛书名，让位给后续主标题段。 */
    private val SERIES_WORDS: List<String> = listOf("丛书", "文集", "全集", "选集", "丛刊", "集成")

    /**
     * 裁决结果封闭族：成立 / 格非法 / 书名无可用字，互斥，禁 null 兜底。
     */
    sealed interface CoverPlaceholderPlan {

        /**
         * 裁决成立：占位字、前景色、底色、字号档、是否竖排、留白比例与依据码齐备。
         *
         * @property glyph 占位用字（1–2 字；纯英文为 1 个大写首字母）
         * @property foreground 前景色（墨色 / 石青 / 落文金之一）
         * @property background 底色（绢帛底 / 纸白之一）
         * @property sizeTier 字号档（占格宽百分比见 [SizeTier.widthFraction]）
         * @property vertical true = 竖排；false = 横排
         * @property marginFraction 留白比例（边距占格宽份额，0..1）
         * @property reason 依据码：一句说明取字 / 配色 / 档位 / 横竖排的来由
         */
        data class Decided(
            val glyph: String,
            val foreground: PlaceholderColor,
            val background: PlaceholderColor,
            val sizeTier: SizeTier,
            val vertical: Boolean,
            val marginFraction: Double,
            val reason: String,
        ) : CoverPlaceholderPlan

        /** 格尺寸非法态：宽或高 ≤0；不静默按零尺寸排版。 */
        data class InvalidCell(
            /** 传入格宽（非法值原样回传留痕）。 */
            val cellWidth: Int,
            /** 传入格高（非法值原样回传留痕）。 */
            val cellHeight: Int,
            /** 非法原因。 */
            val reason: String,
        ) : CoverPlaceholderPlan

        /** 书名无可用字态：归一后只剩标点 / 空白 / emoji / 数字；不兜底成默认字。 */
        data class UnusableTitle(
            /** 原始书名（原样回传留痕）。 */
            val rawTitle: String,
            /** 归一后的残留片段（便于宿主回查清洗口径）。 */
            val residue: String,
            /** 降级语义：宿主落纸白底空卡、不绘字。 */
            val reason: String,
        ) : CoverPlaceholderPlan
    }

    /**
     * 裁一路封面占位方案。纯函数：同输入两次结果一致；不读时钟、不读随机数、不读网络。
     *
     * 校验顺序固定：格尺寸非法 → 书名归一取字 → 无可用字 → 散列配色 → 字号档 → 横竖排 →
     * 留白。顺序写死是为了同输入两次走同一分支，保证确定性。
     *
     * @param title 书名原文；空串 / null 走 [CoverPlaceholderPlan.UnusableTitle]
     * @param author 作者（可选；本件不参与取字与配色，仅留作接线层回显）
     * @param cellWidth 封面格宽（设计像素），≤0 走 [CoverPlaceholderPlan.InvalidCell]
     * @param cellHeight 封面格高（设计像素），≤0 走 [CoverPlaceholderPlan.InvalidCell]
     * @param bodyFontSizeSp 正文字号基准（sp）；仅作参照记入依据码，档位仍按格宽百分比出；
     *   ≤0 表示调用方未给基准，理由里标注「基准缺省」
     * @param preferVertical 竖排偏好；中文瘦长格在偏好关闭时仍按竖排，英文默认横排
     */
    fun plan(
        title: String?,
        author: String? = null,
        cellWidth: Int,
        cellHeight: Int,
        bodyFontSizeSp: Double = 0.0,
        preferVertical: Boolean = false,
    ): CoverPlaceholderPlan {
        if (cellWidth <= 0 || cellHeight <= 0) {
            return CoverPlaceholderPlan.InvalidCell(
                cellWidth = cellWidth,
                cellHeight = cellHeight,
                reason = "封面格宽或高 ≤ 0：${cellWidth}×${cellHeight}；不按零尺寸排版",
            )
        }

        val rawTitle = title ?: ""
        val normalized = normalizeTitle(rawTitle)
        val codepoints = collectUsableCodepoints(normalized)
        if (codepoints.isEmpty()) {
            return CoverPlaceholderPlan.UnusableTitle(
                rawTitle = rawTitle,
                residue = normalized,
                reason = "书名归一后无可用字（纯标点 / 空白 / emoji / 前导数字）；" +
                    "降级语义：宿主落纸白底空卡，不绘占位字，不兜底默认字",
            )
        }

        val latin = isLatinCodepoint(codepoints.first())
        val glyphCount = if (latin) 1 else minOf(codepoints.size, MAX_GLYPHS)
        val glyph = buildGlyph(codepoints, glyphCount)
        val hash = stableHash(normalized)
        val foreground = FOREGROUND[(hash % FOREGROUND.size).toInt()]
        val background = BACKGROUND[((hash ushr 2) and 1L).toInt()]

        val sizeTier = if (glyphCount == 1) SizeTier.SINGLE_LARGE else SizeTier.DOUBLE_MAIN
        val marginFraction = if (sizeTier == SizeTier.SINGLE_LARGE) MARGIN_SINGLE else MARGIN_DOUBLE

        val aspect = cellHeight.toDouble() / cellWidth.toDouble()
        val extremeAspect = aspect >= EXTREME_ASPECT || aspect <= 1.0 / EXTREME_ASPECT
        val vertical = preferVertical || (!latin && cellHeight >= cellWidth) || extremeAspect

        val baselineNote = if (bodyFontSizeSp > 0) {
            "正文基准 ${bodyFontSizeSp}sp 仅作参照"
        } else {
            "正文字号基准缺省"
        }
        val aspectNote = if (extremeAspect) "；格形瘦长（比 ${"%.1f".format(aspect)}），强制竖排" else ""
        val reason = "依据码 TITLE-HEAD/HASH-MOD${FOREGROUND.size}/${sizeTier.label}/" +
            (if (vertical) "VERTICAL" else "HORIZONTAL") +
            "：主标题取${if (latin) "英文首字母" else "首字"}「$glyph」；" +
            "码点 FNV-1a 散列 ${hash.toString(16)} 落${foreground.label}，底色${background.label}；" +
            "${sizeTier.label}占格宽 ${"%.2f".format(sizeTier.widthFraction)}；$baselineNote$aspectNote"

        return CoverPlaceholderPlan.Decided(
            glyph = glyph,
            foreground = foreground,
            background = background,
            sizeTier = sizeTier,
            vertical = vertical,
            marginFraction = marginFraction,
            reason = reason,
        )
    }

    /**
     * 书名归一：剥首尾书名号 → 按分隔符切段 → 剔丛书标签段 → 拼回主标题段。
     *
     * 为什么单独抽出：清洗规则是纯字符串运算，与散列 / 排版决策解耦，便于单测逐段核对。
     */
    private fun normalizeTitle(raw: String): String {
        var s = raw.trim()
        // 循环剥除首尾包裹号（处理「《…》」双层包裹）。
        while (s.isNotEmpty() && s.first() in WRAP_BRACKETS && s.last() in WRAP_BRACKETS) {
            s = s.substring(1, s.length - 1).trim()
        }
        val segments = s.split(*SEPARATORS.toCharArray()).map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return s
        // 主标题 = 第一段不是丛书 / 总集标签的段；全是标签时回退第一段，不误删原文。
        val main = segments.firstOrNull { seg -> SERIES_WORDS.none { seg.contains(it) } } ?: segments.first()
        return main.trim()
    }

    /**
     * 收集可用码点：跳过空白 / 标点 / 格式符 / emoji；跳过首字母之前的前导数字前缀。
     *
     * 返回码点序列（非 BMP 字占一个码点），供取字与散列共用，保证两者口径一致。
     */
    private fun collectUsableCodepoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var leadingDigitSkipped = false
        val iter = text.codePoints().iterator()
        while (iter.hasNext()) {
            val cp = iter.nextInt()
            if (isIgnorable(cp)) continue
            if (!leadingDigitSkipped && isDigit(cp)) {
                // 前导数字前缀（如「1984 纪实」）跳过，等首个字母 / 汉字再计入。
                continue
            }
            leadingDigitSkipped = true
            out.add(cp)
        }
        return out
    }

    /** 组占位字：中文取前 [glyphCount] 码点；纯英文取首字母大写（1 字）；非 BMP 字按 1 字保留。 */
    private fun buildGlyph(codepoints: List<Int>, glyphCount: Int): String {
        val first = codepoints.first()
        if (isLatinCodepoint(first)) {
            return String(charArrayOf(Char(first).uppercaseChar()))
        }
        val take = codepoints.take(glyphCount)
        return take.joinToString("") { String(Character.toChars(it)) }
    }

    /** 码点是否拉丁字母（ASCII A–Z / a–z）。 */
    private fun isLatinCodepoint(cp: Int): Boolean = cp in 0x41..0x5A || cp in 0x61..0x7A

    /** 码点是否十进制数字。 */
    private fun isDigit(cp: Int): Boolean = cp in 0x30..0x39

    /** Unicode 标点与组合标记类别：书名号 / 引号 / 重音组合符等均不计入占位字。 */
    private val PUNCTUATION_OR_MARK_TYPES: Set<Int> = setOf(
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt(),
    )

    /** 可忽略字符：空白、标点、格式符、控制符、emoji 与变体选择符。 */
    private fun isIgnorable(cp: Int): Boolean {
        val type = Character.getType(cp)
        if (type == Character.SPACE_SEPARATOR.toInt() || type == Character.LINE_SEPARATOR.toInt() ||
            type == Character.PARAGRAPH_SEPARATOR.toInt() || type in PUNCTUATION_OR_MARK_TYPES ||
            type == Character.FORMAT.toInt() || type == Character.CONTROL.toInt()
        ) return true
        return isEmoji(cp)
    }

    /** emoji / 装饰符号块：不计入占位字，避免书封落一个图形符号。 */
    private fun isEmoji(cp: Int): Boolean = when {
        cp in 0x1F000..0x1FAFF -> true
        cp in 0x1F1E6..0x1F1FF -> true
        cp in 0x2600..0x27BF -> true
        cp == 0xFE0F -> true
        cp in 0x2B00..0x2BFF -> true
        else -> false
    }

    /**
     * FNV-1a 32 位稳定散列：按码点序列逐个异或再乘质数，低 32 位回绕。
     *
     * 不用 `String.hashCode` 的原因：后者按 UTF-16 码元求和、分布偏弱、对前缀与空串敏感，
     * 且不同运行时 / 语言实现口径不承诺一致；本件按码点自实现，跨 JVM 版本与移植到其他
     * 语言时同输入同散列，配色不漂移。
     */
    private fun stableHash(text: String): Long {
        var hash = FNV_OFFSET_BASIS
        val iter = text.codePoints().iterator()
        while (iter.hasNext()) {
            val cp = iter.nextInt()
            hash = (hash xor cp.toLong()) and MASK32
            hash = (hash * FNV_PRIME) and MASK32
        }
        return hash
    }
}

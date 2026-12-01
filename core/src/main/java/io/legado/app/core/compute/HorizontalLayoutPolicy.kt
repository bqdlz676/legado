package io.legado.app.core.compute

/**
 * 现代文学横排策略（纯函数内核，零 Android 依赖）。
 *
 * 为什么归 core：章节方向（横排 / 竖排 / 按段混合）是给定文本体裁特征后的规则判定，
 * 不触碰平台 `View`、不读皮肤与字号谱系；视觉样式（列宽、行距、字距、墨色）整层后置，
 * 本件只出布局方向决策，不出任何 px / 颜色 / 字体参数。
 *
 * 〔边界口径〕信号不足或字段非法时返回 [LayoutDecision.Undecided]，由上层走显式「待定」分支；
 * 禁默认竖排兜底、禁静默忽略、禁返回 `null`。所有阈值集中在本对象常量区，KDoc 写明依据。
 */
object HorizontalLayoutPolicy {

    /**
     * 残篇长度下限：段落均长低于此值视为残篇 / 目录片段。
     *
     * 依据：现代散文单段通常数十至上百字；不足 20 字的多为标题、对白残句或目录行，
     * 体裁信号不具方向代表性，不参与方向判定。
     */
    const val MIN_MEANINGFUL_PARAGRAPH_CHARS: Int = 20

    /**
     * 单字符 / 片段上限：均长 ≤ 此值时，语种与体裁信号都不足以判定方向。
     */
    const val SINGLE_CHARACTER_MAX_PARAGRAPH_CHARS: Int = 1

    /**
     * 超长连写判定下限：均长 ≥ 此值且无充分标点时，无法区分文言连写与现代无断句长段。
     *
     * 依据：正常白话长段即便较长，也会被句读标点切开；200 字以上仍近乎无标点的段落，
     * 方向歧义来自「体裁不明」而非排版选择，故落待定而不兜底。
     */
    const val LONG_RUNON_PARAGRAPH_CHARS: Int = 200

    /**
     * 稀疏标点密度下限：现代白话每百字通常有 3 个以上句读标点（，。！？、；：）；
     * 低于 0.03 视为断句信号不足，标题 / 体裁互证时按稀疏句读口径处理。
     */
    const val LOW_PUNCTUATION_DENSITY: Float = 0.03f

    /**
     * 依据文本特征给出章节排版方向决策。
     *
     * @param profile 文本特征（语种、段落均长、标点密度、西文混排、标题形态）；
     *   非法字段不抛异常，落 [LayoutDecision.Undecided]。
     * @return sealed 方向决策：[LayoutDecision.Horizontal] / [LayoutDecision.Vertical] /
     *   [LayoutDecision.PerParagraphMixed] / [LayoutDecision.Undecided]，每条带非空理由。
     */
    fun decide(profile: TextProfile): LayoutDecision {
        // 字段合法性边界：越界取值落 Undecided，不进入任何方向分支。
        if (profile.averageParagraphChars < 0) {
            return LayoutDecision.Undecided(
                "段落平均长度为负（${profile.averageParagraphChars}），字段非法，无法形成方向决策",
            )
        }
        if (profile.punctuationDensity < 0f || profile.punctuationDensity > 1f) {
            return LayoutDecision.Undecided(
                "标点密度越界（${profile.punctuationDensity}），应落在 [0, 1] 闭区间",
            )
        }

        // 空文本：长度为 0 且无西文混排、无标题形态，方向信号整体缺失。
        val isEmptySignal = profile.averageParagraphChars == 0 &&
            !profile.containsWesternMixed &&
            profile.chapterTitleShape == ChapterTitleShape.Undetermined
        if (isEmptySignal) {
            return LayoutDecision.Undecided(
                "空文本特征：无段落长度、无西文混排、无标题形态，方向信号缺失",
            )
        }

        // 单字符 / 片段：语种与体裁信号不足以判定。
        if (profile.averageParagraphChars <= SINGLE_CHARACTER_MAX_PARAGRAPH_CHARS) {
            return LayoutDecision.Undecided(
                "单字符 / 片段文本（均长 ${profile.averageParagraphChars} 字），语种与体裁信号不足",
            )
        }

        // 残篇长度：不足有意义段长下限，体裁信号不具代表性。
        if (profile.averageParagraphChars < MIN_MEANINGFUL_PARAGRAPH_CHARS) {
            return LayoutDecision.Undecided(
                "段落均长 ${profile.averageParagraphChars} 字，低于残篇下限 " +
                    "$MIN_MEANINGFUL_PARAGRAPH_CHARS 字，体裁信号不足",
            )
        }

        // 超长连写无标点：非古典语种下，现代长句与文言连写无法区分，不做方向兜底。
        val runOnWithoutPunctuation = profile.averageParagraphChars >= LONG_RUNON_PARAGRAPH_CHARS &&
            profile.punctuationDensity < LOW_PUNCTUATION_DENSITY
        if (runOnWithoutPunctuation && profile.language != TextLanguage.ClassicalChinese) {
            return LayoutDecision.Undecided(
                "段落均长 ${profile.averageParagraphChars} 字且标点密度 ${profile.punctuationDensity} " +
                    "低于稀疏下限 $LOW_PUNCTUATION_DENSITY，无断句信号，无法区分文言连写与现代长段",
            )
        }

        return when (profile.language) {
            TextLanguage.LatinScript -> LayoutDecision.Horizontal(
                "纯西文（拉丁字母体系），按字母文字横排惯例出横排决策",
            )
            TextLanguage.MixedScript -> LayoutDecision.PerParagraphMixed(
                "中西文混排：西文段按横排、汉文段逐段判定，整章不下单一方向",
            )
            TextLanguage.ClassicalChinese -> LayoutDecision.Vertical(
                "古典汉语文本，按传统汉籍竖排决策",
            )
            TextLanguage.ModernChinese -> decideModernChinese(profile)
            TextLanguage.Undetermined -> decideBySecondarySignals(profile)
        }
    }

    /** 现代汉语：体裁与标题 / 标点信号冲突时退按段混合，否则横排。 */
    private fun decideModernChinese(profile: TextProfile): LayoutDecision {
        val classicalTitleWithSparsePunctuation =
            profile.chapterTitleShape == ChapterTitleShape.ClassicalChapter &&
                profile.punctuationDensity < LOW_PUNCTUATION_DENSITY
        return if (classicalTitleWithSparsePunctuation) {
            LayoutDecision.PerParagraphMixed(
                "现代白话特征与古典章回标题、稀疏句读相互冲突，逐段判定方向",
            )
        } else {
            LayoutDecision.Horizontal("现代文学：白话长段配规范标点，按横排决策")
        }
    }

    /** 语种未明：用标题形态与标点密度互证；互证不成立则待定，不做默认方向兜底。 */
    private fun decideBySecondarySignals(profile: TextProfile): LayoutDecision {
        val classicalHint = profile.chapterTitleShape == ChapterTitleShape.ClassicalChapter &&
            profile.punctuationDensity < LOW_PUNCTUATION_DENSITY
        val modernHint = profile.chapterTitleShape == ChapterTitleShape.ModernNumeric &&
            profile.punctuationDensity >= LOW_PUNCTUATION_DENSITY
        return when {
            classicalHint -> LayoutDecision.Vertical(
                "语种未明，但标题为传统章回式且句读稀疏，按古典汉籍竖排决策",
            )
            modernHint -> LayoutDecision.Horizontal(
                "语种未明，但标题为现代序号式且标点充分，按现代横排决策",
            )
            else -> LayoutDecision.Undecided(
                "语种未明，标题形态与标点密度不足以互证体裁，方向待定",
            )
        }
    }
}

/** 语种分类标签（由上游特征统计侧给出；本件只消费标签，不做字符集扫描）。 */
enum class TextLanguage {
    /** 现代汉语汉字为主。 */
    ModernChinese,

    /** 古典 / 文言汉语为主。 */
    ClassicalChinese,

    /** 纯西文（拉丁字母等字母文字）。 */
    LatinScript,

    /** 中西文混排。 */
    MixedScript,

    /** 特征不足以判定语种。 */
    Undetermined,
}

/** 章节标题形态标签。 */
enum class ChapterTitleShape {
    /** 现代式标题：阿拉伯数字序号 / 现代章节编号（如「第一章」「1.1」）。 */
    ModernNumeric,

    /** 传统式标题：章回对仗 / 天干地支 / 卷次（如「第X回」「卷一」）。 */
    ClassicalChapter,

    /** 无标题或形态不足以判定。 */
    Undetermined,
}

/**
 * 文本特征画像（不可变；全部为已统计好的标量，本件不读原文、不做字符集扫描）。
 *
 * @param language 语种标签。
 * @param averageParagraphChars 段落平均字符数；负值属非法字段，空文本传 0。
 * @param punctuationDensity 句读标点占比，落在 [0, 1]；越界属非法字段。
 * @param containsWesternMixed 是否含西文混排。
 * @param chapterTitleShape 章节标题形态；无标题传 [ChapterTitleShape.Undetermined]，禁传 `null`。
 */
data class TextProfile(
    val language: TextLanguage,
    val averageParagraphChars: Int,
    val punctuationDensity: Float,
    val containsWesternMixed: Boolean,
    val chapterTitleShape: ChapterTitleShape,
)

/**
 * 排版方向决策（sealed 结果；每个分支带非空理由，供上层日志 / 设置回显）。
 *
 * 视觉样式不在本件：列宽、行距、字距、墨色、字号谱系由后置皮肤层消费决策结果。
 */
sealed class LayoutDecision {

    /** 决策理由（非空；说明触发了哪条规则，便于回源判定口径）。 */
    abstract val reason: String

    /** 横排：现代文学 / 纯西文。 */
    data class Horizontal(override val reason: String) : LayoutDecision()

    /** 竖排：古典汉籍 / 传统体裁。 */
    data class Vertical(override val reason: String) : LayoutDecision()

    /** 按段混合：章内段落方向不一，逐段由上层判定。 */
    data class PerParagraphMixed(override val reason: String) : LayoutDecision()

    /** 待定：信号不足或字段非法；上层走显式待定分支，禁回退默认竖排。 */
    data class Undecided(override val reason: String) : LayoutDecision()
}

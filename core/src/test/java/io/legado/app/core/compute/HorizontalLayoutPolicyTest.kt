package io.legado.app.core.compute

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HorizontalLayoutPolicy] 横排策略单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：现代白话横排、古典汉籍竖排、中西混排按段、信号不足落 Undecided；
 * 每条用例标注「改坏哪条生产规则会让它红」。理由非空由 [assertReasonNonBlank] 统一钉住。
 */
class HorizontalLayoutPolicyTest {

    private fun assertReasonNonBlank(decision: LayoutDecision) {
        // 红点：实现把理由写成空串 / 空白，本断言红；理由是上层回显与日志的唯一依据。
        assertTrue(decision.reason.isNotBlank())
    }

    @Test
    fun `纯现代文学白话长段规范标点出横排决策`() {
        // 红点：现代分支被错改成竖排 / 混合，或残篇 / 连写边界提前拦截本样本，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = 180,
            punctuationDensity = 0.05f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Horizontal)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `纯古典汉语文本配章回标题出竖排决策`() {
        // 红点：古典分支被错改成横排，或连写规则误拦古典样本，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ClassicalChinese,
            averageParagraphChars = 60,
            punctuationDensity = 0.01f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ClassicalChapter,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Vertical)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `中西文混排出按段混合决策整章不下单一方向`() {
        // 红点：混排被错归横排或竖排单一方向，断言会红。
        val profile = TextProfile(
            language = TextLanguage.MixedScript,
            averageParagraphChars = 120,
            punctuationDensity = 0.04f,
            containsWesternMixed = true,
            chapterTitleShape = ChapterTitleShape.Undetermined,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.PerParagraphMixed)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `空文本特征落待定分支不做默认竖排兜底`() {
        // 红点：空文本被兜底成竖排 / 横排，或返回 null，断言会红。
        val profile = TextProfile(
            language = TextLanguage.Undetermined,
            averageParagraphChars = 0,
            punctuationDensity = 0f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.Undetermined,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `单字符片段落待定分支语种体裁信号不足`() {
        // 红点：单字符被按语种默认方向兜底，断言会红。
        val profile = TextProfile(
            language = TextLanguage.Undetermined,
            averageParagraphChars = 1,
            punctuationDensity = 0.02f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.Undetermined,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `超长无标点现代文本落待定无法区分文言连写与现代长段`() {
        // 红点：连写样本被按现代横排兜底，或连写阈值 / 稀疏密度判定被改丢，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = 500,
            punctuationDensity = 0f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.Undetermined,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `纯西文拉丁字母体系出横排决策`() {
        // 红点：拉丁字母被错判竖排，断言会红。
        val profile = TextProfile(
            language = TextLanguage.LatinScript,
            averageParagraphChars = 120,
            punctuationDensity = 0.05f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Horizontal)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `缺字段标点密度越界落待定不静默忽略`() {
        // 红点：越界密度被 clamp 后参与方向判定，或字段非法直接抛异常，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = 180,
            punctuationDensity = -0.2f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `缺字段段落均长为负落待定不静默忽略`() {
        // 红点：负均长被兜底为 0 后走空文本 / 默认方向分支，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = -5,
            punctuationDensity = 0.04f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `残篇短段低于有意义长度下限落待定`() {
        // 红点：残篇长度未参与拦截，短段被按现代横排兜底，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = 8,
            punctuationDensity = 0.04f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `现代白话配古典标题稀疏句读信号冲突出按段混合`() {
        // 红点：冲突信号被强行归横排或竖排，混合分支缺失，断言会红。
        val profile = TextProfile(
            language = TextLanguage.ModernChinese,
            averageParagraphChars = 120,
            punctuationDensity = 0.01f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ClassicalChapter,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.PerParagraphMixed)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `语种未明但现代标题配充分标点互证为横排`() {
        // 红点：语种未明一律落待定，互证规则被改丢，断言会红。
        val profile = TextProfile(
            language = TextLanguage.Undetermined,
            averageParagraphChars = 90,
            punctuationDensity = 0.05f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.ModernNumeric,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Horizontal)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `语种未明标题标点互证不成立落待定`() {
        // 红点：互证失败被兜底成任一方向，断言会红。
        val profile = TextProfile(
            language = TextLanguage.Undetermined,
            averageParagraphChars = 90,
            punctuationDensity = 0.01f,
            containsWesternMixed = false,
            chapterTitleShape = ChapterTitleShape.Undetermined,
        )
        val decision = HorizontalLayoutPolicy.decide(profile)
        assertTrue(decision is LayoutDecision.Undecided)
        assertReasonNonBlank(decision)
    }
}

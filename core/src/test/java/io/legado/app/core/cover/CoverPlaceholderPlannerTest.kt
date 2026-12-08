package io.legado.app.core.cover

import io.legado.app.core.cover.CoverPlaceholderPlanner.CoverPlaceholderPlan
import io.legado.app.core.cover.CoverPlaceholderPlanner.CoverPlaceholderPlan.Decided
import io.legado.app.core.cover.CoverPlaceholderPlanner.CoverPlaceholderPlan.InvalidCell
import io.legado.app.core.cover.CoverPlaceholderPlanner.SizeTier
import io.legado.app.core.cover.CoverPlaceholderPlanner.CoverPlaceholderPlan.UnusableTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CoverPlaceholderPlanner] 无封面占位方案裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：书名号 / 丛书前缀 / 副标题切分取主标题；emoji、前导数字、
 * 纯标点跳过；中文 1–2 字、英文首字母大写；FNV 散列稳定配色；字号档 / 横竖排 / 留白；
 * 格非法与无可用字两类 sealed 边界。每条用例标注「改坏哪条生产规则会让它红」。
 */
class CoverPlaceholderPlannerTest {

    /** 前景三色名集合（P1 深色组）；改坏前景轮换表会让集合断言红。 */
    private val foregroundLabels = setOf("墨色", "石青", "落文金")

    /** 底色二色名集合（P1 浅色组）；改坏底色轮换表会让集合断言红。 */
    private val backgroundLabels = setOf("绢帛底", "纸白")

    /** 夹具快捷裁决；常用值可覆写，其余走 120×160 竖格、基准 16sp、不偏好竖排。 */
    private fun plan(
        title: String?,
        author: String? = null,
        width: Int = 120,
        height: Int = 160,
        bodyFontSizeSp: Double = 16.0,
        preferVertical: Boolean = false,
    ): CoverPlaceholderPlan = CoverPlaceholderPlanner.plan(
        title = title,
        author = author,
        cellWidth = width,
        cellHeight = height,
        bodyFontSizeSp = bodyFontSizeSp,
        preferVertical = preferVertical,
    )

    /** 从结果取 [Decided]；边界态直接抛错使用例可失败，不允许静默走兜底分支。 */
    private fun decided(plan: CoverPlaceholderPlan): Decided = when (plan) {
        is Decided -> plan
        is InvalidCell -> error("应为裁决成立态，实得 InvalidCell：${plan.reason}")
        is UnusableTitle -> error("应为裁决成立态，实得 UnusableTitle：${plan.reason}")
    }

    /** 主路径：带书名号的两字书名剥号后取前两字，落双字主档，色名在 P1 两组内。 */
    @Test
    fun cjkTwoCharTitleStripsBracketsAndPicksTwoGlyphs() {
        val result = decided(plan("《红楼梦》"))
        assertEquals("红楼", result.glyph)
        assertEquals(SizeTier.DOUBLE_MAIN, result.sizeTier)
        assertTrue(foregroundLabels.contains(result.foreground.label))
        assertTrue(backgroundLabels.contains(result.background.label))
        assertTrue(result.reason.contains("红楼"))
    }

    /** 单字书名：只保留 1 字，落单字大档，留白走单字档比例。 */
    @Test
    fun singleCharTitleKeepsOneGlyphAndLargeTier() {
        val result = decided(plan("《史》"))
        assertEquals("史", result.glyph)
        assertEquals(SizeTier.SINGLE_LARGE, result.sizeTier)
        assertEquals(0.18, result.marginFraction, 1e-9)
    }

    /** 直角引号包裹同样剥除；归一不残留引号字符。 */
    @Test
    fun cornerBracketsAreStripped() {
        val result = decided(plan("「论语」"))
        assertEquals("论语", result.glyph)
    }

    /** 副标题分隔：冒号后为副标题，主标题取冒号前一段。 */
    @Test
    fun subtitleAfterColonIsDropped() {
        val result = decided(plan("史记：太史公书"))
        assertEquals("史记", result.glyph)
    }

    /** 丛书前缀：含「丛书」的段让位，主标题取后续典籍名。 */
    @Test
    fun seriesPrefixSegmentYieldsToMainTitle() {
        val result = decided(plan("中华书局丛书·春秋左传"))
        assertEquals("春秋", result.glyph)
    }

    /** 空书名：归一后无可用字，落 UnusableTitle，不兜底默认字。 */
    @Test
    fun emptyTitleIsUnusable() {
        val result = plan("")
        assertTrue(result is UnusableTitle)
        val unusable = result as UnusableTitle
        assertTrue(unusable.reason.contains("纸白底空卡"))
    }

    /** 纯标点书名：冒号 / 破折号 / 间隔号全部不可用，落 UnusableTitle 并带回残留。 */
    @Test
    fun purePunctuationTitleIsUnusable() {
        val result = plan("：——·")
        assertTrue(result is UnusableTitle)
        val unusable = result as UnusableTitle
        assertTrue(unusable.residue.isNotEmpty())
        assertTrue(unusable.reason.contains("无可用字"))
    }

    /** 纯英文书名：退化为首字母大写，拉丁字默认横排。 */
    @Test
    fun pureEnglishTitleDegradesToUppercaseFirstLetter() {
        val result = decided(plan("Wuthering Heights"))
        assertEquals("W", result.glyph)
        assertFalse(result.vertical)
    }

    /** 英文前导数字前缀跳过：首个字母为 N，不取数字。 */
    @Test
    fun englishLeadingDigitsAreSkipped() {
        val result = decided(plan("1984 Nineteen Eighty-Four"))
        assertEquals("N", result.glyph)
    }

    /** 三十字超长书名：占位只取前 2 字，不溢出第三字。 */
    @Test
    fun overlongTitleIsCappedAtTwoGlyphs() {
        val longTitle = "床前明月光疑是地上霜举头望明月低头思故乡春晓不觉眠处处闻啼鸟"
        assertTrue(longTitle.length >= 30)
        val result = decided(plan(longTitle))
        assertEquals(2, result.glyph.codePointCount(0, result.glyph.length))
        assertEquals("床前", result.glyph)
    }

    /** emoji 跳过：📚 不计入占位字，取两侧可用汉字。 */
    @Test
    fun emojiCodepointsAreSkipped() {
        val withEmoji = "三体\uD83D\uDCDA科幻"
        val result = decided(plan(withEmoji))
        assertEquals("三体", result.glyph)
    }

    /** 罕见非 BMP 字（U+20000）按 1 字保留，档级不被代理对长度误判成双字档。 */
    @Test
    fun nonBmpRareCharKeptAsOneGlyph() {
        val rare = "\uD840\uDC00" // U+20000 𠀀
        val result = decided(plan(rare))
        assertEquals(0x20000, result.glyph.codePointAt(0))
        assertEquals(SizeTier.SINGLE_LARGE, result.sizeTier)
    }

    /** 格宽为 0：落 InvalidCell，不按零尺寸排版。 */
    @Test
    fun zeroCellWidthIsInvalidCell() {
        val result = plan("史记", width = 0, height = 160)
        assertTrue(result is InvalidCell)
        assertEquals(0, (result as InvalidCell).cellWidth)
    }

    /** 格高为 0：落 InvalidCell，宽高原样回传留痕。 */
    @Test
    fun zeroCellHeightIsInvalidCell() {
        val result = plan("史记", width = 120, height = 0)
        assertTrue(result is InvalidCell)
        assertEquals(0, (result as InvalidCell).cellHeight)
    }

    @Test
    fun negativeCellWidthIsInvalidCell() {
        val result = plan("史记", width = -8, height = 160)
        assertTrue(result is InvalidCell)
        assertEquals(-8, (result as InvalidCell).cellWidth)
    }

    @Test
    fun nullTitleIsUnusable() {
        assertTrue(plan(null) is UnusableTitle)
    }

    /** 极端瘦长格（1:10）：仍成立裁决，强制竖排并在依据码里打标。 */
    @Test
    fun extremeAspectRatioForcesVertical() {
        val result = decided(plan("史记", width = 40, height = 400))
        assertTrue(result.vertical)
        assertTrue(result.reason.contains("瘦长"))
    }

    /** 作者为空不影响裁决：可选作者缺省，主路径照常成立。 */
    @Test
    fun nullAuthorIsAcceptedAndDeterministic() {
        val first = decided(plan("史记", author = null))
        val second = decided(plan("史记", author = null))
        assertEquals(first, second)
    }

    /** 纯函数确定性：同输入两次裁决逐项相等，不读时钟 / 随机 / 网络。 */
    @Test
    fun sameInputProducesSameDecision() {
        val first = plan("春秋左传", author = "杜预")
        val second = plan("春秋左传", author = "杜预")
        assertEquals(first, second)
    }

    /** 配色稳定：同一书名两次调用前景 / 底色一致，散列不随调用序漂移。 */
    @Test
    fun colorAssignmentIsStableAcrossCalls() {
        val first = decided(plan("三国志"))
        val second = decided(plan("三国志"))
        assertEquals(first.foreground, second.foreground)
        assertEquals(first.background, second.background)
    }

    /** 色名约束：前景只落墨 / 石青 / 金，底色只落绢帛 / 纸白，禁紫靛与 Material 默认色。 */
    @Test
    fun paletteStaysWithinP1FiveColors() {
        val samples = listOf("论语", "道德经", "史记", "本草纲目", "西厢记", "聊斋志异")
        samples.forEach { title ->
            val result = decided(plan(title))
            assertTrue(foregroundLabels.contains(result.foreground.label))
            assertTrue(backgroundLabels.contains(result.background.label))
        }
    }

    /** 竖排偏好显式开启：英文书名也按偏好落竖排。 */
    @Test
    fun verticalPreferenceIsHonoredForEnglish() {
        val result = decided(plan("Robinson Crusoe", preferVertical = true))
        assertTrue(result.vertical)
    }

    /** 留白比例有界：落在 (0, 0.5) 之间，不出现负边距或压满整格。 */
    @Test
    fun marginFractionIsBounded() {
        val two = decided(plan("红楼梦"))
        val one = decided(plan("史"))
        assertTrue(two.marginFraction in 0.05..0.30)
        assertTrue(one.marginFraction in 0.05..0.30)
    }

    /** 正文字号基准缺省：依据码标注「基准缺省」，档位仍按格宽百分比出。 */
    @Test
    fun missingBodyBaselineIsNotedInReason() {
        val result = decided(plan("史记", bodyFontSizeSp = 0.0))
        assertTrue(result.reason.contains("基准缺省"))
    }

    /** 依据码回源：理由句同时带出占位字与前景色名，可供验收逐字核对。 */
    @Test
    fun reasonCarriesGlyphAndForegroundLabel() {
        val result = decided(plan("汉书"))
        assertTrue(result.reason.contains(result.glyph))
        assertTrue(result.reason.contains(result.foreground.label))
    }

    /** 十万次批量调用不抛异常：两遍全量对拍，逐条相等，批内无分叉。 */
    @Test
    fun batchOneHundredThousandIsDeterministic() {
        val batch = (0 until 100_000).map { i ->
            if (i % 2 == 0) "典籍$i" else "Volume$i"
        }
        val firstPass = batch.map { plan(it) }
        val secondPass = batch.map { plan(it) }
        assertEquals(firstPass, secondPass)
    }

    /** 十万次批量配色均匀：前景三桶与底色两桶计数落在期望带宽内（mod 散列均匀性）。 */
    @Test
    fun batchColorDistributionIsBalanced() {
        val n = 100_000
        val foregroundCounts = mutableMapOf<String, Int>()
        val backgroundCounts = mutableMapOf<String, Int>()
        repeat(n) { i ->
            val title = if (i % 2 == 0) "集部$i" else "Anthology$i"
            val result = decided(plan(title))
            foregroundCounts[result.foreground.label] =
                (foregroundCounts[result.foreground.label] ?: 0) + 1
            backgroundCounts[result.background.label] =
                (backgroundCounts[result.background.label] ?: 0) + 1
        }
        val expectedForeground = n / 3.0
        foregroundCounts.values.forEach { count ->
            assertTrue(count in (expectedForeground * 0.8).toInt()..(expectedForeground * 1.2).toInt())
        }
        val expectedBackground = n / 2.0
        backgroundCounts.values.forEach { count ->
            assertTrue(count in (expectedBackground * 0.9).toInt()..(expectedBackground * 1.1).toInt())
        }
    }
}

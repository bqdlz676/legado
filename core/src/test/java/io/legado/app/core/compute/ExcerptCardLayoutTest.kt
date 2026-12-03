package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExcerptCardSnapshot] 摘录分享卡三段排版与档位缩放疗单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：三档比例正排、双栏 / 单栏、缩字号档、下限整行截断、
 * 竖排决策、出处随字数增长、落款固定高、空 / 未知档位 / 留白超限 / 超上限 / 下限越界
 * 显式分支；每条用例标注「改坏哪条规则会让它红」。
 */
class ExcerptCardLayoutTest {

    private fun spec(
        excerpt: String = "春江潮水连海平，海上明月共潮生。滟滟随波千万里，何处春江无月明。",
        attribution: String = "《春江花月夜》· 张若虚", signoff: String = "落文摘录",
        ratio: CardRatio? = CardRatio.Square1x1, mode: WritingMode = WritingMode.Horizontal,
        width: Float = 60f, margin: Float = 4f, baseFont: Float = 18f,
        minFont: Float = 12f, lineSpacing: Float = 1.4f,
    ): ExcerptCardSpec = ExcerptCardSpec(
        ExcerptContent(excerpt, attribution, signoff), ratio, mode,
        width, margin, baseFont, minFont, lineSpacing,
    )

    @Test
    fun `1比1方卡横排基准档自然容纳双栏`() {
        // 红点：方卡被排成单栏，或基准档误判缩字号，本断言红。
        val result = ExcerptCardLayout.plan(spec())
        assertTrue(result is ExcerptCardLayoutResult.Laid)
        val laid = result as ExcerptCardLayoutResult.Laid
        assertEquals(1f, laid.scale, 1e-6f)
        val layout = laid.layout
        assertEquals(CardRatio.Square1x1, layout.ratio)
        assertEquals(2, layout.body.columns)
        assertEquals(false, layout.truncated)
        assertEquals(60f, layout.cardHeightCells, 1e-6f)
    }

    @Test
    fun `4比5竖卡横排自然容纳单栏且高宽比正确`() {
        // 红点：4:5 档被排成双栏，或卡面高未按 5/4 推算，本断言红。
        val result = ExcerptCardLayout.plan(spec(ratio = CardRatio.Portrait4x5, width = 60f))
        assertTrue(result is ExcerptCardLayoutResult.Laid)
        val layout = (result as ExcerptCardLayoutResult.Laid).layout
        assertEquals(1, layout.body.columns)
        assertEquals(75f, layout.cardHeightCells, 1e-3f)
    }

    @Test
    fun `9比16竖卡横排自然容纳单栏且高宽比正确`() {
        // 红点：9:16 档栏数或卡面高（16/9）算错，本断言红。
        val result = ExcerptCardLayout.plan(spec(ratio = CardRatio.Portrait9x16, width = 60f))
        assertTrue(result is ExcerptCardLayoutResult.Laid)
        val layout = (result as ExcerptCardLayoutResult.Laid).layout
        assertEquals(1, layout.body.columns)
        assertEquals(60f * 16f / 9f, layout.cardHeightCells, 1e-3f)
    }

    @Test
    fun `超长摘录基准档溢出后缩字号容纳`() {
        // 红点：超长摘录在基准档被误判 Laid，或缩档比例未落到下限以上，本断言红。
        val excerpt = "甲".repeat(500)
        val result = ExcerptCardLayout.plan(
            spec(excerpt = excerpt, ratio = CardRatio.Portrait4x5, width = 30f, margin = 3f),
        )
        assertTrue(result is ExcerptCardLayoutResult.Scaled)
        val scaled = result as ExcerptCardLayoutResult.Scaled
        assertEquals(1f, scaled.from, 1e-6f)
        assertTrue(scaled.to < 1f)
        assertTrue(scaled.to >= 12f / 18f - 1e-6f)
        assertEquals(scaled.to, scaled.layout.fontScale, 1e-6f)
        assertEquals(false, scaled.layout.truncated)
        assertTrue(scaled.reason.isNotBlank())
    }

    @Test
    fun `缩到字号下限仍超则整行截断`() {
        // 红点：下限档仍超却返回 Laid / Scaled，或截断标记丢失，本断言红。
        val excerpt = "甲".repeat(500)
        val result = ExcerptCardLayout.plan(
            spec(excerpt = excerpt, ratio = CardRatio.Portrait9x16, width = 18f, margin = 3f),
        )
        assertTrue(result is ExcerptCardLayoutResult.Clamped)
        val clamped = result as ExcerptCardLayoutResult.Clamped
        assertTrue(clamped.layout.truncated)
        assertTrue(clamped.layout.body.charsShown < excerpt.length)
        assertTrue(clamped.reason.isNotBlank())
    }

    @Test
    fun `截断不留半行裁切展示字数为整行整倍数`() {
        // 红点：截断后留下半行（字数不是每行字数整倍数），本断言红。
        val excerpt = "甲".repeat(500)
        val result = ExcerptCardLayout.plan(
            spec(excerpt = excerpt, ratio = CardRatio.Portrait9x16, width = 18f, margin = 3f),
        )
        val clamped = result as ExcerptCardLayoutResult.Clamped
        val body = clamped.layout.body
        assertTrue(body.charsPerLine >= 1)
        assertEquals(body.totalLines * body.charsPerLine, body.charsShown)
        assertTrue(body.totalLines <= body.columns * body.linesPerColumn)
    }

    @Test
    fun `竖排模式产出竖排布局决策`() {
        // 红点：竖排请求被落为横排模式，本断言红。
        val result = ExcerptCardLayout.plan(spec(mode = WritingMode.Vertical))
        assertTrue(result is ExcerptCardLayoutResult.Laid)
        val layout = (result as ExcerptCardLayoutResult.Laid).layout
        assertEquals(WritingMode.Vertical, layout.mode)
    }

    @Test
    fun `出处区高度随出处字数增长`() {
        // 红点：出处区高被写成固定值，长出处不再增高，本断言红。
        val short = ExcerptCardLayout.plan(spec(attribution = "甲", width = 40f, margin = 4f))
        val long = ExcerptCardLayout.plan(spec(attribution = "甲".repeat(60), width = 40f, margin = 4f))
        assertTrue(short is ExcerptCardLayoutResult.Laid)
        assertTrue(long is ExcerptCardLayoutResult.Laid)
        val shortRegion = (short as ExcerptCardLayoutResult.Laid).layout.attribution
        val longRegion = (long as ExcerptCardLayoutResult.Laid).layout.attribution
        assertTrue(longRegion.heightCells > shortRegion.heightCells)
        assertTrue(longRegion.lineCount > shortRegion.lineCount)
    }

    @Test
    fun `落款区高度固定不随摘录伸缩`() {
        // 红点：落款带高随摘录长短浮动，本断言红。
        val short = ExcerptCardLayout.plan(spec(excerpt = "甲".repeat(20)))
        val long = ExcerptCardLayout.plan(spec(excerpt = "甲".repeat(200)))
        assertTrue(short is ExcerptCardLayoutResult.Laid)
        assertTrue(long is ExcerptCardLayoutResult.Laid)
        val shortSignoff = (short as ExcerptCardLayoutResult.Laid).layout.signoff
        val longSignoff = (long as ExcerptCardLayoutResult.Laid).layout.signoff
        assertEquals(shortSignoff.heightCells, longSignoff.heightCells, 1e-6f)
        assertEquals(ExcerptCardLayout.SIGNOFF_BAND_HEIGHT_CELLS, shortSignoff.heightCells, 1e-6f)
    }

    @Test
    fun `摘录为空返回数据不足`() {
        // 红点：空摘录被静默排成空卡或抛异常，本断言红。
        val result = ExcerptCardLayout.plan(spec(excerpt = ""))
        assertTrue(result is ExcerptCardLayoutResult.InsufficientData)
        assertTrue((result as ExcerptCardLayoutResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `宽高比未知返回数据不足`() {
        // 红点：档位 null 被猜默认档兜底，本断言红。
        val result = ExcerptCardLayout.plan(spec(ratio = null))
        assertTrue(result is ExcerptCardLayoutResult.InsufficientData)
        assertTrue((result as ExcerptCardLayoutResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `留白超过卡片短边返回数据不足`() {
        // 红点：留白吃掉版心后仍出布局，本断言红。
        val result = ExcerptCardLayout.plan(spec(width = 20f, margin = 15f))
        assertTrue(result is ExcerptCardLayoutResult.InsufficientData)
        assertTrue((result as ExcerptCardLayoutResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `摘录超字符上限返回数据不足`() {
        // 红点：超上限摘录被硬塞进卡面，本断言红。
        val result = ExcerptCardLayout.plan(spec(excerpt = "甲".repeat(601)))
        assertTrue(result is ExcerptCardLayoutResult.InsufficientData)
        val reason = (result as ExcerptCardLayoutResult.InsufficientData).reason
        assertTrue(reason.contains(ExcerptCardLayout.MAX_EXCERPT_CHARS.toString()))
    }

    @Test
    fun `字号下限不低于基准返回数据不足`() {
        // 红点：下限 ≥ 基准被当成合法规格，缩档空间为负，本断言红。
        val result = ExcerptCardLayout.plan(spec(baseFont = 18f, minFont = 18f))
        assertTrue(result is ExcerptCardLayoutResult.InsufficientData)
        assertTrue((result as ExcerptCardLayoutResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `同一份规格两次排版结果确定一致`() {
        // 红点：排版含随机量 / 可变全局态，两次结果不等，本断言红。
        val first = ExcerptCardLayout.plan(spec())
        val second = ExcerptCardLayout.plan(spec())
        assertEquals(first, second)
    }

    @Test
    fun `空出处不占出处区高度`() {
        // 红点：空出处仍预留一行高，正文区被无谓压缩，本断言红。
        val result = ExcerptCardLayout.plan(spec(attribution = ""))
        assertTrue(result is ExcerptCardLayoutResult.Laid)
        val attribution = (result as ExcerptCardLayoutResult.Laid).layout.attribution
        assertEquals(0, attribution.lineCount)
        assertEquals(0f, attribution.heightCells, 1e-6f)
    }
}

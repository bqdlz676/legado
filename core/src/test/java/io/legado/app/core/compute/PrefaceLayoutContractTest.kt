package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PrefaceLayoutContract] 卷首 / 回前题解与插图题跋版式决策单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：题解同页 / 另页 / 跨页三态、印章避字、题跋避图、超宽缩排、
 * 版心 0 / 负边距 / 插图缺尺寸 / 空题解显式分支、单行落款、确定性、题解正文间距；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class PrefaceLayoutContractTest {

    /** 标准版心：30×40 格，边距 2 格，内版心 26×36。 */
    private fun standardPage() = PageBlock(widthCells = 30f, heightCells = 40f, marginCells = 2f)

    /** 标准题解：标题 + 副题 + 落款 + 右下落款章。 */
    private fun standardPreface(seal: Seal? = Seal(SealAnchor.BOTTOM_RIGHT, 1.5f, 1.5f)) =
        PrefaceBlockInput(
            title = "卷首题解",
            subtitle = "甲戌凡例",
            signature = "雪芹居士",
            seal = seal,
        )

    @Test
    fun `标准题解同页四块按标题副题落款印章落位`() {
        // 红点：同页判定放宽成另页 / 跨页，或块种类顺序错位，affinity 与块数断言会红。
        val decision = PrefaceLayoutContract.plan(standardPage(), standardPreface())
        assertTrue(decision is PrefaceLayoutDecision.Laid)
        val laid = decision as PrefaceLayoutDecision.Laid
        assertEquals(4, laid.blocks.size)
        assertEquals(BlockKind.TITLE, laid.blocks[0].kind)
        assertEquals(BlockKind.SUBTITLE, laid.blocks[1].kind)
        assertEquals(BlockKind.SIGNATURE, laid.blocks[2].kind)
        assertEquals(BlockKind.SEAL, laid.blocks[3].kind)
        assertTrue(laid.blocks.all { it.affinity == PageAffinity.SAME_PAGE })
    }

    @Test
    fun `题解与正文挤不下整块改另页`() {
        // 红点：另页被误判同页 Laid，或 reason 未写明另页，affinity 断言会红。
        val decision = PrefaceLayoutContract.plan(
            standardPage(),
            standardPreface(),
            bodyReservedHeightCells = 30f,
        )
        assertTrue(decision is PrefaceLayoutDecision.Relocated)
        val relocated = decision as PrefaceLayoutDecision.Relocated
        assertTrue(relocated.reason.contains("另页"))
        assertTrue(relocated.blocks.all { it.affinity == PageAffinity.SEPARATE_PAGE })
    }

    @Test
    fun `题解自身超高标题副题留首页落款落次页跨页拆分`() {
        // 红点：跨页被压成另页同页序，或次页块仍挂 pageIndex 0，分页归属断言会红。
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 26f, heightCells = 4f, marginCells = 0f),
            standardPreface(),
        )
        assertTrue(decision is PrefaceLayoutDecision.Relocated)
        val relocated = decision as PrefaceLayoutDecision.Relocated
        assertTrue(relocated.reason.contains("跨页"))
        assertEquals(0, relocated.blocks.first { it.kind == BlockKind.TITLE }.pageIndex)
        val secondPage = relocated.blocks.filter { it.pageIndex == 1 }
        assertTrue(secondPage.isNotEmpty())
        assertTrue(secondPage.all { it.affinity == PageAffinity.CROSS_PAGE })
        assertTrue(secondPage.all { it.kind == BlockKind.SIGNATURE || it.kind == BlockKind.SEAL })
    }

    @Test
    fun `印章落角与落款保持避让间隙不压字`() {
        // 红点：印章矩形压进落款矩形，或间隙低于清退下限，intersects / clearance 断言会红。
        val decision = PrefaceLayoutContract.plan(standardPage(), standardPreface())
        val laid = decision as PrefaceLayoutDecision.Laid
        val seal = laid.blocks.first { it.kind == BlockKind.SEAL }
        val signature = laid.blocks.first { it.kind == BlockKind.SIGNATURE }
        assertFalse(seal.rect.intersects(signature.rect))
        assertTrue(
            seal.rect.clearanceTo(signature.rect) >=
                PrefaceLayoutContract.SEAL_TEXT_CLEARANCE_CELLS,
        )
    }

    @Test
    fun `题跋竖排短句与图注均避让插图不重叠`() {
        // 红点：竖排短句 / 图注矩形压进插图矩形，或间隙不足图跋间距下限，断言会红。
        val colophon = PrefaceColophonInput(
            caption = "石头记大观园图",
            verticalLine = "筆墨遺意",
            illustrationWidthCells = 10f,
            illustrationHeightCells = 10f,
        )
        val decision = PrefaceLayoutContract.plan(standardPage(), null, colophon)
        assertTrue(decision is PrefaceLayoutDecision.Laid)
        val laid = decision as PrefaceLayoutDecision.Laid
        val illustration = laid.blocks.first { it.kind == BlockKind.ILLUSTRATION }
        val band = laid.blocks.first { it.kind == BlockKind.VERTICAL_LINE }
        val caption = laid.blocks.first { it.kind == BlockKind.CAPTION }
        assertFalse(band.rect.intersects(illustration.rect))
        assertFalse(caption.rect.intersects(illustration.rect))
        assertTrue(
            band.rect.clearanceTo(illustration.rect) >=
                PrefaceLayoutContract.ILLUSTRATION_GAP_CELLS - PrefaceLayoutContract.GEOMETRY_EPSILON,
        )
        assertTrue(
            caption.rect.clearanceTo(illustration.rect) >=
                PrefaceLayoutContract.ILLUSTRATION_GAP_CELLS - PrefaceLayoutContract.GEOMETRY_EPSILON,
        )
    }

    @Test
    fun `标题超宽在微缩下限内缩排后容入`() {
        // 红点：超宽直接判不可安放，或缩排比例低于下限仍容入，shrinkRatio / 宽断言会红。
        val preface = PrefaceBlockInput(title = "一二三四五六七八九十")
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 8f, heightCells = 20f, marginCells = 0f),
            preface,
        )
        assertTrue(decision is PrefaceLayoutDecision.Relocated)
        val relocated = decision as PrefaceLayoutDecision.Relocated
        assertTrue(relocated.reason.contains("微缩"))
        val title = relocated.blocks.first { it.kind == BlockKind.TITLE }
        assertEquals(0.8f, title.shrinkRatio, 0.0001f)
        assertEquals(8f, title.rect.widthCells, 0.0001f)
    }

    @Test
    fun `版心零宽任何块无法落格走数据不足`() {
        // 红点：0 宽被当合法版心兜底出空布局，决策类型 / 原因断言会红。
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 0f, heightCells = 40f, marginCells = 2f),
            standardPreface(),
        )
        assertTrue(decision is PrefaceLayoutDecision.InsufficientData)
        assertTrue((decision as PrefaceLayoutDecision.InsufficientData).reason.contains("版心为 0"))
    }

    @Test
    fun `负边距属非法输入走数据不足`() {
        // 红点：负边距被 coerce 成 0 继续排版，决策类型 / 原因断言会红。
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 30f, heightCells = 40f, marginCells = -1f),
            standardPreface(),
        )
        assertTrue(decision is PrefaceLayoutDecision.InsufficientData)
        assertTrue((decision as PrefaceLayoutDecision.InsufficientData).reason.contains("负边距"))
    }

    @Test
    fun `插图宽高缺失题跋无法定位走数据不足`() {
        // 红点：缺尺寸被猜成默认图继续排题跋，决策类型 / 原因断言会红。
        val colophon = PrefaceColophonInput(
            caption = "大观园图",
            illustrationWidthCells = null,
            illustrationHeightCells = 10f,
        )
        val decision = PrefaceLayoutContract.plan(standardPage(), null, colophon)
        assertTrue(decision is PrefaceLayoutDecision.InsufficientData)
        assertTrue(
            (decision as PrefaceLayoutDecision.InsufficientData).reason.contains("插图无尺寸"),
        )
    }

    @Test
    fun `题解题跋全空走空题解数据不足`() {
        // 红点：空输入产出空 Laid 块列表，决策类型断言会红。
        val decision = PrefaceLayoutContract.plan(standardPage(), null, null)
        assertTrue(decision is PrefaceLayoutDecision.InsufficientData)
        assertTrue(
            (decision as PrefaceLayoutDecision.InsufficientData).reason.contains("空题解"),
        )
    }

    @Test
    fun `仅单行落款无标题副题印章也可落位`() {
        // 红点：落款被空题解分支吞掉，或生成空标题块，块种类断言会红。
        val preface = PrefaceBlockInput(title = "", signature = "某某谨题")
        val decision = PrefaceLayoutContract.plan(standardPage(), preface)
        assertTrue(decision is PrefaceLayoutDecision.Laid)
        val laid = decision as PrefaceLayoutDecision.Laid
        assertEquals(1, laid.blocks.size)
        assertEquals(BlockKind.SIGNATURE, laid.blocks.first().kind)
        assertEquals("某某谨题", laid.blocks.first().text)
    }

    @Test
    fun `同输入重复决策结果逐块一致确定性`() {
        // 红点：落位引入随机 / 可变状态，两次调用块矩形漂移，等值断言会红。
        val first = PrefaceLayoutContract.plan(standardPage(), standardPreface())
        val second = PrefaceLayoutContract.plan(standardPage(), standardPreface())
        assertEquals(first, second)
    }

    @Test
    fun `题解底部与正文之间保留固定间距同页余量恰好容下`() {
        // 红点：题解正文间距被改丢，或同页判定未计入该间距，预留高度边界断言会红。
        val decision = PrefaceLayoutContract.plan(standardPage(), standardPreface())
        val laid = decision as PrefaceLayoutDecision.Laid
        val stackBottom = laid.blocks.maxOf { it.rect.yCells + it.rect.heightCells }
        val innerHeight = standardPage().heightCells - 2f * standardPage().marginCells
        assertTrue(
            stackBottom + PrefaceLayoutContract.PREFACE_BODY_GAP_CELLS <= innerHeight,
        )
        // 恰好扣掉题解高与间距后的正文预留仍同页；再多一格即触发另页。
        val remaining = innerHeight - stackBottom - PrefaceLayoutContract.PREFACE_BODY_GAP_CELLS
        val fit = PrefaceLayoutContract.plan(
            standardPage(),
            standardPreface(),
            bodyReservedHeightCells = remaining,
        )
        assertTrue(fit is PrefaceLayoutDecision.Laid)
    }

    @Test
    fun `标题超宽低于微缩下限判不可安放`() {
        // 红点：低于 80% 仍强行缩排容入，或误判数据不足，决策类型断言会红。
        val preface = PrefaceBlockInput(title = "一二三四五六七八九十甲乙丙丁戊己庚辛壬癸子丑寅卯")
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 8f, heightCells = 20f, marginCells = 0f),
            preface,
        )
        assertTrue(decision is PrefaceLayoutDecision.Unresolvable)
        assertTrue(
            (decision as PrefaceLayoutDecision.Unresolvable).reason.contains("标题超宽"),
        )
    }

    @Test
    fun `印章四角均压文字判印章位冲突不可安放`() {
        // 红点：冲突印章被塞进文字间隙，或误判数据不足，决策类型 / 原因断言会红。
        val hugeSeal = Seal(SealAnchor.BOTTOM_RIGHT, 20f, 20f)
        val decision = PrefaceLayoutContract.plan(
            PageBlock(widthCells = 26f, heightCells = 6f, marginCells = 0f),
            standardPreface(hugeSeal),
        )
        assertTrue(decision is PrefaceLayoutDecision.Unresolvable)
        assertTrue(
            (decision as PrefaceLayoutDecision.Unresolvable).reason.contains("印章位与文字冲突"),
        )
    }

    @Test
    fun `插图宽度为零按缺尺寸走数据不足`() {
        // 红点：零宽图被当合法插图排题跋，决策类型断言会红。
        val colophon = PrefaceColophonInput(
            caption = "大观园图",
            illustrationWidthCells = 0f,
            illustrationHeightCells = 10f,
        )
        val decision = PrefaceLayoutContract.plan(standardPage(), null, colophon)
        assertTrue(decision is PrefaceLayoutDecision.InsufficientData)
    }
}

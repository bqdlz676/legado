package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ColophonLayout] 卷末落款与钤印序列编排单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：正文短居中偏下、正文满另起新页、落款行不长于正文、时间署名两行
 * 行距、名章在下、闲章在上、三枚不重叠、印章不压字、落款空拒绝、满页不许新页拒绝、印章超三枚
 * 拒绝、字号下限越界、印章与字区冲突无法消解、确定性、避让空隙为正；每条用例标注「改坏哪条规则
 * 会让它红」。
 */
class ColophonLayoutTest {

    /** 容差（格）：浮点落位比对用，对齐既有版式单测口径。 */
    private val eps = 1e-4f

    /** 标准页面框：20×28 格，边距 2 格，内版心 16×24。 */
    private fun standardFrame() = ColophonPageFrame(widthCells = 20f, heightCells = 28f, marginCells = 2f)

    /** 标准短正文块：占版心顶部 12×6，未达满页阈值。 */
    private fun shortBody() = RectCells(2f, 2f, 12f, 6f)

    /** 标准落款输入：时间行 + 署名行，名章一枚 + 闲章一枚，允许新页。 */
    private fun standardInput(
        bodyRect: RectCells? = shortBody(),
        bodyMaxChars: Int = 12,
        date: String = "岁在丙午孟冬",
        name: String = "雪芹谨跋",
        allowNewPage: Boolean = true,
        seals: List<ColophonSealInput> = listOf(
            ColophonSealInput(SealRole.NAME, 2f),
            ColophonSealInput(SealRole.LEISURE, 2f),
        ),
    ) = ColophonLayoutInput(
        frame = standardFrame(),
        bodyRect = bodyRect,
        bodyMaxChars = bodyMaxChars,
        dateLine = date,
        nameLine = name,
        allowNewPage = allowNewPage,
        seals = seals,
    )

    /** 取 Composed 快照；非 Composed 直接失败（红点：主路径被误判到边界态）。 */
    private fun composed(result: ColophonLayoutResult): Pair<ColophonLayoutSnapshot, List<PlacedColophonSeal>> {
        assertTrue("主路径应落 Composed，实得 $result", result is ColophonLayoutResult.Composed)
        val composed = result as ColophonLayoutResult.Composed
        return composed.colophon to composed.seals
    }

    @Test
    fun `正文短落款居中偏下贴版心下沿`() {
        // 红点：落款块被排到版心顶部 / 与正文块相交，或水平未居中，落位坐标断言会红。
        val (colophon, _) = composed(ColophonLayout.plan(standardInput()))
        assertEquals(ColophonPlacement.BOTTOM_ANCHORED, colophon.placement)
        val block = colophon.blockRect
        assertTrue("块水平居中", kotlin.math.abs(block.xCells - (16f - block.widthCells) / 2f) <= eps)
        assertTrue("块中心在版心中线偏下", block.yCells + block.heightCells / 2f > 12f)
        val body = shortBody()
        assertTrue("块不压正文", block.yCells >= body.yCells + body.heightCells - eps)
    }

    @Test
    fun `正文满允许新页走 Paged 另起新页`() {
        // 红点：满页仍留在旧页排落款，或换页原因写错，状态 / 枚举断言会红。
        val fullBody = RectCells(0f, 0f, 16f, 23f)
        val result = ColophonLayout.plan(standardInput(bodyRect = fullBody))
        assertTrue("满页应落 Paged，实得 $result", result is ColophonLayoutResult.Paged)
        val paged = result as ColophonLayoutResult.Paged
        assertEquals(PageReason.BODY_FULL_NEW_PAGE, paged.reason)
        assertEquals(ColophonPlacement.FRESH_PAGE, paged.colophon.placement)
    }

    @Test
    fun `落款行不长于正文单行字数`() {
        // 红点：落款行字数超正文档位，或行宽按超档字号排出，宽度断言会红。
        val bodyMaxChars = 12
        val (colophon, _) = composed(ColophonLayout.plan(standardInput(bodyMaxChars = bodyMaxChars)))
        val date = assertNotNull("时间行应在场", colophon.dateLine)
        val name = assertNotNull("署名行应在场", colophon.nameLine)
        assertTrue("时间行字数不长于正文", date.text.length <= bodyMaxChars)
        assertTrue("署名行字数不长于正文", name.text.length <= bodyMaxChars)
        assertTrue("时间行宽不超正文档位", date.rect.widthCells <= bodyMaxChars * colophon.fontRatio + eps)
        assertTrue("署名行宽不超正文档位", name.rect.widthCells <= bodyMaxChars * colophon.fontRatio + eps)
        assertTrue("字号档位不超过常规档", colophon.fontRatio <= 1f + eps)
    }

    @Test
    fun `时间行在上署名行在下行距达标`() {
        // 红点：两行次序颠倒、气口为负或与常量口径不符，行序 / 行距断言会红。
        val (colophon, _) = composed(ColophonLayout.plan(standardInput()))
        val date = assertNotNull("时间行应在场", colophon.dateLine)
        val name = assertNotNull("署名行应在场", colophon.nameLine)
        assertEquals(0, date.order)
        assertEquals(1, name.order)
        assertTrue("时间行在上", date.rect.yCells < name.rect.yCells)
        val measuredGap = name.rect.yCells - (date.rect.yCells + date.rect.heightCells)
        val expectedGap = ColophonLayout.DATE_NAME_GAP_CELLS * colophon.fontRatio
        assertTrue("行距等于气口常量 × 档位", kotlin.math.abs(measuredGap - expectedGap) <= eps)
        assertTrue("行距为正", colophon.dateNameGapCells > 0f)
    }

    @Test
    fun `名章位序在下紧贴署名行`() {
        // 红点：名章被排到闲章上方，或脱离署名行带，纵向位序断言会红。
        val (colophon, seals) = composed(ColophonLayout.plan(standardInput()))
        val nameSeal = seals.first { it.role == SealRole.NAME }
        val leisureSeals = seals.filter { it.role == SealRole.LEISURE }
        val nameLine = assertNotNull("署名行应在场", colophon.nameLine)
        assertTrue("名章与署名行同带或更下", nameSeal.rect.yCells >= nameLine.rect.yCells - eps)
        leisureSeals.forEach { leisure ->
            assertTrue("名章在闲章之下", nameSeal.rect.yCells >= leisure.rect.yCells - eps)
        }
    }

    @Test
    fun `闲章位序在上居时间行上侧`() {
        // 红点：闲章被排到署名行下方，或压到时间行内，纵向位序 / 相交断言会红。
        val (colophon, seals) = composed(ColophonLayout.plan(standardInput()))
        val leisure = seals.first { it.role == SealRole.LEISURE }
        val date = assertNotNull("时间行应在场", colophon.dateLine)
        val name = assertNotNull("署名行应在场", colophon.nameLine)
        assertTrue("闲章在时间行上侧或同带上沿", leisure.rect.yCells <= date.rect.yCells + date.rect.heightCells + eps)
        assertTrue("闲章在署名行之上", leisure.rect.yCells < name.rect.yCells)
    }

    @Test
    fun `三枚印章互不重叠`() {
        // 红点：两枚章面相叠或清退不足，相交 / 间隙断言会红。
        val threeSeals = listOf(
            ColophonSealInput(SealRole.NAME, 1.5f),
            ColophonSealInput(SealRole.LEISURE, 1.5f),
            ColophonSealInput(SealRole.LEISURE, 1.5f),
        )
        val (_, seals) = composed(ColophonLayout.plan(standardInput(seals = threeSeals)))
        assertEquals(3, seals.size)
        for (i in seals.indices) {
            for (j in i + 1 until seals.size) {
                assertTrue("印章 ${i + 1} 与 ${j + 1} 不相交", !seals[i].rect.intersects(seals[j].rect))
                assertTrue(
                    "印章 ${i + 1} 与 ${j + 1} 清退达标",
                    seals[i].rect.clearanceTo(seals[j].rect) >= ColophonLayout.SEAL_TEXT_CLEARANCE_CELLS - eps,
                )
            }
        }
    }

    @Test
    fun `印章不压落款字`() {
        // 红点：章面压进字区矩形，相交断言会红。
        val (colophon, seals) = composed(ColophonLayout.plan(standardInput()))
        val textBlocks = listOfNotNull(colophon.dateLine?.rect, colophon.nameLine?.rect)
        seals.forEach { seal ->
            textBlocks.forEach { block ->
                assertTrue("章不压字：不相交", !block.intersects(seal.rect))
                assertTrue(
                    "章与字清退达标",
                    block.clearanceTo(seal.rect) >= ColophonLayout.SEAL_TEXT_CLEARANCE_CELLS - eps,
                )
            }
        }
    }

    @Test
    fun `落款两行皆空拒绝 InsufficientData`() {
        // 红点：空落款被排空白块兜底，状态 / 原因枚举断言会红。
        val result = ColophonLayout.plan(standardInput(date = "", name = "  "))
        assertTrue(result is ColophonLayoutResult.InsufficientData)
        assertEquals(ColophonInsufficientReason.COLOPHON_TEXT_EMPTY, (result as ColophonLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `满页且不允许新页拒绝`() {
        // 红点：满页禁新页仍压字排下，状态 / 原因枚举断言会红。
        val fullBody = RectCells(0f, 0f, 16f, 23f)
        val result = ColophonLayout.plan(standardInput(bodyRect = fullBody, allowNewPage = false))
        assertTrue(result is ColophonLayoutResult.InsufficientData)
        assertEquals(ColophonInsufficientReason.PAGE_FULL_NO_NEW_PAGE, (result as ColophonLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `印章超三枚拒绝`() {
        // 红点：第四枚章被排入序列，枚数 / 原因枚举断言会红。
        val fourSeals = List(4) { ColophonSealInput(SealRole.LEISURE, 1.5f) }
        val result = ColophonLayout.plan(standardInput(seals = fourSeals))
        assertTrue(result is ColophonLayoutResult.InsufficientData)
        assertEquals(ColophonInsufficientReason.TOO_MANY_SEALS, (result as ColophonLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `同输入两次编排结果确定一致`() {
        // 红点：候选位序随迭代 / 哈希漂移，两次快照不等，等值断言会红。
        val first = ColophonLayout.plan(standardInput())
        val second = ColophonLayout.plan(standardInput())
        val (colophon1, seals1) = composed(first)
        val (colophon2, seals2) = composed(second)
        assertEquals(colophon1, colophon2)
        assertEquals(seals1, seals2)
    }

    @Test
    fun `印章到字区避让空隙为正`() {
        // 红点：章字间隙为负（压字）或贴边 0，空隙断言会红。
        val (_, seals) = composed(ColophonLayout.plan(standardInput()))
        seals.forEach { seal ->
            assertTrue("避让空隙为正", seal.clearanceToTextCells > 0f)
            assertTrue(
                "避让空隙达清退常量",
                seal.clearanceToTextCells >= ColophonLayout.SEAL_TEXT_CLEARANCE_CELLS - eps,
            )
        }
    }

    @Test
    fun `字号下限越界走 Clamped`() {
        // 红点：越下限仍缩号排下，或误判数据不足，状态 / 原因枚举断言会红。
        val result = ColophonLayout.plan(standardInput(bodyMaxChars = 2, date = "丙午", name = "雪芹谨跋"))
        assertTrue("越下限应落 Clamped，实得 $result", result is ColophonLayoutResult.Clamped)
        val clamped = result as ColophonLayoutResult.Clamped
        assertEquals(ColophonClampReason.FONT_FLOOR_VIOLATION, clamped.reason)
        assertNull(clamped.colophon)
    }

    @Test
    fun `印章与字区冲突无法消解走 Clamped`() {
        // 红点：超大章被挪出版心 / 压字兜底，状态 / 原因枚举断言会红。
        val hugeSeal = listOf(ColophonSealInput(SealRole.NAME, 14f))
        val result = ColophonLayout.plan(standardInput(seals = hugeSeal))
        assertTrue("冲突无法消解应落 Clamped，实得 $result", result is ColophonLayoutResult.Clamped)
        val clamped = result as ColophonLayoutResult.Clamped
        assertEquals(ColophonClampReason.SEAL_TEXT_CONFLICT, clamped.reason)
    }

    @Test
    fun `单行落款气口记零不产空行`() {
        // 红点：缺省行仍产空块，或气口残留非零，空行 / 气口断言会红。
        val leisureOnly = listOf(ColophonSealInput(SealRole.LEISURE, 2f))
        val (colophon, seals) = composed(ColophonLayout.plan(
            standardInput(date = "丙午孟冬", name = "", seals = leisureOnly),
        ))
        assertNull(colophon.nameLine)
        assertNotNull("单行落款应保留时间行", colophon.dateLine)
        assertEquals(0f, colophon.dateNameGapCells, eps)
        assertTrue("单行落款只排闲章", seals.all { it.role == SealRole.LEISURE })
    }
}

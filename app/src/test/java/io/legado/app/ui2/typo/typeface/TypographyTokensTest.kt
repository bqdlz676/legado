package io.legado.app.ui2.typo.typeface

import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.font.FontRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五角色字体 token 契约（切片-14）。
 *
 * 只断言 token 纯取值：角色 / 族兜底档 / 字号 / 字重 / tnum 特性 / 角色名回查；
 * 不取 [TypographyTokens.resolveFamily]（那条路径走 InkFonts / Android 槽位，归 UI 侧校验）。
 */
class TypographyTokensTest {

    @Test
    fun `five roles are present with non empty family size weight`() {
        assertEquals(5, TypographyTokens.all.size)
        TypographyTokens.all.forEach { token ->
            assertNotNull(token.role)
            assertTrue(token.fontRoleName.isNotBlank())
            assertNotNull(token.familyHint)
            assertTrue("字号必须为正: ${token.role}", token.designSizeSp > 0f)
            assertNotNull(token.weight)
            assertTrue("字重落在 100..900: ${token.role}", token.weight.weight in 100..900)
            assertTrue(token.specNote.isNotBlank())
        }
    }

    @Test
    fun `number role carries tabular nums feature`() {
        assertTrue(TypographyTokens.NUMBER.featureTags.contains("tnum"))
        assertTrue(TypographyTokens.NUMBER.featureSettings.contains("tnum"))
        assertEquals(1, TypographyTokens.NUMBER.featureTags.size)
    }

    @Test
    fun `label role fixed at ten sp`() {
        // 绑真实常量：注音字号取自 FontRole.LABEL_SANS_SIZE_SP，不写 10 字面量副本。
        assertEquals(
            FontRole.LABEL_SANS_SIZE_SP.toFloat(),
            TypographyTokens.LABEL.designSizeSp,
            1e-4f,
        )
    }

    @Test
    fun `font role names map to existing FontRole entries`() {
        val known = FontRole.entries.map { it.name }.toSet()
        TypographyTokens.all.forEach { token ->
            assertTrue("未知字体角色 ${token.fontRoleName}", known.contains(token.fontRoleName))
        }
    }

    @Test
    fun `fallback family hints are legal enumerated values`() {
        val known = FamilyHint.entries.map { it.name }.toSet()
        TypographyTokens.all.forEach { token ->
            assertTrue("非法兜底族档 ${token.familyHint}", known.contains(token.familyHint.name))
        }
    }

    @Test
    fun `each role resolves to its spec family hint`() {
        assertEquals(FamilyHint.SERIF, TypographyTokens.BODY.familyHint)
        assertEquals(FamilyHint.SERIF_BOLD, TypographyTokens.TITLE.familyHint)
        assertEquals(FamilyHint.SANS, TypographyTokens.LABEL.familyHint)
        assertEquals(FamilyHint.SANS_TABULAR, TypographyTokens.NUMBER.familyHint)
        assertEquals(FamilyHint.MONO, TypographyTokens.MONO.familyHint)
    }

    @Test
    fun `subset budget forwards ink token`() {
        assertEquals(InkTokens.FONT_SUBSET_MAX_KB, TypographyTokens.SUBSET_MAX_KB, 1e-6)
    }
}

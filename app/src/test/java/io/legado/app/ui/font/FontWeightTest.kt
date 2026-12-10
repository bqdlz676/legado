package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字重层级与角色 → 字重映射单测（B-S2）。
 *
 * 覆盖：五角色映射与 token 单源、token 区间封闭、反查回环与未知 token 拒绝；
 * 纯 JVM 驱动 [FontWeightLevel] / [FontRoleWeightMap]，不依赖 Android 框架。
 */
class FontWeightTest {

    @Test
    fun `role to weight mapping matches spec labels`() {
        assertEquals(FontWeightLevel.REGULAR, FontRoleWeightMap.weightOf(FontRole.BODY_SERIF))
        assertEquals(FontWeightLevel.SEMI_BOLD, FontRoleWeightMap.weightOf(FontRole.TITLE_SERIF))
        assertEquals(FontWeightLevel.LIGHT, FontRoleWeightMap.weightOf(FontRole.LABEL_SANS))
        assertEquals(FontWeightLevel.REGULAR, FontRoleWeightMap.weightOf(FontRole.NUMBER_TABULAR))
        assertEquals(FontWeightLevel.REGULAR, FontRoleWeightMap.weightOf(FontRole.MONO))
    }

    @Test
    fun `role token matches declared weight token`() {
        assertEquals(400, FontRoleWeightMap.tokenOf(FontRole.BODY_SERIF))
        assertEquals(600, FontRoleWeightMap.tokenOf(FontRole.TITLE_SERIF))
        assertEquals(300, FontRoleWeightMap.tokenOf(FontRole.LABEL_SANS))
        assertEquals(400, FontRoleWeightMap.tokenOf(FontRole.NUMBER_TABULAR))
        assertEquals(400, FontRoleWeightMap.tokenOf(FontRole.MONO))
    }

    @Test
    fun `every role resolves to a registered level inside token bounds`() {
        FontRole.entries.forEach { role ->
            val level = FontRoleWeightMap.weightOf(role)
            assertTrue(
                "角色 ${role.name} token ${level.token} 越界",
                level.token in FontWeightLevel.MIN_TOKEN..FontWeightLevel.MAX_TOKEN,
            )
            assertEquals(level, FontWeightLevel.fromToken(level.token))
        }
    }

    @Test
    fun `unknown token resolves to null without nearest merge`() {
        assertNull(FontWeightLevel.fromToken(350))
        assertNull(FontWeightLevel.fromToken(200))
        assertNull(FontWeightLevel.fromToken(800))
    }

    @Test
    fun `declared tokens are distinct per level`() {
        val tokens = FontWeightLevel.entries.map { it.token }
        assertEquals(tokens.size, tokens.distinct().size)
    }
}

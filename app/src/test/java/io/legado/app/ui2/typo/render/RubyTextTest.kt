package io.legado.app.ui2.typo.render

import io.legado.app.ui2.typo.typeface.TypographyTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注音字号兜底纯函数测试（切片-14：注音小字固定 10sp，独立角色）。
 *
 * 不取 [TypographyTokens.resolveFamily] / Compose 路径，只断言纯取值；
 * 注音角色字号绑真实 token 常量 [TypographyTokens.LABEL.designSizeSp]，不写 10 字面量副本。
 */
class RubyTextTest {

    @Test
    fun `ruby keeps label ten sp when body is twenty sp`() {
        // 正文 20sp：注音取角色设计字号 10sp，不随正文放大。
        val labelSize = TypographyTokens.LABEL.designSizeSp
        val rubySize = resolveRubySizeSp(bodySizeSp = 20f, labelSizeSp = labelSize)
        assertEquals(labelSize, rubySize, 1e-4f)
    }

    @Test
    fun `ruby does not exceed body and stays above floor at twelve sp`() {
        // 正文 12sp：注音不超过正文，且不低于可读性下限 8sp。
        val labelSize = TypographyTokens.LABEL.designSizeSp
        val rubySize = resolveRubySizeSp(bodySizeSp = 12f, labelSizeSp = labelSize)
        assertFalse("注音不得超过正文: $rubySize", rubySize > 12f)
        assertTrue("注音不得低于 8sp: $rubySize", rubySize >= 8f)
        // 12sp 正文仍大于角色字号，注音应取角色设计字号。
        assertEquals(labelSize, rubySize, 1e-4f)
    }

    @Test
    fun `ruby capped to body when body extremely small`() {
        // 正文 9sp：注音被封顶为 9sp，不放大到超过正文；仍托底到 8sp 下限。
        val rubySize = resolveRubySizeSp(bodySizeSp = 9f, labelSizeSp = TypographyTokens.LABEL.designSizeSp)
        assertFalse("注音不得超过正文: $rubySize", rubySize > 9f)
        assertTrue("注音不得低于 8sp: $rubySize", rubySize >= 8f)
    }
}

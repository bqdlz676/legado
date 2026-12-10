package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 排版参数换算 / 钳制纯函数单测（离线 JVM）。
 */
class InkTypesetParamsTest {

    @Test
    fun `字号滑杆进度映射 sp 并钳到 5 到 100`() {
        assertEquals(5, InkTypesetClamp.textSizeFromProgress(0))
        assertEquals(100, InkTypesetClamp.textSizeFromProgress(95))
        assertEquals(52, InkTypesetClamp.textSizeFromProgress(47))
        assertEquals(5, InkTypesetClamp.textSizeFromProgress(-20))
        assertEquals(100, InkTypesetClamp.textSizeFromProgress(200))
    }

    @Test
    fun `字号 sp 与滑杆进度往返对齐`() {
    (5..100).forEach { size ->
            assertEquals(size, InkTypesetClamp.textSizeFromProgress(InkTypesetClamp.textSizeToProgress(size)))
        }
    }

    @Test
    fun `字距滑杆映射负零点五到正零点五`() {
        assertEquals(-0.5f, InkTypesetClamp.letterSpacingFromProgress(0), 1e-6f)
        assertEquals(0.5f, InkTypesetClamp.letterSpacingFromProgress(100), 1e-6f)
        assertEquals(0f, InkTypesetClamp.letterSpacingFromProgress(50), 1e-6f)
        assertEquals(-0.5f, InkTypesetClamp.letterSpacingFromProgress(-50), 1e-6f)
        assertEquals(0.5f, InkTypesetClamp.letterSpacingFromProgress(160), 1e-6f)
    }

    @Test
    fun `字距倍数往返滑杆进度`() {
        listOf(-0.5f, 0f, 0.1f, 0.5f).forEach { value ->
            assertEquals(value, InkTypesetClamp.letterSpacingFromProgress(InkTypesetClamp.letterSpacingToProgress(value)), 1e-6f)
        }
    }

    @Test
    fun `行距额外偏移钳制负十到四十`() {
        assertEquals(-10, InkTypesetClamp.lineSpacingFromProgress(0))
        assertEquals(40, InkTypesetClamp.lineSpacingFromProgress(50))
        assertEquals(0, InkTypesetClamp.lineSpacingFromProgress(10))
        assertEquals(-10, InkTypesetClamp.lineSpacingFromProgress(-30))
        assertEquals(40, InkTypesetClamp.lineSpacingFromProgress(90))
    }

    @Test
    fun `行距偏移往返滑杆进度`() {
        listOf(-10, 0, 12, 40).forEach { value ->
            assertEquals(value, InkTypesetClamp.lineSpacingFromProgress(InkTypesetClamp.lineSpacingToProgress(value)))
        }
    }

    @Test
    fun `段距钳制 0 到 20`() {
        assertEquals(0, InkTypesetClamp.paragraphSpacing(-4))
        assertEquals(20, InkTypesetClamp.paragraphSpacing(20))
        assertEquals(20, InkTypesetClamp.paragraphSpacing(37))
        assertEquals(2, InkTypesetClamp.paragraphSpacing(2))
    }

    @Test
    fun `段距边界往返与中值保持`() {
        assertEquals(0, InkTypesetClamp.paragraphSpacing(0))
        assertEquals(10, InkTypesetClamp.paragraphSpacing(10))
        assertEquals(20, InkTypesetClamp.paragraphSpacing(20))
    }

    @Test
    fun `背景透明度钳制 0 到 100`() {
        assertEquals(0, InkTypesetClamp.bgAlpha(-9))
        assertEquals(100, InkTypesetClamp.bgAlpha(180))
        assertEquals(60, InkTypesetClamp.bgAlpha(60))
    }

    @Test
    fun `背景透明度端点与中值`() {
        assertEquals(0, InkTypesetClamp.bgAlpha(0))
        assertEquals(100, InkTypesetClamp.bgAlpha(100))
        assertEquals(33, InkTypesetClamp.bgAlpha(33))
    }

    @Test
    fun `边距横向 0 到 100 上下 0 到 400`() {
        assertEquals(0, InkTypesetClamp.paddingHorizontal(-1))
        assertEquals(100, InkTypesetClamp.paddingHorizontal(120))
        assertEquals(0, InkTypesetClamp.paddingVertical(-1))
        assertEquals(400, InkTypesetClamp.paddingVertical(500))
        assertEquals(16, InkTypesetClamp.paddingHorizontal(16))
    }

    @Test
    fun `边距端点与中值钳制`() {
        assertEquals(100, InkTypesetClamp.paddingHorizontal(100))
        assertEquals(50, InkTypesetClamp.paddingHorizontal(50))
        assertEquals(400, InkTypesetClamp.paddingVertical(400))
        assertEquals(200, InkTypesetClamp.paddingVertical(200))
    }

    @Test
    fun `首行缩进生成全角空格串 负数回落零`() {
        assertEquals("", InkTypesetClamp.indentText(0))
        assertEquals("　　", InkTypesetClamp.indentText(2))
        assertEquals("", InkTypesetClamp.indentText(-3))
        assertEquals("　　", InkTypesetParams.DEFAULT.paragraphIndentText)
    }

    @Test
    fun `缩进字数与空格数一致`() {
        assertEquals("　", InkTypesetClamp.indentText(1))
        assertEquals("　　　", InkTypesetClamp.indentText(3))
    }

    @Test
    fun `默认快照字段对齐保留件 Config 默认值`() {
        val d = InkTypesetParams.DEFAULT
        assertEquals(20, d.textSizeSp)
        assertEquals(0.1f, d.letterSpacing, 1e-6f)
        assertEquals(12, d.lineSpacingExtra)
        assertEquals(2, d.paragraphSpacing)
        assertEquals(16, d.paddingLeftDp)
        assertEquals(16, d.paddingRightDp)
        assertEquals(6, d.paddingTopDp)
        assertEquals(6, d.paddingBottomDp)
        assertEquals(100, d.bgAlpha)
    }
}

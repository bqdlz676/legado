package io.legado.app.core.compute.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardCommandBuilder] 中性指令单测：指令首尾、坐标非负整数、颜色 alpha、空段省略、
 * 首行缩进偏移逐条钉死；纯 JVM，只用 org.junit，不引 android 类型与 kotlin.test。
 */
class CardCommandBuilderTest {

    private fun plate(titleLines: Int, bodyLines: Int, footerLines: Int) =
        CardPlates.measure(300, 400, 24, titleLines, bodyLines, footerLines)

    private val body = listOf(
        WrappedLine("正文第一行", 4f, isFirst = true),
        WrappedLine("正文第二行", 4f, isFirst = false),
    )

    @Test
    fun `first command fills card background and last draws footer`() {
        // 红点：底色矩形不在首条，或落款文本不在末条，本断言红。
        val cmds = CardCommandBuilder.build(plate(1, body.size, 1), "长恨歌", body, "《长恨歌》· 白居易")
        val first = cmds.first()
        assertTrue(first is DrawCommand.DrawRect)
        val rect = first as DrawCommand.DrawRect
        assertEquals(0, rect.x)
        assertEquals(0, rect.y)
        assertEquals(300, rect.width)
        assertEquals(400, rect.height)
        assertTrue(cmds.last() is DrawCommand.DrawText)
        assertEquals("《长恨歌》· 白居易", (cmds.last() as DrawCommand.DrawText).text)
    }

    @Test
    fun `all coordinates are non negative integers and colors carry ff alpha`() {
        // 红点：出现负坐标 / 非整数坐标 / 无 alpha 色值，本断言红。
        val cmds = CardCommandBuilder.build(plate(1, body.size, 1), "书名", body, "出处")
        cmds.forEach { cmd ->
            when (cmd) {
                is DrawCommand.DrawRect -> {
                    assertTrue(cmd.x >= 0 && cmd.y >= 0 && cmd.width >= 0 && cmd.height >= 0)
                    assertEquals(0xFFL, cmd.color ushr 24)
                }
                is DrawCommand.DrawLine -> {
                    assertTrue(cmd.x1 >= 0 && cmd.y1 >= 0 && cmd.x2 >= 0 && cmd.y2 >= 0)
                    assertEquals(0xFFL, cmd.color ushr 24)
                }
                is DrawCommand.DrawText -> {
                    assertTrue(cmd.x >= 0 && cmd.y >= 0)
                    assertEquals(0xFFL, cmd.color ushr 24)
                }
            }
        }
    }

    @Test
    fun `blank title and footer produce no title line or divider`() {
        // 红点：空书名 / 空出处仍产出文本指令或分隔线，本断言红。
        val cmds = CardCommandBuilder.build(plate(0, body.size, 0), "", body, "")
        assertEquals(1 + body.size, cmds.size)
        assertTrue(cmds.none { it is DrawCommand.DrawLine })
        assertEquals(body.size, cmds.filterIsInstance<DrawCommand.DrawText>().size)
    }

    @Test
    fun `first body line carries indent offset`() {
        // 红点：首行未加缩进像素，或次行被误缩进，本断言红。
        val cmds = CardCommandBuilder.build(plate(0, body.size, 0), "", body, "")
        val texts = cmds.filterIsInstance<DrawCommand.DrawText>()
        assertEquals(24 + CardCommandBuilder.INDENT_PX, texts[0].x)
        assertEquals(24, texts[1].x)
    }
}

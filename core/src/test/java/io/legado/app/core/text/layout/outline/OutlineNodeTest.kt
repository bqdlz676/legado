package io.legado.app.core.text.layout.outline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节点入口校验单测：空标题跳过、负深度兜底归 0、负章号标 noChapter。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class OutlineNodeTest {

    @Test
    fun `空标题判 invalid 跳过不进树`() {
        val build = OutlineBuild.build(
            listOf(
                OutlineInput("a", null, 0, "卷一", 0),
                OutlineInput("b", "a", 1, "   ", 1),
            ),
        )

        // 改坏：空标题仍挂进树 → byId 多出 b，红。
        assertEquals(1, build.byId.size)
        assertTrue(OutlineFlag.INVALID in build.flags)
        assertEquals(1, build.rejected.size)
    }

    @Test
    fun `depth 负归 0 标 assumed`() {
        val build = OutlineBuild.build(
            listOf(OutlineInput("a", null, -3, "卷一", 0)),
        )

        // 改坏：负深度原样保留或不标 assumed → depth/flag 断言红。
        val node = build.byId.getValue("a")
        assertEquals(0, node.depth)
        assertTrue(OutlineFlag.ASSUMED in node.flags)
    }

    @Test
    fun `chapterIndex 负标 noChapter 节点仍在树`() {
        val build = OutlineBuild.build(
            listOf(OutlineInput("appx", null, 0, "附录", -1)),
        )

        // 改坏：无章号条目被跳过 → byId 为空，红。
        assertEquals(1, build.byId.size)
        assertTrue(OutlineFlag.NO_CHAPTER in build.byId.getValue("appx").flags)
    }
}

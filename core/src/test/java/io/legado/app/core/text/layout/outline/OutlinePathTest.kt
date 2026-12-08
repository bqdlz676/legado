package io.legado.app.core.text.layout.outline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 寻路单测：完整路径逐位成对、id 不存在返 null、超深截断留痕。
 */
class OutlinePathTest {

    private fun chainTree(): OutlineBuild.Result {
        val entries = mutableListOf<OutlineInput>()
        var parent: String? = null
        for (i in 0..9) {
            val id = "n$i"
            entries.add(OutlineInput(id, parent, i, "标题$i", i))
            parent = id
        }
        return OutlineBuild.build(entries)
    }

    @Test
    fun `path 给根到节点完整路径 id 与标题逐位对应`() {
        val v1 = OutlineInput("v1", null, 0, "卷一", 0)
        val c1 = OutlineInput("c1", "v1", 1, "章一", 1)
        val g1 = OutlineInput("g1", "c1", 2, "节一", 2)
        val build = OutlineBuild.build(listOf(v1, c1, g1))

        val path = OutlinePath.path(build, "g1")

        // 改坏：路径缺层 / 标题与 id 错位 → 两列表断言红。
        assertEquals(listOf("v1", "c1", "g1"), path?.ids)
        assertEquals(listOf("卷一", "章一", "节一"), path?.titles)
    }

    @Test
    fun `nodeId 不存在标 miss 返 null`() {
        val build = OutlineBuild.build(
            listOf(OutlineInput("v1", null, 0, "卷一", 0)),
        )

        // 改坏：缺失 id 返空对象而非 null → 断言红；MISS 由调用方计数。
        assertNull(OutlinePath.path(build, "nope"))
    }

    @Test
    fun `根节点路径长度 1 标 rootPath`() {
        val build = OutlineBuild.build(
            listOf(OutlineInput("v1", null, 0, "卷一", 0)),
        )

        val path = assertNotNull(OutlinePath.path(build, "v1"))
        assertEquals(1, path.ids.size)
        assertTrue(OutlineFlag.ROOT_PATH in path.flags)
    }

    @Test
    fun `路径超上限标 tooDeep 截断到上限并留痕`() {
        val build = chainTree()

        val path = assertNotNull(OutlinePath.path(build, "n9", maxDepth = 8))

        // 改坏：超深静默返回全链 / 不标 tooDeep / 截断长度不对，红。
        assertEquals(8, path.ids.size)
        assertEquals((0..7).map { "n$it" }, path.ids)
        assertTrue(OutlineFlag.TOO_DEEP in path.flags)
    }
}

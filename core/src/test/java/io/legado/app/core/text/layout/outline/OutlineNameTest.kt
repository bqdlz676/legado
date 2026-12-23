package io.legado.app.core.text.layout.outline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同名消歧单测：同名标 duplicateTitle 各附路径、唯一标 unique、同父同名标 sameParentDup、
 * 超上限标 overCap 仍建完。
 */
class OutlineNameTest {

    private fun build(): OutlineBuild.Result = OutlineBuild.build(
        listOf(
            OutlineInput("v1", null, 0, "卷一", 0),
            OutlineInput("v2", null, 0, "卷二", 0),
            OutlineInput("x1", "v1", 1, "序", 1),
            OutlineInput("x2", "v2", 1, "序", 2),
            OutlineInput("y1", "v1", 1, "跋", 3),
            OutlineInput("z1", "v2", 1, "序", 4),
            OutlineInput("z2", "v2", 1, "序", 5),
        ),
    )

    @Test
    fun `同名标 duplicateTitle 各自附路径且路径不同`() {
        val result = OutlineName.nameIndex(build())
        val xu = result.groups.getValue("序")

        // 改坏：同名条目不带路径 / 路径相同 → 靠名字走错卷，红。
        assertEquals(4, xu.size)
        xu.forEach { assertTrue(OutlineFlag.DUPLICATE_TITLE in it.flags) }
        val x1 = xu.first { it.nodeId == "x1" }
        val x2 = xu.first { it.nodeId == "x2" }
        assertTrue(x1.pathIds.isNotEmpty())
        assertTrue(x2.pathIds.isNotEmpty())
        assertEquals(false, x1.pathIds == x2.pathIds)
    }

    @Test
    fun `唯一标题标 unique`() {
        val result = OutlineName.nameIndex(build())
        val ba = result.groups.getValue("跋")

        assertEquals(1, ba.size)
        assertTrue(OutlineFlag.UNIQUE in ba.first().flags)
        assertEquals(3, result.uniqueCount)
    }

    @Test
    fun `同父同名标 sameParentDup 必报`() {
        val result = OutlineName.nameIndex(build())
        val xu = result.groups.getValue("序")
        val sameParent = xu.filter { OutlineFlag.SAME_PARENT_DUP in it.flags }

        // 改坏：同父同名不标记 → 数据错被吞，红。
        assertEquals(setOf("x2", "z1", "z2"), sameParent.map { it.nodeId }.toSet())
        assertEquals(3, result.sameParentDupCount)
    }

    @Test
    fun `条目超上限标 overCap 但索引仍建完`() {
        val result = OutlineName.nameIndex(build(), cap = 2)

        // 改坏：超上限截断索引 / 不标 overCap → groups 数量或标记断言红。
        assertTrue(OutlineFlag.OVER_CAP in result.flags)
        assertEquals(setOf("卷一", "卷二", "序", "跋"), result.groups.keys)
        assertEquals(4, result.groups.size)
    }
}

package io.legado.app.core.text.layout.outline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 统计快照单测：各计数与建树 / 消歧 / 寻路输入一致，空树全零兜底。
 */
class OutlineStatsTest {

    private fun build(): OutlineBuild.Result = OutlineBuild.build(
        listOf(
            OutlineInput("v1", null, 0, "卷一", 0),
            OutlineInput("c1", "v1", 1, "章一", 1),
            OutlineInput("c2", "v1", 1, "章二", 2),
            OutlineInput("o1", "ghost", 1, "附录", -1),
            OutlineInput("d1", null, -2, "推算篇", 3),
            OutlineInput("blank", null, 0, "  ", 4),
        ),
    )

    @Test
    fun `统计计数与输入一致`() {
        val build = build()
        val name = OutlineName.nameIndex(build)
        val path = assertNotNull(OutlinePath.path(build, "v1"))

        val stats = OutlineStats.summarize(build, name, listOf(path), missCount = 1)

        // 改坏：任一计数与输入条目数/标记位不符 → 对应字段断言红。
        assertEquals(5, stats.nodeCount)
        assertEquals(1, stats.maxDepth)
        assertEquals(3, stats.rootCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.noChapterCount)
        assertEquals(1, stats.orphanNodeCount)
        assertEquals(0, stats.cycleBrokenCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(1, stats.missCount)
        assertEquals(0, stats.tooDeepCount)
        assertEquals(1, stats.rootPathCount)
        assertEquals(0, stats.duplicateTitleCount)
        assertEquals(5, stats.uniqueCount)
        assertEquals(0, stats.sameParentDupCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(0, stats.duplicateGroups)
        assertEquals(2.0, stats.avgBranches, 1e-9)
    }

    @Test
    fun `空树统计全零不抛空指针`() {
        val build = OutlineBuild.build(emptyList())
        val name = OutlineName.nameIndex(build)

        val stats = OutlineStats.summarize(build, name)

        assertEquals(0, stats.nodeCount)
        assertEquals(0, stats.maxDepth)
        assertEquals(0, stats.rootCount)
        assertEquals(0.0, stats.avgBranches, 1e-9)
    }
}

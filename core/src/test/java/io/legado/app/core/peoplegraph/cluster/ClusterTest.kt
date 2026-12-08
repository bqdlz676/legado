package io.legado.app.core.peoplegraph.cluster

import io.legado.app.core.peoplegraph.cluster.ClusterMember
import io.legado.app.core.peoplegraph.cluster.ClusterProcessor
import io.legado.app.core.peoplegraph.cluster.ClusterRule
import io.legado.app.core.peoplegraph.cluster.ClusterVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cluster 包单测：阵营聚团／簇心加权平均／固定轮次迭代／空簇剔除。
 * 纯 JVM，只用 org.junit；浮点断言带容差；不引 Android、协程、随机、系统钟。
 */
class ClusterTest {

    /** 夹具快捷构造成员；缺省权重合法，各用例只覆盖本条关心的维度。 */
    private fun member(id: String, faction: String, x: Float, y: Float, weight: Int = 1) =
        ClusterMember(id, faction, x, y, weight)

    /** 从 Clustered 取聚团结论；其余结论直接断类型。 */
    private fun clusteredOf(verdict: ClusterVerdict): ClusterVerdict.Clustered = when (verdict) {
        is ClusterVerdict.Clustered -> verdict
        else -> throw AssertionError("期望聚团成功，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空成员落空态并带原因码`() {
        // 红点：空表走除空分支或崩，回执断言红。
        val verdict = ClusterProcessor.cluster(emptyList(), nowMs = 1000L)
        assertTrue(verdict is ClusterVerdict.Empty)
        assertTrue((verdict as ClusterVerdict.Empty).reason.contains(ClusterRule.EMPTY_NO_MEMBER))
    }

    @Test
    fun `空白阵营落 Unacceptable 并列坏标识`() {
        // 红点：空白阵营未拦，聚团混入空阵营断言红。
        val verdict = ClusterProcessor.cluster(listOf(member("m-1", "  ", 0f, 0f)), nowMs = 1000L)
        assertTrue(verdict is ClusterVerdict.Unacceptable)
        assertEquals(listOf("m-1"), (verdict as ClusterVerdict.Unacceptable).badMemberIds)
    }

    @Test
    fun `负权重落 Unacceptable`() {
        // 红点：负权重未兜底，加权平均口径断言红。
        val verdict = ClusterProcessor.cluster(listOf(member("m-1", "蜀", 0f, 0f, weight = -1)), nowMs = 1000L)
        assertTrue(verdict is ClusterVerdict.Unacceptable)
        assertTrue((verdict as ClusterVerdict.Unacceptable).badMemberIds.contains("m-1"))
    }

    @Test
    fun `NaN 坐标落 Unacceptable`() {
        // 红点：NaN 坐标进簇心会污染全团，必须拦在入口。
        val verdict = ClusterProcessor.cluster(listOf(member("m-1", "蜀", Float.NaN, 0f)), nowMs = 1000L)
        assertTrue(verdict is ClusterVerdict.Unacceptable)
    }

    @Test
    fun `同阵营聚一团簇心取坐标平均`() {
        // 红点：簇心算成成员位或权重口径错，坐标断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("a", "蜀", 0f, 0f), member("b", "蜀", 2f, 0f)),
                nowMs = 1000L,
            ),
        )
        assertEquals(1, verdict.result.cores.size)
        assertEquals(1f, verdict.result.cores.first().centerX, 1e-5f)
        assertEquals(0f, verdict.result.cores.first().centerY, 1e-5f)
    }

    @Test
    fun `两阵营各聚一团按阵营排序`() {
        // 红点：阵营分组串线，簇清单数量／标签断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("a", "蜀", 0f, 0f), member("b", "魏", 10f, 0f)),
                nowMs = 1000L,
            ),
        )
        assertEquals(2, verdict.result.cores.size)
        // 簇清单按阵营标签 Unicode 升序：蜀(8700) < 魏(9B4F)，故 [蜀, 魏]。
        assertEquals(listOf("蜀", "魏"), verdict.result.cores.map { it.faction })
    }

    @Test
    fun `迭代轮次照实登记为默认三轮`() {
        // 红点：轮次闸未生效或登记错，iterationRounds 断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(listOf(member("a", "蜀", 0f, 0f)), nowMs = 1000L),
        )
        assertEquals(ClusterRule.DEFAULT_ITERATIONS, verdict.result.cores.first().iterationRounds)
    }

    @Test
    fun `负迭代次数回落默认轮次`() {
        // 红点：负轮次未兜底，迭代闸直接失守断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(listOf(member("a", "蜀", 0f, 0f)), iterations = -4, nowMs = 1000L),
        )
        assertEquals(ClusterRule.DEFAULT_ITERATIONS, verdict.result.cores.first().iterationRounds)
    }

    @Test
    fun `零权成员仍入簇不被剔除`() {
        // 红点：零权成员被误当空簇剔除，成员清单断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("a", "蜀", 0f, 0f, weight = 0), member("b", "蜀", 2f, 0f)),
                nowMs = 1000L,
            ),
        )
        assertEquals(1, verdict.result.cores.size)
        assertTrue(verdict.result.cores.first().memberIds.contains("a"))
    }

    @Test
    fun `簇心按权重加权平均验算`() {
        // 红点：加权口径漏权重，簇心坐标断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("a", "蜀", 0f, 0f, weight = 1), member("b", "蜀", 4f, 0f, weight = 3)),
                nowMs = 1000L,
            ),
        )
        // (0*1 + 4*3) / 4 = 3.0
        assertEquals(3f, verdict.result.cores.first().centerX, 1e-5f)
        assertEquals(0f, verdict.result.cores.first().centerY, 1e-5f)
    }

    @Test
    fun `簇内成员标识按入参顺序保序`() {
        // 红点：成员清单顺序依赖哈希，两次出参漂移断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("b", "蜀", 2f, 0f), member("a", "蜀", 0f, 0f)),
                nowMs = 1000L,
            ),
        )
        assertEquals(listOf("b", "a"), verdict.result.cores.first().memberIds)
    }

    @Test
    fun `正常情形空簇剔除数记零`() {
        // 红点：剔除计数口径反了，正常团被记成有空簇断言红。
        val verdict = clusteredOf(
            ClusterProcessor.cluster(
                listOf(member("a", "蜀", 0f, 0f), member("b", "魏", 10f, 0f)),
                nowMs = 1000L,
            ),
        )
        assertEquals(0, verdict.result.droppedEmpty)
        assertEquals(2, verdict.result.totalMembers)
    }

    @Test
    fun `同输入两次聚团逐字段一致`() {
        // 红点：内部顺序依赖哈希随机，两次出参漂移断言红。
        val members = listOf(member("a", "蜀", 0f, 0f), member("b", "魏", 10f, 0f), member("c", "蜀", 2f, 1f))
        val first = clusteredOf(ClusterProcessor.cluster(members, nowMs = 1000L))
        val second = clusteredOf(ClusterProcessor.cluster(members, nowMs = 1000L))
        assertEquals(first.result.cores.map { it.faction }, second.result.cores.map { it.faction })
        assertEquals(first.result.cores.map { it.centerX }, second.result.cores.map { it.centerX })
        assertEquals(first.result.droppedEmpty, second.result.droppedEmpty)
    }
}

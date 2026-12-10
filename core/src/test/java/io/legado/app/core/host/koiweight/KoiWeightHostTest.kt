package io.legado.app.core.host.koiweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KoiWeightHost 单测：覆盖双权重排序、TopK 截切、贡献分解、负/NaN 非法入参与幂等。
 * 归一化只看组内相对位置，测试里用极端对比构造，确保两套权重偏好方向可核对。
 */
class KoiWeightHostTest {

    private val host = KoiWeightHost()

    /** 构造群组特质；测试间独立生成，不共享可变列表。 */
    private fun group(id: String, count: Int, length: Double): GroupTraits =
        GroupTraits(id, count, length)

    @Test
    fun emptyGroups_returnEmptyCode() {
        // 空群组走 EMPTY，榜单为空对象而非 null，展示层按空态渲染。
        val rank = host.rank(emptyList(), WeightMode.BALANCED, 3)
        assertEquals(WeightCode.EMPTY, rank.errorCode)
        assertTrue(rank.topK.isEmpty())
    }

    @Test
    fun balancedRank_scoresStayInUnitInterval() {
        // 均衡模式下得分是两个归一化分量的加权平均，必然落在 [0,1]。
        val groups = listOf(group("a", 3, 4.0), group("b", 7, 9.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        assertTrue(rank.topK.all { it.score in 0.0..1.0 })
    }

    @Test
    fun countDominant_prefersHighMemberCount() {
        // A 多只短轨迹、B 少只长轨迹；偏个体数模式下 A 应居首。
        val groups = listOf(group("a", 10, 1.0), group("b", 1, 10.0))
        val rank = host.rank(groups, WeightMode.COUNT_DOMINANT, 10)
        assertEquals("a", rank.topK.first().groupId)
    }

    @Test
    fun lengthDominant_prefersLongTrack() {
        // 同组对比，偏轨迹长度模式下长轨迹的 B 应居首。
        val groups = listOf(group("a", 10, 1.0), group("b", 1, 10.0))
        val rank = host.rank(groups, WeightMode.LENGTH_DOMINANT, 10)
        assertEquals("b", rank.topK.first().groupId)
    }

    @Test
    fun topK_truncatesToRequestedSize() {
        // TopK 截切到请求条数；三条群组取 K=2，榜单只留前两名。
        val groups = listOf(group("a", 1, 1.0), group("b", 2, 2.0), group("c", 3, 3.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 2)
        assertEquals(2, rank.topK.size)
    }

    @Test
    fun topKLargerThanSize_returnsAll() {
        // K 超过群组总数时返回全量，越界不抛异常、不补空条目。
        val groups = listOf(group("a", 1, 1.0), group("b", 2, 2.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 100)
        assertEquals(2, rank.topK.size)
    }

    @Test
    fun topKNonPositive_returnsEmpty() {
        // K ≤ 0 取空榜；调用方未传条数时不得默认返回全量。
        val groups = listOf(group("a", 1, 1.0), group("b", 2, 2.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 0)
        assertTrue(rank.topK.isEmpty())
    }

    @Test
    fun negativeMemberCount_returnInvalidCode() {
        // 个体数为负判 INVALID；负群量无物理意义，整批不进排序。
        val groups = listOf(group("a", -3, 2.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 5)
        assertEquals(WeightCode.INVALID, rank.errorCode)
    }

    @Test
    fun negativeTrackLength_returnInvalidCode() {
        // 轨迹长度为负同样判 INVALID，与个体数口径一致。
        val groups = listOf(group("a", 3, -2.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 5)
        assertEquals(WeightCode.INVALID, rank.errorCode)
    }

    @Test
    fun nanTrackLength_returnNonFiniteCode() {
        // 长度含 NaN 判 NON_FINITE；坏值会让归一化区间失真，必须提前拦下。
        val groups = listOf(group("a", 3, Double.NaN))
        val rank = host.rank(groups, WeightMode.BALANCED, 5)
        assertEquals(WeightCode.NON_FINITE, rank.errorCode)
    }

    @Test
    fun contributionCount_sumsToUnit() {
        // 全量榜单内个体数贡献占比之和为 1；占比口径必须闭合。
        val groups = listOf(group("a", 2, 4.0), group("b", 3, 6.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        val sum = rank.topK.sumOf { it.contributionCount }
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun contributionLength_sumsToUnit() {
        // 全量榜单内轨迹长度贡献占比之和同样为 1，两套分解各自闭合。
        val groups = listOf(group("a", 2, 4.0), group("b", 3, 6.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        val sum = rank.topK.sumOf { it.contributionLength }
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun rank_isIdempotent() {
        // 同一批群组连续排两次，榜首与得分一致；Host 无状态，不残留上一批排序。
        val groups = listOf(group("a", 4, 5.0), group("b", 2, 8.0))
        val first = host.rank(groups, WeightMode.BALANCED, 10)
        val second = host.rank(groups, WeightMode.BALANCED, 10)
        assertEquals(first.topK.first().groupId, second.topK.first().groupId)
        assertEquals(first.topK.first().score, second.topK.first().score, 1e-9)
    }

    @Test
    fun scoreTie_breaksByGroupIdAscending() {
        // 两群组双维相同即得分平票；平票按 groupId 升序，结果不随输入顺序漂移。
        val groups = listOf(group("b", 5, 5.0), group("a", 5, 5.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        assertEquals("a", rank.topK.first().groupId)
    }

    @Test
    fun zeroRangeNormalization_doesNotCrash() {
        // 全群组双维相同即归一化区间为 0；此时分量记 0，得分 0，不允许除零崩溃。
        val groups = listOf(group("a", 5, 3.0), group("b", 5, 3.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        assertTrue(rank.topK.all { it.score == 0.0 })
    }

    @Test
    fun statsSummarizesTotalsAndTopGroup() {
        // 汇总结果透出总个体数、总长度与榜首群组，数值与榜单条目一致。
        val groups = listOf(group("a", 2, 4.0), group("b", 3, 6.0))
        val rank = host.rank(groups, WeightMode.BALANCED, 10)
        val stats = KoiWeightStats().summarize(rank)
        assertEquals(5, stats.totalMembers)
        assertEquals("b", stats.topGroup)
    }

    @Test
    fun statsEmptyRank_returnsZeroedObject() {
        // 空榜单汇总回零值对象，榜首为空串，错误码 EMPTY，绝不返回 null。
        val rank = WeightRank(emptyList(), WeightMode.BALANCED, 0, WeightCode.EMPTY, "空")
        val stats = KoiWeightStats().summarize(rank)
        assertEquals(0, stats.totalMembers)
        assertEquals(WeightCode.EMPTY, stats.errorCode)
    }

    @Test
    fun balancedWeightsAreEqualHalves() {
        // 均衡模式两套权重各半；写死分量表，防止被调成非对称口径。
        val (alpha, beta) = host.weightsOf(WeightMode.BALANCED)
        assertEquals(0.5, alpha, 1e-9)
        assertEquals(0.5, beta, 1e-9)
    }

    @Test
    fun singleGroup_entryIsSelfContained() {
        // 单群组是边界情形：归一化区间为 0，贡献占比为 1，条目自身闭合。
        val rank = host.rank(listOf(group("alone", 4, 7.0)), WeightMode.BALANCED, 10)
        assertEquals(1, rank.topK.size)
        assertEquals(1.0, rank.topK.first().contributionCount, 1e-9)
        assertEquals(1.0, rank.topK.first().contributionLength, 1e-9)
    }

    @Test
    fun `人均轨迹为总长度除以总成员`() {
        val rank = host.rank(listOf(group("a", 2, 4.0), group("b", 3, 6.0)), WeightMode.BALANCED, 10)
        val stats = KoiWeightStats().summarize(rank)
        assertEquals(2.0, KoiWeightStats().lengthPerMember(stats), 1e-9)
    }

    @Test
    fun `集中度为首条得分占全量得分比`() {
        val rank = host.rank(listOf(group("a", 2, 4.0), group("b", 3, 6.0)), WeightMode.BALANCED, 10)
        val conc = KoiWeightStats().concentration(rank)
        assertTrue(conc in 0.0..1.0)
    }

    @Test
    fun `单条榜单规模标稀疏`() {
        val rank = host.rank(listOf(group("alone", 4, 7.0)), WeightMode.BALANCED, 10)
        assertEquals("稀疏", KoiWeightStats().scaleLabel(rank))
    }

    @Test
    fun `得分极差为首尾分差`() {
        val rank = host.rank(listOf(group("a", 1, 1.0), group("b", 3, 3.0)), WeightMode.BALANCED, 10)
        assertTrue(host.scoreSpread(rank) >= 0.0)
    }

    @Test
    fun `全合法群组通过校验`() {
        val groups = listOf(group("a", 2, 4.0), group("b", 3, 6.0))
        assertTrue(host.allValid(groups))
    }

    @Test
    fun `榜首成员占比为首成员数除以总量`() {
        val groups = listOf(group("a", 2, 4.0), group("b", 3, 6.0))
        assertEquals(3.0 / 5.0, host.topMemberShare(groups), 1e-9)
    }
}

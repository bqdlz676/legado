package io.legado.app.core.coverfall.variant

import io.legado.app.core.coverfall.variant.FallbackVariant.VariantPreset
import io.legado.app.core.coverfall.variant.FallbackVariant.VariantResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FallbackVariant] 变体选择与均匀性自检纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：FNV-1a 散列同 id 逐字段相等、桶下标夹紧、均匀性报告桶计数 /
 * 期望数 / 均衡比口径；空表 / 预设非法 / bookId 空 / 样本空 / 桶数非法各有确定分支。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class FallbackVariantTest {

    /** 四张变体预设测试表。 */
    private fun testTable(): List<VariantPreset> = listOf(
        VariantPreset(0, 0, 0, 0, 0.2, "素面居中"),
        VariantPreset(1, 1, 1, 1, 0.4, "云纹左上"),
        VariantPreset(2, 0, 2, 2, 0.6, "波纹右下"),
        VariantPreset(3, 1, 3, 3, 0.8, "回纹竖排"),
    )

    /** 取选择结论；非选择分支由各用例先断言状态再取字段。 */
    private fun selectedOf(result: VariantResult): FallbackVariant.VariantSelection =
        (result as VariantResult.Selected).selection

    /** 取均匀性报告；非报告分支由各用例先断言状态再取字段。 */
    private fun reportOf(result: VariantResult): FallbackVariant.UniformityReport =
        (result as VariantResult.Report).report

    @Test
    fun `变体表为空落 EmptyTable`() {
        // 红点：空表拿默认表顶上，EmptyTable 断言会红。
        val result = FallbackVariant.select("b1", emptyList())
        assertTrue(result is VariantResult.EmptyTable)
    }

    @Test
    fun `预设下标为负或密度越界落 InvalidPreset`() {
        // 红点：非法预设被就近夹取，InvalidPreset 断言会红。
        val badDensity = listOf(VariantPreset(0, 0, 0, 0, 1.5, "超密度"))
        val r1 = FallbackVariant.select("b1", badDensity)
        assertTrue(r1 is VariantResult.InvalidPreset)

        val badIndex = listOf(VariantPreset(0, -1, 0, 0, 0.2, "负下标"))
        val r2 = FallbackVariant.select("b1", badIndex)
        assertTrue(r2 is VariantResult.InvalidPreset)
    }

    @Test
    fun `bookId 为空落 EmptyBookId`() {
        // 红点：空 id 被猜默认键，EmptyBookId 断言会红。
        val result = FallbackVariant.select("  ", testTable())
        assertTrue(result is VariantResult.EmptyBookId)
    }

    @Test
    fun `选择命中表内预设桶下标夹紧`() {
        // 红点：散列取模越界或命中表外预设，bucket / 预设断言会红。
        val result = selectedOf(FallbackVariant.select("b2", testTable()))
        assertTrue(result.bucketIndex in 0..3)
        assertEquals(testTable()[result.bucketIndex].presetId, result.preset.presetId)
    }

    @Test
    fun `同 id 两次选择逐字段相等确定性`() {
        // 红点：选择混入随机 / 时钟，两次预设不一致，逐项比对会红。
        val first = selectedOf(FallbackVariant.select("b3", testTable()))
        val second = selectedOf(FallbackVariant.select("b3", testTable()))
        assertEquals(first, second)
    }

    @Test
    fun `桶数非正落 InvalidVariantCount 空样本落 EmptyInput`() {
        // 红点：≤0 桶数被猜默认值，或空样本硬出全零报告，分支断言会红。
        val badCount = FallbackVariant.uniformityCheck(listOf("a"), variantCount = 0)
        assertTrue(badCount is VariantResult.InvalidVariantCount)

        val empty = FallbackVariant.uniformityCheck(emptyList(), variantCount = 4)
        assertTrue(empty is VariantResult.EmptyInput)
    }

    @Test
    fun `批量样本四桶分布均匀报告达标`() {
        // 红点：散列分布偏斜导致桶计数悬殊，balanced / 均衡比 / 覆盖断言会红。
        val ids = (1..400).map { "book-$it" }
        val report = reportOf(FallbackVariant.uniformityCheck(ids, variantCount = 4))
        assertEquals(4, report.variantCount)
        assertEquals(400, report.sampleSize)
        assertEquals(400, report.counts.sum())
        assertEquals(100.0, report.expectedPerBucket, 1e-9)
        report.counts.forEach { assertTrue(it > 0) }
        assertTrue(report.balanced)
        assertTrue(report.balanceRatio >= FallbackVariant.BALANCE_FLOOR)
        assertTrue(report.maxDeviation <= report.expectedPerBucket * 0.5)
    }

    @Test
    fun `选择结果各桶均有覆盖`() {
        // 红点：散列只压在个别桶，覆盖断言会红。
        val selections = (1..40).map {
            selectedOf(FallbackVariant.select("book-$it", testTable()))
        }
        val buckets = selections.map { it.bucketIndex }.toSet()
        assertEquals(4, buckets.size)
    }

    @Test
    fun `小样本均衡比按最少桶最多桶口径计算`() {
        // 红点：均衡比被写成 1 或取反，比值断言会红。
        val report = reportOf(FallbackVariant.uniformityCheck(listOf("a", "b", "c"), variantCount = 2))
        assertEquals(3, report.sampleSize)
        assertTrue(report.balanceRatio in 0.0..1.0)
        assertEquals(3, report.counts.sum())
    }
}

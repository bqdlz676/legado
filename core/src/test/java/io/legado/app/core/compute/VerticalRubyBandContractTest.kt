package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VerticalRubyBandContract] 竖排注音带 / 旁批栏位分配单测（纯 JVM，只用 org.junit，不引 Android / ui）。
 * 回源生产件口径：优先级 正文 > 插图 > 注音带 > 旁批栏；四态互斥；列宽 0、旁批零宽、
 * 插图占满页、注音数 0 走 InsufficientData 且原因非空。每条用例标注「改坏哪条规则会让它红」。
 */
class VerticalRubyBandContractTest {

    private val eps = VerticalRubyBandContract.SQUEEZE_EPSILON

    /** 取 InsufficientData 原因；非该态时返回空串，辅助断言原因非空。 */
    private fun reasonOf(decision: VerticalRubyBandDecision): String = when (decision) {
        is VerticalRubyBandDecision.InsufficientData -> decision.reason
        is VerticalRubyBandDecision.Compressed -> decision.reason
        is VerticalRubyBandDecision.Degraded -> decision.reason
        is VerticalRubyBandDecision.Allocated -> ""
    }

    private fun assertReasonNonBlank(decision: VerticalRubyBandDecision) {
        // 红点：压缩 / 降级 / 拒绝分支把理由写成空串，本断言红；原因是上层回排与日志唯一依据。
        assertTrue(reasonOf(decision).isNotBlank())
    }

    @Test
    fun `单列注音带在宽松版心自然落位不压缩`() {
        // 红点：注音带被默认压缩、或自然宽被改丢，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Allocated)
        val allocated = decision as VerticalRubyBandDecision.Allocated
        assertEquals(1, allocated.bands.size)
        val band = allocated.bands.first()
        assertEquals(0, band.columnIndex)
        assertEquals(0.6f, band.rubyBandCells, eps)
        assertEquals(0f, band.marginBarCells, eps)
        assertEquals(false, band.rubyCompressed)
        assertNull(allocated.margin)
    }

    @Test
    fun `多列共存时注音带与旁批栏同时自然分配`() {
        // 红点：多列请求被合并成一条、或旁批栏自然宽被压缩，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 8f,
            bodyColumnCount = 2,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 2, rubyWidthCells = 0.6f, marginEntries = 1, marginWidthCells = 1f),
                ColumnBandRequest(1, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Allocated)
        val allocated = decision as VerticalRubyBandDecision.Allocated
        assertEquals(2, allocated.bands.size)
        val margin = assertNotNull(allocated.margin)
        assertEquals(1f, margin.barCells, eps)
        assertEquals(0, margin.deferredEntries)
    }

    @Test
    fun `注音带超宽时按比例压缩仍落位且标记压缩`() {
        // 红点：超宽注音被直接降级、或压缩比例低于可读下限仍判落位，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 2.4f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 2, rubyWidthCells = 1.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Compressed)
        val compressed = decision as VerticalRubyBandDecision.Compressed
        assertReasonNonBlank(decision)
        assertEquals(1, compressed.bands.size)
        val band = compressed.bands.first()
        assertEquals(true, band.rubyCompressed)
        // 余量 1.4 格 / 自然 1.6 格 = 0.875，压缩后带宽 1.4 格。
        assertEquals(1.4f, band.rubyBandCells, 1e-4f)
        assertNull(compressed.margin)
    }

    @Test
    fun `压缩到可读下限以下仍超宽时整批转旁批降级`() {
        // 红点：低于下限仍硬压落位，或降级批次丢掉列下标 / 条数，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 1.6f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 2, rubyWidthCells = 1.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Degraded)
        val degraded = decision as VerticalRubyBandDecision.Degraded
        assertReasonNonBlank(decision)
        assertEquals(1, degraded.toMarginBatch.size)
        val batch = degraded.toMarginBatch.first()
        assertEquals(0, batch.columnIndex)
        assertEquals(2, batch.rubyEntries)
        assertEquals(1.6f, batch.naturalCells, eps)
    }

    @Test
    fun `旁批与插图争位时旁批让位注音带保留在本页`() {
        // 红点：旁批优先级高于注音被保住、或注音被挤降级，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = 2.5f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.4f, marginEntries = 1, marginWidthCells = 1f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Compressed)
        val compressed = decision as VerticalRubyBandDecision.Compressed
        // 旁批让位：本页不落旁批栏；注音带仍落本列右侧。
        assertNull(compressed.margin)
        assertEquals(0.4f, compressed.bands.first().rubyBandCells, 1e-4f)
        assertTrue(compressed.reason.contains("旁批"))
    }

    @Test
    fun `有旁批条目但旁批栏零宽拒绝落 InsufficientData`() {
        // 红点：零宽旁批被压成窄边兜底落位，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 1, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
        assertTrue((decision as VerticalRubyBandDecision.InsufficientData).reason.contains("旁批栏零宽"))
    }

    @Test
    fun `版心列宽为 0 时拒绝分配`() {
        // 红点：0 宽被当成可排空间产出空栏位计划，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 0f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
        assertTrue((decision as VerticalRubyBandDecision.InsufficientData).reason.contains("列宽"))
    }

    @Test
    fun `插图占满整版横向宽时拒绝分配`() {
        // 红点：插图占满页仍硬分注音带 / 旁批栏，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = 4f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
        assertTrue((decision as VerticalRubyBandDecision.InsufficientData).reason.contains("插图占满页"))
    }

    @Test
    fun `全页注音数为 0 时按数据不足处理不排空带`() {
        // 红点：无注音被当成正常落位产出空注音带，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 0, rubyWidthCells = 0f, marginEntries = 1, marginWidthCells = 1f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
        assertTrue((decision as VerticalRubyBandDecision.InsufficientData).reason.contains("注音数为 0"))
    }

    @Test
    fun `正文列与插图占满版心时附属注记无剩余空间`() {
        // 红点：正文列身被压窄给注音 / 旁批让格，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 3f,
            bodyColumnCount = 2,
            illustrationCells = 1f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
        assertTrue((decision as VerticalRubyBandDecision.InsufficientData).reason.contains("占满版心"))
    }

    @Test
    fun `转旁批批次按列归集并保留自然宽供旁批栏重排`() {
        // 红点：批次列下标重排错位、或自然宽丢失，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 1.6f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(3, rubyEntries = 4, rubyWidthCells = 1.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Degraded)
        val batch = (decision as VerticalRubyBandDecision.Degraded).toMarginBatch.single()
        assertEquals(3, batch.columnIndex)
        assertEquals(4, batch.rubyEntries)
        assertEquals(1.6f, batch.naturalCells, eps)
    }

    @Test
    fun `同一输入两次决策结果完全一致确定`() {
        // 红点：分配依赖遍历顺序 / 可变状态导致两次结果不等，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 8f,
            bodyColumnCount = 2,
            illustrationCells = 0.5f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 2, rubyWidthCells = 0.6f, marginEntries = 1, marginWidthCells = 1f),
                ColumnBandRequest(1, rubyEntries = 1, rubyWidthCells = 0.5f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val first = VerticalRubyBandContract.plan(page)
        val second = VerticalRubyBandContract.plan(page)
        assertEquals(first, second)
    }

    @Test
    fun `旁批栏落位时栏宽与气口按请求和常量计算`() {
        // 红点：旁批栏气口被漏算、或栏宽不等于自然请求宽，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 8f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 2, marginWidthCells = 1.2f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Allocated)
        val margin = assertNotNull((decision as VerticalRubyBandDecision.Allocated).margin)
        assertEquals(1.2f, margin.barCells, eps)
        assertEquals(VerticalRubyBandContract.BAND_GAP_CELLS, margin.gapCells, eps)
        assertEquals(0, margin.deferredEntries)
    }

    @Test
    fun `插图占宽为负时按几何非法拒绝`() {
        // 红点：负插图宽被按 0 宽兜底，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 4f,
            bodyColumnCount = 1,
            illustrationCells = -0.5f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 0, marginWidthCells = 0f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.InsufficientData)
        assertReasonNonBlank(decision)
    }

    @Test
    fun `旁批栏占尽余量时注音带无横向空间整批转旁批`() {
        // 红点：注音被塞进零宽带、或旁批与注音同时挤窄，断言会红。
        val page = BandLayoutPage(
            usableWidthCells = 1.9f,
            bodyColumnCount = 1,
            illustrationCells = 0f,
            requests = listOf(
                ColumnBandRequest(0, rubyEntries = 1, rubyWidthCells = 0.6f, marginEntries = 1, marginWidthCells = 0.65f),
            ),
        )
        val decision = VerticalRubyBandContract.plan(page)
        assertTrue(decision is VerticalRubyBandDecision.Degraded)
        val degraded = decision as VerticalRubyBandDecision.Degraded
        assertReasonNonBlank(decision)
        assertEquals(1, degraded.toMarginBatch.size)
        assertEquals(0, degraded.toMarginBatch.first().columnIndex)
    }
}
